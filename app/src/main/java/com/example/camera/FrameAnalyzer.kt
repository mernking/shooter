package com.example.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.abs

data class FrameTelemetryResult(
    val histogramBins: List<Float>,
    val clippedHighlightPercent: Float,
    val averageLuma: Float,
    val sharpnessScore: Float,
    val detectedFaces: List<DetectedFaceBox>,
    val bokehMode: BokehActiveMode,
)

class FrameAnalyzer(
    private val settingsProvider: () -> ManualCameraSettings,
    private val focusCenterProvider: () -> Pair<Float, Float>,
    private val isRecordingProvider: () -> Boolean,
    private val shouldEmitJpeg: () -> Boolean,
    private val aiProcessor: AiVisionProcessor,
    private val onTelemetry: (FrameTelemetryResult) -> Unit,
    private val onAiBlurPreviewFrame: (Bitmap?) -> Unit,
    private val onJpegFrame: (ByteArray, Int, Int) -> Unit,
) : ImageAnalysis.Analyzer {

    private var lastTelemetryTimestampMs = 0L
    private var lastFrameProcessMs = 0L
    private val jpegStream = ByteArrayOutputStream(64 * 1024)

    override fun analyze(image: ImageProxy) {
        try {
            image.use { proxy ->
                val now = System.currentTimeMillis()
                val settings = settingsProvider()
                val width = proxy.width
                val height = proxy.height
                if (width <= 0 || height <= 0) return

                val yPlane = proxy.planes[0]
                val yBuffer = yPlane.buffer
                val yRowStride = yPlane.rowStride

                val isRecording = isRecordingProvider()
                val needWebcam = shouldEmitJpeg()
                val needTelemetry = now - lastTelemetryTimestampMs >= if (isRecording) 160L else 110L
                val needAiBlur = settings.aiBlurEnabled
                val needFace = settings.faceDetectionEnabled

                // During active recording (without PC webcam clients), keep CPU completely free
                // for silky-smooth zero-drop VideoCapture encoding. High-quality portrait bokeh
                // is rendered right after recording stops in PortraitVideoProcessor!
                val allowHeavyBitmapWork = !isRecording || needWebcam

                var uprightBitmap: Bitmap? = null
                val frameIntervalMs = when {
                    needAiBlur -> 55L
                    needWebcam -> 45L
                    else -> 130L
                }
                if (allowHeavyBitmapWork && (needAiBlur || needWebcam || (needTelemetry && needFace)) && now - lastFrameProcessMs >= frameIntervalMs) {
                    lastFrameProcessMs = now
                    uprightBitmap = runCatching {
                        val rawBmp = proxy.toBitmap()
                        if (rawBmp.isRecycled || rawBmp.width <= 0 || rawBmp.height <= 0) {
                            return@runCatching null
                        }
                        val rot = proxy.imageInfo.rotationDegrees
                        val mirror = !settings.lensFacingBack
                        val maxSide = maxOf(rawBmp.width, rawBmp.height)
                        // Fast 360px working canvas for silky live bokeh, 640px for webcam output
                        val targetMax = if (needWebcam) 640 else if (needAiBlur) 360 else 320
                        val scale = if (maxSide > targetMax) targetMax.toFloat() / maxSide.toFloat() else 1f
                        if (rot != 0 || scale < 0.99f || mirror) {
                            val m = Matrix().apply {
                                if (scale < 0.99f) postScale(scale, scale)
                                if (rot != 0) postRotate(rot.toFloat())
                                if (mirror) postScale(-1f, 1f)
                            }
                            val transformed = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
                            if (transformed !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                            transformed
                        } else {
                            rawBmp
                        }
                    }.getOrNull()
                }

                var currentBokehMode = if (needAiBlur && isRecording) BokehActiveMode.WARMING else BokehActiveMode.OFF

                // 1. Histogram + Exposure + Sharpness + Face Detection
                var computedFaces: List<DetectedFaceBox>? = null
                if (needTelemetry) {
                    lastTelemetryTimestampMs = now
                    val bins = IntArray(32)
                    var sampleCount = 0
                    var clipped = 0
                    var lumaSum = 0L
                    var gradientSum = 0L

                    val stepY = (height / 32).coerceAtLeast(2)
                    val stepX = (width / 44).coerceAtLeast(2)
                    val limit = yBuffer.limit()

                    var row = stepY
                    while (row < height - stepY) {
                        val rowOffset = row * yRowStride
                        var col = stepX
                        while (col < width - stepX) {
                            val idx = rowOffset + col
                            if (idx in 1 until (limit - 1)) {
                                val luma = yBuffer.get(idx).toInt() and 0xFF
                                val prev = yBuffer.get(idx - 1).toInt() and 0xFF
                                val next = yBuffer.get(idx + 1).toInt() and 0xFF
                                bins[luma shr 3]++
                                lumaSum += luma
                                if (luma >= 242) clipped++
                                gradientSum += abs(next - prev)
                                sampleCount++
                            }
                            col += stepX
                        }
                        row += stepY
                    }

                    val maxBin = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
                    val normalizedBins = bins.map { it.toFloat() / maxBin.toFloat() }
                    val avgLuma = if (sampleCount > 0) (lumaSum.toFloat() / sampleCount) / 255f else 0.5f
                    val clipPct = if (sampleCount > 0) (clipped.toFloat() / sampleCount) * 100f else 0f
                    val sharpness = if (sampleCount > 0) (gradientSum.toFloat() / sampleCount) / 32f else 0f

                    // Note: uprightBitmap is already mirrored for front camera, so pass isFrontCamera = false
                    computedFaces = if (needFace && allowHeavyBitmapWork && uprightBitmap != null && !uprightBitmap.isRecycled) {
                        aiProcessor.detectFaces(uprightBitmap, isFrontCamera = false)
                    } else {
                        emptyList()
                    }

                    onTelemetry(
                        FrameTelemetryResult(
                            histogramBins = normalizedBins,
                            clippedHighlightPercent = clipPct,
                            averageLuma = avgLuma,
                            sharpnessScore = sharpness.coerceIn(0f, 1f),
                            detectedFaces = computedFaces,
                            bokehMode = currentBokehMode,
                        )
                    )
                }

                // 2. Live AI Background Bokeh + Color LUT + Webcam Stream Emission
                val bmp = uprightBitmap
                if (bmp != null && !bmp.isRecycled) {
                    var processed = bmp
                    if (needAiBlur && !processed.isRecycled) {
                        val focusPt = focusCenterProvider()
                        val bokeh = aiProcessor.applyLiveBokehPreview(
                            source = processed,
                            strength = settings.aiBlurStrength,
                            focusCenterNorm = focusPt,
                        )
                        currentBokehMode = bokeh.mode
                        if (bokeh.bitmap !== processed && !processed.isRecycled) {
                            processed.recycle()
                            processed = bokeh.bitmap
                        }
                        if (needTelemetry) {
                            onTelemetry(
                                FrameTelemetryResult(
                                    histogramBins = emptyList(),
                                    clippedHighlightPercent = -1f,
                                    averageLuma = -1f,
                                    sharpnessScore = -1f,
                                    detectedFaces = computedFaces ?: emptyList(),
                                    bokehMode = currentBokehMode,
                                )
                            )
                        }
                    }

                    if (!processed.isRecycled) {
                        val graded = ColorGradingEngine.applyToBitmap(processed, settings.grading)
                        if (graded !== processed && !processed.isRecycled) {
                            processed.recycle()
                            processed = graded
                        }
                    }

                    if (needAiBlur && !processed.isRecycled) {
                        val previewCopy = processed.copy(Bitmap.Config.ARGB_8888, false)
                        onAiBlurPreviewFrame(previewCopy)
                    } else if (!needAiBlur) {
                        onAiBlurPreviewFrame(null)
                    }

                    if (needWebcam && !processed.isRecycled) {
                        val jpegBytes = synchronized(jpegStream) {
                            jpegStream.reset()
                            val ok = processed.compress(Bitmap.CompressFormat.JPEG, 78, jpegStream)
                            if (ok) jpegStream.toByteArray() else null
                        }
                        if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                            onJpegFrame(jpegBytes, processed.width, processed.height)
                        }
                    }

                    if (!processed.isRecycled) {
                        processed.recycle()
                    }
                } else if (!needAiBlur) {
                    onAiBlurPreviewFrame(null)
                }
            }
        } catch (_: Throwable) {
            // Never allow analyzer exceptions to crash camera pipeline
        }
    }
}
