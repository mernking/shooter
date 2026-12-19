package com.example.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

data class BokehResult(
    val bitmap: Bitmap,
    val mode: BokehActiveMode,
)

class AiVisionProcessor {

    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .enableTracking()
                .setMinFaceSize(0.10f)
                .build()
        )
    }

    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                .enableRawSizeMask()
                .build()
        )
    }

    private var lastFaceTimestampMs = 0L
    @Volatile
    private var cachedFaces: List<DetectedFaceBox> = emptyList()

    // Async real-time segmentation state (never blocks or times out ImageAnalysis)
    private val isLiveSegInFlight = AtomicBoolean(false)
    @Volatile
    private var liveMask: FloatArray? = null
    @Volatile
    private var liveMaskW: Int = 0
    @Volatile
    private var liveMaskH: Int = 0
    @Volatile
    private var liveMaskHasPerson: Boolean = false
    @Volatile
    private var liveMaskTimestampMs: Long = 0L
    private var liveTempMask = FloatArray(0)

    // Reusable scratch buffers for live preview compositing
    private var srcScratch = IntArray(0)
    private var blurScratch = IntArray(0)
    private var outScratch = IntArray(0)

    // Dedicated temporal state for offline post-recording portrait video processing
    private var videoMaskPrev: FloatArray? = null
    private var videoMaskW: Int = 0
    private var videoMaskH: Int = 0
    private var videoTempMask = FloatArray(0)

    fun warmUp() {
        runCatching {
            val tiny = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val input = InputImage.fromBitmap(tiny, 0)
            segmenter.process(input)
                .addOnCompleteListener {
                    if (!tiny.isRecycled) tiny.recycle()
                }
        }
    }

    fun resetVideoTemporalState() {
        videoMaskPrev = null
        videoMaskW = 0
        videoMaskH = 0
    }

    fun detectFaces(
        bitmap: Bitmap,
        isFrontCamera: Boolean,
    ): List<DetectedFaceBox> {
        if (bitmap.isRecycled) return cachedFaces
        val now = System.currentTimeMillis()
        if (now - lastFaceTimestampMs < 110L) {
            return cachedFaces
        }
        lastFaceTimestampMs = now

        return runCatching {
            val input = InputImage.fromBitmap(bitmap, 0)
            val faces = Tasks.await(faceDetector.process(input), 160, TimeUnit.MILLISECONDS)
            val w = bitmap.width.toFloat().coerceAtLeast(1f)
            val h = bitmap.height.toFloat().coerceAtLeast(1f)
            val mapped = faces.map { face ->
                val b = face.boundingBox
                val l = (b.left / w).coerceIn(0f, 1f)
                val r = (b.right / w).coerceIn(0f, 1f)
                val t = (b.top / h).coerceIn(0f, 1f)
                val bt = (b.bottom / h).coerceIn(0f, 1f)
                if (isFrontCamera) {
                    DetectedFaceBox(
                        left = 1f - r,
                        top = t,
                        right = 1f - l,
                        bottom = bt,
                        trackingId = face.trackingId,
                    )
                } else {
                    DetectedFaceBox(
                        left = l,
                        top = t,
                        right = r,
                        bottom = bt,
                        trackingId = face.trackingId,
                    )
                }
            }
            cachedFaces = mapped
            mapped
        }.getOrDefault(cachedFaces)
    }

    /**
     * Dispatches asynchronous ML Kit Selfie Segmentation without blocking the camera thread.
     * Results update a temporally smoothed mask read by the live preview compositor.
     */
    private fun submitLiveSegmentationAsync(source: Bitmap) {
        if (source.isRecycled || !isLiveSegInFlight.compareAndSet(false, true)) return
        val copy = runCatching {
            val maxDim = 256
            val maxSide = maxOf(source.width, source.height)
            if (maxSide > maxDim) {
                val scale = maxDim.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(32),
                    (source.height * scale).toInt().coerceAtLeast(32),
                    true,
                )
            } else {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }
        }.getOrNull() ?: run {
            isLiveSegInFlight.set(false)
            return
        }

        runCatching {
            val input = InputImage.fromBitmap(copy, 0)
            segmenter.process(input)
                .addOnSuccessListener { mask ->
                    runCatching {
                        val mw = mask.width
                        val mh = mask.height
                        val needed = mw * mh
                        val buf = mask.buffer
                        buf.order(ByteOrder.nativeOrder())
                        buf.rewind()
                        if (mw > 0 && mh > 0 && buf.remaining() >= needed * 4) {
                            if (liveTempMask.size != needed) liveTempMask = FloatArray(needed)
                            buf.asFloatBuffer().get(liveTempMask, 0, needed)

                            var fgCount = 0
                            var maxConf = 0f
                            val prev = liveMask
                            val out = if (prev != null && prev.size == needed && liveMaskW == mw && liveMaskH == mh) {
                                FloatArray(needed) { i ->
                                    val c = liveTempMask[i].coerceIn(0f, 1f)
                                    val sm = prev[i] * 0.30f + c * 0.70f
                                    if (sm > maxConf) maxConf = sm
                                    if (sm > 0.45f) fgCount++
                                    sm
                                }
                            } else {
                                FloatArray(needed) { i ->
                                    val c = liveTempMask[i].coerceIn(0f, 1f)
                                    if (c > maxConf) maxConf = c
                                    if (c > 0.45f) fgCount++
                                    c
                                }
                            }
                            val coverage = fgCount.toFloat() / needed.toFloat()
                            liveMask = out
                            liveMaskW = mw
                            liveMaskH = mh
                            liveMaskHasPerson = maxConf > 0.48f && coverage in 0.025f..0.96f
                            liveMaskTimestampMs = System.currentTimeMillis()
                        }
                    }
                }
                .addOnCompleteListener {
                    if (!copy.isRecycled) copy.recycle()
                    isLiveSegInFlight.set(false)
                }
        }.onFailure {
            if (!copy.isRecycled) copy.recycle()
            isLiveSegInFlight.set(false)
        }
    }

    /**
     * Real-time zero-stall live bokeh compositor:
     * - Fires async ML Kit Selfie Segmentation (never times out silently!).
     * - Composites the latest temporally smoothed AI person matte when a person is detected.
     * - Falls back cleanly to optical radial Depth-of-Field centered on the focus reticle
     *   when filming non-human objects (products, food, desk setups) so background blur always works!
     */
    fun applyLiveBokehPreview(
        source: Bitmap,
        strength: Float,
        focusCenterNorm: Pair<Float, Float>,
    ): BokehResult {
        if (source.isRecycled) return BokehResult(source, BokehActiveMode.OFF)
        submitLiveSegmentationAsync(source)

        val now = System.currentTimeMillis()
        val mask = liveMask
        val maskFresh = mask != null && liveMaskW > 0 && liveMaskH > 0 && (now - liveMaskTimestampMs < 2000L)

        val resultBmp = if (maskFresh && liveMaskHasPerson && mask != null) {
            compositeWithMask(source, mask, liveMaskW, liveMaskH, strength)
        } else {
            compositeOpticalRadialDof(source, strength, focusCenterNorm.first, focusCenterNorm.second)
        }

        val activeMode = when {
            !maskFresh && now - liveMaskTimestampMs > 5000L && isLiveSegInFlight.get() -> BokehActiveMode.WARMING
            maskFresh && liveMaskHasPerson -> BokehActiveMode.AI_PERSON
            else -> BokehActiveMode.OPTICAL_DOF
        }
        return BokehResult(resultBmp, activeMode)
    }

    /**
     * High-accuracy synchronous portrait matte for still photos AND post-recording video frames.
     * Generous timeout + temporal exponential smoothing across video frames eliminates flicker.
     */
    fun applyPortraitBokehBlocking(
        source: Bitmap,
        strength: Float,
        focusCenterNorm: Pair<Float, Float> = 0.5f to 0.45f,
        useVideoTemporalSmoothing: Boolean = false,
    ): BokehResult {
        if (source.isRecycled) return BokehResult(source, BokehActiveMode.OFF)
        return runCatching {
            val input = InputImage.fromBitmap(source, 0)
            val segMask = Tasks.await(segmenter.process(input), 2500, TimeUnit.MILLISECONDS)
            val buf: ByteBuffer = segMask.buffer
            val mw = segMask.width
            val mh = segMask.height
            val needed = mw * mh
            buf.order(ByteOrder.nativeOrder())
            buf.rewind()

            if (mw <= 0 || mh <= 0 || buf.remaining() < needed * 4) {
                return BokehResult(
                    compositeOpticalRadialDof(source, strength, focusCenterNorm.first, focusCenterNorm.second),
                    BokehActiveMode.OPTICAL_DOF,
                )
            }

            val raw = if (useVideoTemporalSmoothing) {
                if (videoTempMask.size != needed) videoTempMask = FloatArray(needed)
                videoTempMask
            } else {
                FloatArray(needed)
            }
            buf.asFloatBuffer().get(raw, 0, needed)

            var fgCount = 0
            var maxConf = 0f
            val finalMask: FloatArray = if (useVideoTemporalSmoothing) {
                val prev = videoMaskPrev
                val smoothed = if (prev != null && prev.size == needed && videoMaskW == mw && videoMaskH == mh) {
                    FloatArray(needed) { i ->
                        val c = raw[i].coerceIn(0f, 1f)
                        val sm = prev[i] * 0.35f + c * 0.65f
                        if (sm > maxConf) maxConf = sm
                        if (sm > 0.45f) fgCount++
                        sm
                    }
                } else {
                    FloatArray(needed) { i ->
                        val c = raw[i].coerceIn(0f, 1f)
                        if (c > maxConf) maxConf = c
                        if (c > 0.45f) fgCount++
                        c
                    }
                }
                videoMaskPrev = smoothed
                videoMaskW = mw
                videoMaskH = mh
                smoothed
            } else {
                for (i in 0 until needed) {
                    val c = raw[i].coerceIn(0f, 1f)
                    raw[i] = c
                    if (c > maxConf) maxConf = c
                    if (c > 0.45f) fgCount++
                }
                raw
            }

            val coverage = fgCount.toFloat() / needed.toFloat()
            val hasPerson = maxConf > 0.48f && coverage in 0.025f..0.96f

            if (hasPerson) {
                BokehResult(
                    compositeWithMask(source, finalMask, mw, mh, strength),
                    BokehActiveMode.AI_PERSON,
                )
            } else {
                BokehResult(
                    compositeOpticalRadialDof(source, strength, focusCenterNorm.first, focusCenterNorm.second),
                    BokehActiveMode.OPTICAL_DOF,
                )
            }
        }.getOrElse {
            BokehResult(
                compositeOpticalRadialDof(source, strength, focusCenterNorm.first, focusCenterNorm.second),
                BokehActiveMode.OPTICAL_DOF,
            )
        }
    }

    /**
     * Legacy helper alias for still photo capture using blocking high-accuracy bokeh.
     */
    fun applyAiBackgroundBlur(source: Bitmap, strength: Float): Bitmap {
        return applyPortraitBokehBlocking(source, strength, useVideoTemporalSmoothing = false).bitmap
    }

    private fun compositeWithMask(
        source: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        strength: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val totalPixels = w * h

        val blurredFull = createCreamyBokehBackground(source, strength)
        ensureScratchBuffers(totalPixels)

        source.getPixels(srcScratch, 0, w, 0, 0, w, h)
        blurredFull.getPixels(blurScratch, 0, w, 0, 0, w, h)
        if (!blurredFull.isRecycled) blurredFull.recycle()

        // Smooth bilinear mask interpolation + feathered matte edge (eliminates halo/crunchy edges)
        val xScale = (maskW - 1).toFloat() / (w - 1).coerceAtLeast(1).toFloat()
        val yScale = (maskH - 1).toFloat() / (h - 1).coerceAtLeast(1).toFloat()

        for (y in 0 until h) {
            val fy = y * yScale
            val y0 = fy.toInt().coerceIn(0, maskH - 1)
            val y1 = (y0 + 1).coerceAtMost(maskH - 1)
            val wy = fy - y0
            val row0 = y0 * maskW
            val row1 = y1 * maskW
            val outRow = y * w

            for (x in 0 until w) {
                val fx = x * xScale
                val x0 = fx.toInt().coerceIn(0, maskW - 1)
                val x1 = (x0 + 1).coerceAtMost(maskW - 1)
                val wx = fx - x0

                val c00 = mask[row0 + x0]
                val c10 = mask[row0 + x1]
                val c01 = mask[row1 + x0]
                val c11 = mask[row1 + x1]
                val top = c00 + (c10 - c00) * wx
                val bot = c01 + (c11 - c01) * wx
                val conf = (top + (bot - top) * wy).coerceIn(0f, 1f)

                // Soft feathered portrait matte curve (sharp subject, silky rolloff)
                val t = ((conf - 0.30f) / 0.45f).coerceIn(0f, 1f)
                val alpha = t * t * (3f - 2f * t) // smoothstep

                val idx = outRow + x
                if (alpha >= 0.985f) {
                    outScratch[idx] = srcScratch[idx]
                } else if (alpha <= 0.015f) {
                    outScratch[idx] = blurScratch[idx]
                } else {
                    val fg = srcScratch[idx]
                    val bg = blurScratch[idx]
                    val inv = 1f - alpha
                    val r = ((Color.red(fg) * alpha) + (Color.red(bg) * inv)).toInt()
                    val g = ((Color.green(fg) * alpha) + (Color.green(bg) * inv)).toInt()
                    val b = ((Color.blue(fg) * alpha) + (Color.blue(bg) * inv)).toInt()
                    outScratch[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        return Bitmap.createBitmap(outScratch, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Optical elliptical Depth-of-Field fallback centered on the focus reticle.
     * Keeps the focused object crystal sharp while gradually blurring background regions.
     */
    private fun compositeOpticalRadialDof(
        source: Bitmap,
        strength: Float,
        focusNormX: Float,
        focusNormY: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val totalPixels = w * h

        val blurredFull = createCreamyBokehBackground(source, strength)
        ensureScratchBuffers(totalPixels)

        source.getPixels(srcScratch, 0, w, 0, 0, w, h)
        blurredFull.getPixels(blurScratch, 0, w, 0, 0, w, h)
        if (!blurredFull.isRecycled) blurredFull.recycle()

        val cx = (focusNormX.coerceIn(0.15f, 0.85f)) * w
        val cy = (focusNormY.coerceIn(0.15f, 0.85f)) * h
        val minDim = minOf(w, h).toFloat().coerceAtLeast(1f)
        val innerR = minDim * (0.28f - strength.coerceIn(0.2f, 1f) * 0.08f)
        val outerR = minDim * 0.62f
        val invSpan = 1f / (outerR - innerR).coerceAtLeast(1f)

        for (y in 0 until h) {
            val dy = (y - cy) * 0.90f
            val rowOffset = y * w
            for (x in 0 until w) {
                val dx = x - cx
                val dist = sqrt(dx * dx + dy * dy)
                val idx = rowOffset + x
                if (dist <= innerR) {
                    outScratch[idx] = srcScratch[idx]
                } else if (dist >= outerR) {
                    outScratch[idx] = blurScratch[idx]
                } else {
                    val u = ((dist - innerR) * invSpan).coerceIn(0f, 1f)
                    val bgWeight = u * u * (3f - 2f * u)
                    val fgWeight = 1f - bgWeight
                    val fg = srcScratch[idx]
                    val bg = blurScratch[idx]
                    val r = ((Color.red(fg) * fgWeight) + (Color.red(bg) * bgWeight)).toInt()
                    val g = ((Color.green(fg) * fgWeight) + (Color.green(bg) * bgWeight)).toInt()
                    val b = ((Color.blue(fg) * fgWeight) + (Color.blue(bg) * bgWeight)).toInt()
                    outScratch[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        return Bitmap.createBitmap(outScratch, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun createCreamyBokehBackground(source: Bitmap, strength: Float): Bitmap {
        val w = source.width
        val h = source.height
        val downscale = if (maxOf(w, h) >= 720) 5 else 3
        val bw = (w / downscale).coerceAtLeast(24)
        val bh = (h / downscale).coerceAtLeast(24)

        val small = Bitmap.createScaledBitmap(source, bw, bh, true)
        val radius = (strength.coerceIn(0.2f, 1f) * 11f).toInt().coerceIn(4, 14)
        // Double box-blur pass smoothly approximates a silky Gaussian bokeh kernel
        val pass1 = fastBoxBlur(small, radius)
        if (pass1 !== small && !small.isRecycled) small.recycle()
        val pass2 = fastBoxBlur(pass1, (radius * 0.7f).toInt().coerceAtLeast(2))
        if (pass2 !== pass1 && !pass1.isRecycled) pass1.recycle()

        val up = Bitmap.createScaledBitmap(pass2, w, h, true)
        if (up !== pass2 && !pass2.isRecycled) pass2.recycle()
        return up
    }

    private fun ensureScratchBuffers(totalPixels: Int) {
        if (srcScratch.size != totalPixels) {
            srcScratch = IntArray(totalPixels)
            blurScratch = IntArray(totalPixels)
            outScratch = IntArray(totalPixels)
        }
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Int, mirrorHorizontal: Boolean): Bitmap {
        if (bitmap.isRecycled) return bitmap
        if (degrees == 0 && !mirrorHorizontal) return bitmap
        val matrix = Matrix().apply {
            if (degrees != 0) postRotate(degrees.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun fastBoxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)

        val div = radius * 2 + 1
        for (y in 0 until h) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            val row = y * w
            for (i in -radius..radius) {
                val c = pix[row + i.coerceIn(0, w - 1)]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addIdx = row + (x + radius + 1).coerceIn(0, w - 1)
                val remIdx = row + (x - radius).coerceIn(0, w - 1)
                val cAdd = pix[addIdx]
                val cRem = pix[remIdx]
                rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
                gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
                bSum += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                pix[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addIdx = (y + radius + 1).coerceIn(0, h - 1) * w + x
                val remIdx = (y - radius).coerceIn(0, h - 1) * w + x
                val cAdd = tmp[addIdx]
                val cRem = tmp[remIdx]
                rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
                gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
                bSum += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }
        return Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888)
    }

    fun close() {
        runCatching { faceDetector.close() }
        runCatching { segmenter.close() }
    }
}
