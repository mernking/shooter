package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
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
)

class FrameAnalyzer(
    private val settingsProvider: () -> ManualCameraSettings,
    private val shouldEmitJpeg: () -> Boolean,
    private val aiProcessor: AiVisionProcessor,
    private val onTelemetry: (FrameTelemetryResult) -> Unit,
    private val onAiBlurPreviewFrame: (Bitmap?) -> Unit,
    private val onJpegFrame: (ByteArray, Int, Int) -> Unit,
) : ImageAnalysis.Analyzer {

    private var lastTelemetryTimestampMs = 0L
    private var lastFrameProcessMs = 0L

    override fun analyze(image: ImageProxy) {
        image.use { proxy ->
            val now = System.currentTimeMillis()
            val settings = settingsProvider()
            val yPlane = proxy.planes[0]
            val yBuffer = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val width = proxy.width
            val height = proxy.height

            val needTelemetry = now - lastTelemetryTimestampMs >= 95L
            val needAiBlur = settings.aiBlurEnabled
            val needFace = settings.faceDetectionEnabled
            val needWebcam = shouldEmitJpeg()

            // Convert frame to Bitmap only when Face Detection, AI Blur, or Webcam Streaming needs it
            var uprightBitmap: Bitmap? = null
            if ((needAiBlur || needWebcam || (needTelemetry && needFace)) && now - lastFrameProcessMs >= 33L) {
                lastFrameProcessMs = now
                uprightBitmap = runCatching {
                    val nv21 = imageProxyToNv21(proxy)
                    val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
                    val rawOut = ByteArrayOutputStream()
                    yuvImage.compressToJpeg(Rect(0, 0, width, height), 78, rawOut)
                    val rawJpeg = rawOut.toByteArray()
                    val decoded = BitmapFactory.decodeByteArray(rawJpeg, 0, rawJpeg.size)
                    if (decoded != null) {
                        val rot = proxy.imageInfo.rotationDegrees
                        if (rot != 0) {
                            val m = Matrix().apply { postRotate(rot.toFloat()) }
                            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                            decoded.recycle()
                            rotated
                        } else {
                            decoded
                        }
                    } else {
                        null
                    }
                }.getOrNull()
            }

            // 1. Telemetry + Face Detection
            if (needTelemetry) {
                lastTelemetryTimestampMs = now
                val bins = IntArray(32)
                var sampleCount = 0
                var clipped = 0
                var lumaSum = 0L
                var gradientSum = 0L

                val stepY = (height / 40).coerceAtLeast(2)
                val stepX = (width / 56).coerceAtLeast(2)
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

                val faces = if (needFace && uprightBitmap != null) {
                    aiProcessor.detectFaces(uprightBitmap, isFrontCamera = !settings.lensFacingBack)
                } else {
                    emptyList()
                }

                onTelemetry(
                    FrameTelemetryResult(
                        histogramBins = normalizedBins,
                        clippedHighlightPercent = clipPct,
                        averageLuma = avgLuma,
                        sharpnessScore = sharpness.coerceIn(0f, 1f),
                        detectedFaces = faces,
                    )
                )
            }

            // 2. AI Auto Background Blur + Color LUT + Webcam Stream Emission
            val bmp = uprightBitmap
            if (bmp != null) {
                var processed = bmp
                if (needAiBlur) {
                    val blurred = aiProcessor.applyAiBackgroundBlur(processed, settings.aiBlurStrength)
                    if (blurred !== processed) {
                        processed.recycle()
                        processed = blurred
                    }
                }

                val graded = ColorGradingEngine.applyToBitmap(processed, settings.grading)
                if (graded !== processed) {
                    processed.recycle()
                    processed = graded
                }

                if (needAiBlur) {
                    val previewCopy = if (!settings.lensFacingBack) {
                        val mirrored = aiProcessor.rotateBitmap(processed, 0, mirrorHorizontal = true)
                        mirrored
                    } else {
                        processed.copy(Bitmap.Config.ARGB_8888, false)
                    }
                    onAiBlurPreviewFrame(previewCopy)
                } else {
                    onAiBlurPreviewFrame(null)
                }

                if (needWebcam) {
                    val out = ByteArrayOutputStream()
                    processed.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    onJpegFrame(out.toByteArray(), processed.width, processed.height)
                }

                processed.recycle()
            } else if (!needAiBlur) {
                onAiBlurPreviewFrame(null)
            }
        }
    }

    private fun imageProxyToNv21(image: ImageProxy): ByteArray {
        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 4
        val nv21 = ByteArray(ySize + uvSize * 2)

        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        var rowStride = image.planes[0].rowStride
        var pos = 0
        if (rowStride == width) {
            yBuffer.rewind()
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                yBuffer.position(row * rowStride)
                yBuffer.get(nv21, pos, width)
                pos += width
            }
        }

        rowStride = image.planes[2].rowStride
        val pixelStride = image.planes[2].pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2

        if (pixelStride == 2 && rowStride == width) {
            vBuffer.rewind()
            val vLen = vBuffer.remaining().coerceAtMost(uvSize * 2)
            vBuffer.get(nv21, ySize, vLen)
        } else {
            for (row in 0 until chromaHeight) {
                for (col in 0 until chromaWidth) {
                    val vIndex = row * rowStride + col * pixelStride
                    val uIndex = row * image.planes[1].rowStride + col * image.planes[1].pixelStride
                    if (vIndex < vBuffer.limit() && uIndex < uBuffer.limit()) {
                        nv21[pos++] = vBuffer.get(vIndex)
                        nv21[pos++] = uBuffer.get(uIndex)
                    }
                }
            }
        }
        return nv21
    }
}
