package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.hardware.camera2.params.RggbChannelVector
import androidx.compose.ui.graphics.ColorFilter
import kotlin.math.ln
import kotlin.math.pow

object ColorGradingEngine {

    /**
     * Builds an Android 4x5 ColorMatrix combining the chosen cinema LUT profile
     * with user contrast, saturation, warmth, and shadow lift controls.
     */
    fun buildColorMatrix(settings: ColorGradingSettings): ColorMatrix {
        val matrix = ColorMatrix()

        // 1. Base LUT profile matrix
        val profileMatrix = when (settings.profile) {
            ColorProfile.REC_709 -> ColorMatrix()
            ColorProfile.SHOOTER_LOG -> {
                // Flat low-contrast log curve preserving shadow & highlight headroom
                ColorMatrix(
                    floatArrayOf(
                        0.76f, 0.06f, 0.06f, 0f, 22f,
                        0.05f, 0.78f, 0.05f, 0f, 22f,
                        0.06f, 0.06f, 0.76f, 0f, 24f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
            ColorProfile.CINE_TEAL_ORANGE -> {
                // Warm skin-tone highlights + cool teal shadows
                ColorMatrix(
                    floatArrayOf(
                        1.18f, -0.05f, -0.05f, 0f, 6f,
                        0.02f, 1.02f, 0.04f, 0f, -4f,
                        -0.08f, 0.10f, 1.14f, 0f, 6f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
            ColorProfile.KODAK_2383 -> {
                // Classic warm analog film print emulation
                ColorMatrix(
                    floatArrayOf(
                        1.16f, 0.04f, -0.04f, 0f, 4f,
                        0.02f, 1.06f, -0.02f, 0f, 0f,
                        -0.06f, -0.02f, 0.94f, 0f, -4f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
            ColorProfile.NOIR_BW -> {
                // Monochrome with red-channel contrast boost for dramatic sky/skin separation
                ColorMatrix(
                    floatArrayOf(
                        0.38f, 0.52f, 0.10f, 0f, -8f,
                        0.38f, 0.52f, 0.10f, 0f, -8f,
                        0.38f, 0.52f, 0.10f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
            ColorProfile.NIGHT_BOOST -> {
                // Clean shadow recovery & brightness lift for dark scenes
                ColorMatrix(
                    floatArrayOf(
                        1.28f, 0f, 0f, 0f, 24f,
                        0f, 1.32f, 0f, 0f, 26f,
                        0f, 0f, 1.28f, 0f, 24f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
        }
        matrix.postConcat(profileMatrix)

        // 2. Saturation adjustment (skip if Noir B&W already monochrome)
        if (settings.profile != ColorProfile.NOIR_BW && settings.saturation != 1.0f) {
            val sat = ColorMatrix()
            sat.setSaturation(settings.saturation.coerceIn(0f, 2f))
            matrix.postConcat(sat)
        }

        // 3. Contrast & Shadow Lift
        val c = settings.contrast.coerceIn(0.5f, 1.6f)
        val translate = (-0.5f * c + 0.5f) * 255f + (settings.shadowLift * 120f)
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        matrix.postConcat(contrastMatrix)

        // 4. Warmth (Red/Blue balance)
        if (settings.warmth != 0f) {
            val w = settings.warmth * 60f
            val warmMatrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, w,
                    0f, 1f, 0f, 0f, w * 0.2f,
                    0f, 0f, 1f, 0f, -w,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            matrix.postConcat(warmMatrix)
        }

        return matrix
    }

    fun toComposeColorFilter(settings: ColorGradingSettings): ColorFilter? {
        val isIdentity = settings.profile == ColorProfile.REC_709 &&
            settings.contrast == 1.0f &&
            settings.saturation == 1.0f &&
            settings.warmth == 0.0f &&
            settings.shadowLift == 0.0f
        if (isIdentity) return null
        val androidMatrix = buildColorMatrix(settings)
        return ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix(androidMatrix.array)
        )
    }

    fun applyToBitmap(source: Bitmap, settings: ColorGradingSettings): Bitmap {
        val isIdentity = settings.profile == ColorProfile.REC_709 &&
            settings.contrast == 1.0f &&
            settings.saturation == 1.0f &&
            settings.warmth == 0.0f &&
            settings.shadowLift == 0.0f
        if (isIdentity) return source

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(settings))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Converts Kelvin (2500K..8000K) and Tint (-50..50) into Camera2 RGGB channel gains
     * using Tanner Helland's blackbody approximation normalized to green = 1.0.
     */
    fun kelvinToRggbGains(kelvin: Int, tint: Float = 0f): RggbChannelVector {
        val temp = kelvin.coerceIn(2000, 10000) / 100.0
        val red = if (temp <= 66.0) {
            255.0
        } else {
            val r = temp - 60.0
            (329.698727446 * r.pow(-0.1332047592)).coerceIn(0.0, 255.0)
        }
        val green = if (temp <= 66.0) {
            (99.4708025861 * ln(temp) - 161.1195681661).coerceIn(0.0, 255.0)
        } else {
            val g = temp - 60.0
            (288.1221695283 * g.pow(-0.0755148492)).coerceIn(0.0, 255.0)
        }
        val blue = when {
            temp >= 66.0 -> 255.0
            temp <= 19.0 -> 0.0
            else -> {
                val b = temp - 10.0
                (138.5177312231 * ln(b) - 305.0447927307).coerceIn(0.0, 255.0)
            }
        }

        // Camera2 gains correct scene illumination (inverse of illuminant color)
        val rGain = (green / red.coerceAtLeast(1.0)).toFloat().coerceIn(0.7f, 3.5f)
        val bGain = (green / blue.coerceAtLeast(1.0)).toFloat().coerceIn(0.7f, 3.5f)
        val gTintFactor = (1.0f + (-tint / 100f) * 0.35f).coerceIn(0.75f, 1.35f)

        return RggbChannelVector(rGain, gTintFactor, gTintFactor, bGain)
    }

    fun formatShutterSpeed(ns: Long): String {
        if (ns <= 0L) return "AUTO"
        val sec = ns / 1_000_000_000.0
        return if (sec >= 0.4) {
            String.format("%.1fs", sec)
        } else {
            val denom = (1_000_000_000.0 / ns).toInt().coerceAtLeast(1)
            if (denom >= 1000) {
                String.format("1/%.1fk", denom / 1000.0)
            } else {
                "1/$denom"
            }
        }
    }

    fun computeShutterFromAngle(fps: Int, angle: ShutterAngle): Long {
        // Shutter time = (angle / 360) * (1 / fps)
        val seconds = (angle.degrees / 360.0) / fps.coerceAtLeast(1)
        return (seconds * 1_000_000_000.0).toLong()
    }
}
