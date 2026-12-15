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
import java.util.concurrent.TimeUnit
import kotlin.math.abs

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

    fun detectFaces(
        bitmap: Bitmap,
        isFrontCamera: Boolean,
    ): List<DetectedFaceBox> {
        val now = System.currentTimeMillis()
        if (now - lastFaceTimestampMs < 75L) {
            return cachedFaces
        }
        lastFaceTimestampMs = now

        return runCatching {
            val input = InputImage.fromBitmap(bitmap, 0)
            val faces = Tasks.await(faceDetector.process(input), 120, TimeUnit.MILLISECONDS)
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
     * Applies ML Kit Selfie Segmentation to separate foreground subject from background
     * and composites a smooth DSLR f/1.4 stack-blurred bokeh background.
     */
    fun applyAiBackgroundBlur(
        source: Bitmap,
        strength: Float,
    ): Bitmap {
        return runCatching {
            val input = InputImage.fromBitmap(source, 0)
            val mask = Tasks.await(segmenter.process(input), 140, TimeUnit.MILLISECONDS)
            val maskBuffer: ByteBuffer = mask.buffer
            val maskW = mask.width
            val maskH = mask.height
            maskBuffer.rewind()

            val w = source.width
            val h = source.height

            // Downscale 4x for ultra-fast real-time bokeh blur
            val blurScale = 4
            val bw = (w / blurScale).coerceAtLeast(16)
            val bh = (h / blurScale).coerceAtLeast(16)
            val small = Bitmap.createScaledBitmap(source, bw, bh, true)
            val radius = (strength.coerceIn(0.2f, 1f) * 14).toInt().coerceIn(3, 18)
            val blurredSmall = fastBoxBlur(small, radius)
            if (blurredSmall !== small) small.recycle()
            val blurredFull = Bitmap.createScaledBitmap(blurredSmall, w, h, true)
            blurredSmall.recycle()

            val srcPixels = IntArray(w * h)
            val blurPixels = IntArray(w * h)
            val outPixels = IntArray(w * h)
            source.getPixels(srcPixels, 0, w, 0, 0, w, h)
            blurredFull.getPixels(blurPixels, 0, w, 0, 0, w, h)
            blurredFull.recycle()

            val maskFloats = FloatArray(maskW * maskH)
            maskBuffer.asFloatBuffer().get(maskFloats)

            for (y in 0 until h) {
                val my = (y * maskH) / h
                val maskRow = my * maskW
                val rowOffset = y * w
                for (x in 0 until w) {
                    val mx = (x * maskW) / w
                    val conf = maskFloats[maskRow + mx].coerceIn(0f, 1f)
                    // Soft feathered transition around subject edges
                    val alpha = ((conf - 0.35f) / 0.45f).coerceIn(0f, 1f)
                    val idx = rowOffset + x
                    if (alpha >= 0.98f) {
                        outPixels[idx] = srcPixels[idx]
                    } else if (alpha <= 0.02f) {
                        outPixels[idx] = blurPixels[idx]
                    } else {
                        val fg = srcPixels[idx]
                        val bg = blurPixels[idx]
                        val inv = 1f - alpha
                        val r = ((Color.red(fg) * alpha) + (Color.red(bg) * inv)).toInt()
                        val g = ((Color.green(fg) * alpha) + (Color.green(bg) * inv)).toInt()
                        val b = ((Color.blue(fg) * alpha) + (Color.blue(bg) * inv)).toInt()
                        outPixels[idx] = Color.rgb(r, g, b)
                    }
                }
            }

            Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        }.getOrDefault(source)
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Int, mirrorHorizontal: Boolean): Bitmap {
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
        // Horizontal pass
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
        // Vertical pass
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
