package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.MediaLibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Post-recording portrait video processor (Cinematic Mode / Cinematic Blur style).
 *
 * Pipeline:
 * 1. Decodes frames deterministically via MediaMetadataRetriever (honoring clip orientation).
 * 2. Runs high-accuracy ML Kit Selfie Segmentation with temporal exponential smoothing
 *    (zero flicker) and falls back to optical radial Depth-of-Field for non-human subjects.
 * 3. Composites creamy feathered bokeh + active LUT ColorGradingEngine matrix.
 * 4. Encodes H.264/AVC MP4 via MediaCodec with deterministic frame timestamps for rock-solid A/V sync.
 * 5. Losslessly copies the original audio track via MediaExtractor + MediaMuxer.
 * 6. Saves alongside the original master as `<clipName>_PORTRAIT.mp4`.
 */
object PortraitVideoProcessor {

    private const val TAG = "PortraitVideoProc"
    private const val MIME_AVC = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val MAX_LONG_SIDE = 960
    private const val MAX_FRAMES_CAP = 1800 // ~75s at 24fps safety bound

    suspend fun processVideoClip(
        context: Context,
        sourceUri: Uri,
        sourceClipName: String,
        blurStrength: Float,
        grading: ColorGradingSettings,
        focusCenterNorm: Pair<Float, Float>,
        customStorageTreeUri: String?,
        mediaRepository: MediaLibraryRepository,
        aiProcessor: AiVisionProcessor,
        onProgress: (progress: Float, currentFrame: Int, totalFrames: Int, statusText: String) -> Unit,
        onCancelCheck: () -> Boolean,
    ): Uri? = withContext(Dispatchers.Default) {
        val baseName = sourceClipName
            .substringBeforeLast(".")
            .removeSuffix("_PORTRAIT")
            .ifBlank { "SHOOTER_CLIP" }
        val outputFileName = "${baseName}_PORTRAIT"
        val tempOutFile = File(context.cacheDir, "${outputFileName}_${System.currentTimeMillis()}.mp4")

        val retriever = MediaMetadataRetriever()
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var audioExtractor: MediaExtractor? = null
        var muxerStarted = false

        try {
            onProgress(0f, 0, 1, "Analyzing clip...")
            retriever.setDataSource(context, sourceUri)

            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs < 200L) {
                Log.w(TAG, "Clip too short for portrait processing: ${durationMs}ms")
                return@withContext null
            }

            val metaW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val metaH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotDeg = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0

            val (orientedW, orientedH) = if (rotDeg == 90 || rotDeg == 270) {
                metaH to metaW
            } else {
                metaW to metaH
            }
            if (orientedW <= 0 || orientedH <= 0) {
                Log.w(TAG, "Invalid video dimensions: ${orientedW}x${orientedH}")
                return@withContext null
            }

            val maxSide = maxOf(orientedW, orientedH)
            val scale = if (maxSide > MAX_LONG_SIDE) MAX_LONG_SIDE.toFloat() / maxSide.toFloat() else 1f
            // Round down to multiples of 16 for universal hardware H.264 encoder compatibility
            val outW = ((orientedW * scale).toInt() and 0xFFFFFFF0.toInt()).coerceAtLeast(160)
            val outH = ((orientedH * scale).toInt() and 0xFFFFFFF0.toInt()).coerceAtLeast(160)

            val sourceFps = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()
                ?.roundToInt()
                ?: 24
            val targetFps = sourceFps.coerceIn(18, 24)
            val frameDurationUs = 1_000_000L / targetFps.toLong()
            val totalFrames = ((durationMs / 1000.0) * targetFps)
                .roundToInt()
                .coerceIn(1, MAX_FRAMES_CAP)

            val pixelArea = outW.toLong() * outH.toLong()
            val bitrateBps = (pixelArea * 12L).toInt().coerceIn(4_500_000, 12_000_000)

            // Prepare optional audio track extractor for lossless passthrough
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            runCatching {
                val ext = MediaExtractor()
                ext.setDataSource(context, sourceUri, null)
                for (i in 0 until ext.trackCount) {
                    val fmt = ext.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        ext.selectTrack(i)
                        audioTrackIdx = i
                        audioFormat = fmt
                        audioExtractor = ext
                        break
                    }
                }
                if (audioTrackIdx < 0) ext.release()
            }

            // Prepare H.264 Surface encoder
            val videoFormat = MediaFormat.createVideoFormat(MIME_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val activeEncoder = MediaCodec.createEncoderByType(MIME_AVC).apply {
                configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            encoder = activeEncoder
            val inputSurface = activeEncoder.createInputSurface()
            activeEncoder.start()

            val activeMuxer = MediaMuxer(tempOutFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            var muxerVideoTrack = -1
            var muxerAudioTrack = -1
            val bufferInfo = MediaCodec.BufferInfo()
            var emittedVideoFrames = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    activeEncoder.signalEndOfInputStream()
                }
                val timeoutUs = if (endOfStream) 10_000L else 0L
                var eosAttempts = 0
                while (true) {
                    val status = activeEncoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            eosAttempts++
                            if (eosAttempts > 60) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxerVideoTrack = activeMuxer.addTrack(activeEncoder.outputFormat)
                                audioFormat?.let { af ->
                                    runCatching { muxerAudioTrack = activeMuxer.addTrack(af) }
                                }
                                activeMuxer.start()
                                muxerStarted = true
                            }
                        }
                        status >= 0 -> {
                            val outBuf = activeEncoder.getOutputBuffer(status)
                            if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                // Enforce exact deterministic frame timestamps so video matches audio 1:1
                                bufferInfo.presentationTimeUs = emittedVideoFrames * frameDurationUs
                                emittedVideoFrames++
                                activeMuxer.writeSampleData(muxerVideoTrack, outBuf, bufferInfo)
                            }
                            activeEncoder.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            aiProcessor.resetVideoTemporalState()
            val scaledCanvasBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val fitCanvas = Canvas(scaledCanvasBitmap)
            val dstRect = Rect(0, 0, outW, outH)

            try {
                for (frameIdx in 0 until totalFrames) {
                    if (onCancelCheck()) {
                        Log.i(TAG, "Portrait processing cancelled at frame $frameIdx/$totalFrames")
                        return@withContext null
                    }

                    val timeUs = (frameIdx.toLong() * frameDurationUs).coerceAtMost(durationMs * 1000L)
                    val rawFrame = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST,
                                outW,
                                outH,
                            )
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        }
                    }.getOrNull() ?: continue

                    // Normalize exact dimensions and ARGB_8888 format onto reusable frame bitmap
                    val frameInput = if (rawFrame.width == outW && rawFrame.height == outH && rawFrame.config == Bitmap.Config.ARGB_8888) {
                        rawFrame
                    } else {
                        val srcRect = centerCropRect(rawFrame.width, rawFrame.height, outW, outH)
                        fitCanvas.drawBitmap(rawFrame, srcRect, dstRect, null)
                        rawFrame.recycle()
                        scaledCanvasBitmap
                    }

                    val applyBokeh = blurStrength > 0.01f
                    val bokehModeLabel: String
                    var processed = if (applyBokeh) {
                        val bokeh = aiProcessor.applyPortraitBokehBlocking(
                            source = frameInput,
                            strength = blurStrength,
                            focusCenterNorm = focusCenterNorm,
                            useVideoTemporalSmoothing = true,
                        )
                        bokehModeLabel = if (bokeh.mode == BokehActiveMode.AI_PERSON) "AI Portrait" else "Optical DOF"
                        bokeh.bitmap
                    } else {
                        bokehModeLabel = "Cinema LUT"
                        frameInput
                    }

                    val graded = ColorGradingEngine.applyToBitmap(processed, grading)
                    if (graded !== processed && processed !== frameInput && !processed.isRecycled) {
                        processed.recycle()
                    }
                    processed = graded

                    val surfaceCanvas = runCatching { inputSurface.lockCanvas(null) }.getOrNull()
                    if (surfaceCanvas != null) {
                        try {
                            surfaceCanvas.drawBitmap(processed, null, dstRect, null)
                        } finally {
                            inputSurface.unlockCanvasAndPost(surfaceCanvas)
                        }
                    }

                    if (processed !== scaledCanvasBitmap && processed !== frameInput && !processed.isRecycled) {
                        processed.recycle()
                    }
                    if (frameInput !== scaledCanvasBitmap && !frameInput.isRecycled) {
                        frameInput.recycle()
                    }

                    drainEncoder(endOfStream = false)

                    val progress = ((frameIdx + 1).toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.96f)
                    onProgress(
                        progress,
                        frameIdx + 1,
                        totalFrames,
                        "$bokehModeLabel · ${frameIdx + 1}/$totalFrames",
                    )
                }
            } finally {
                if (!scaledCanvasBitmap.isRecycled) scaledCanvasBitmap.recycle()
            }

            if (onCancelCheck()) return@withContext null

            onProgress(0.97f, totalFrames, totalFrames, "Muxing audio & saving...")
            drainEncoder(endOfStream = true)

            // Copy original audio track losslessly
            val ext = audioExtractor
            if (muxerStarted && muxerAudioTrack >= 0 && ext != null) {
                runCatching {
                    val maxSampleSize = audioFormat
                        ?.takeIf { it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) }
                        ?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        ?.coerceAtLeast(64 * 1024)
                        ?: (256 * 1024)
                    val audioBuf = ByteBuffer.allocate(maxSampleSize)
                    val audioInfo = MediaCodec.BufferInfo()
                    val videoDurationUs = (emittedVideoFrames * frameDurationUs).coerceAtLeast(durationMs * 1000L)
                    while (true) {
                        val size = ext.readSampleData(audioBuf, 0)
                        if (size < 0) break
                        val pts = ext.sampleTime
                        if (pts > videoDurationUs + 100_000L) break
                        audioInfo.offset = 0
                        audioInfo.size = size
                        audioInfo.presentationTimeUs = pts.coerceAtLeast(0L)
                        audioInfo.flags = if ((ext.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(muxerAudioTrack, audioBuf, audioInfo)
                        if (!ext.advance()) break
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Audio passthrough skipped: ${err.message}")
                }
            }

            runCatching { encoder.stop() }
            encoder.release()
            encoder = null

            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            muxer.release()
            muxer = null
            muxerStarted = false

            if (!tempOutFile.exists() || tempOutFile.length() < 1024L) {
                Log.w(TAG, "Output portrait MP4 empty or missing")
                return@withContext null
            }

            val savedUri = mediaRepository.saveMp4FileToGallery(
                sourceFile = tempOutFile,
                fileName = outputFileName,
                customStorageTreeUri = customStorageTreeUri,
            )
            onProgress(1f, totalFrames, totalFrames, "Portrait video saved!")
            savedUri
        } catch (t: Throwable) {
            Log.e(TAG, "Portrait video processing failed", t)
            null
        } finally {
            runCatching { retriever.release() }
            runCatching { audioExtractor?.release() }
            runCatching {
                encoder?.stop()
                encoder?.release()
            }
            runCatching {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            }
            runCatching {
                if (tempOutFile.exists()) tempOutFile.delete()
            }
        }
    }

    private fun centerCropRect(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Rect {
        val srcAspect = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        val dstAspect = dstW.toFloat() / dstH.coerceAtLeast(1).toFloat()
        return if (srcAspect > dstAspect) {
            val cropW = (srcH * dstAspect).toInt().coerceIn(1, srcW)
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / dstAspect).toInt().coerceIn(1, srcH)
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }
    }
}
