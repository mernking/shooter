package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.camera.AspectRatioFrame
import com.example.camera.ColorGradingEngine
import com.example.camera.ColorGradingSettings
import com.example.camera.ColorProfile
import com.example.camera.ManualCameraSettings
import com.example.camera.QuickControlSlot
import com.example.camera.ShutterAngle
import com.example.camera.formatTimecode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun appName_isShooter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Shooter", appName)
    }

    @Test
    fun defaultCameraSettings_useFullScreenViewportAndFaceDetection() {
        val defaults = ManualCameraSettings()
        assertEquals(AspectRatioFrame.RATIO_FULL, defaults.aspectFrame)
        assertTrue(defaults.faceDetectionEnabled)
        assertEquals(5, QuickControlSlot.entries.size)
    }

    @Test
    fun colorGradingMatrix_generatesValidProfiles() {
        ColorProfile.entries.forEach { profile ->
            val matrix = ColorGradingEngine.buildColorMatrix(
                ColorGradingSettings(profile = profile, contrast = 1.1f, saturation = 1.05f)
            )
            assertEquals(20, matrix.array.size)
        }
    }

    @Test
    fun kelvinToRggbGains_returnsBoundedChannelGains() {
        val warm = ColorGradingEngine.kelvinToRggbGains(2800, tint = 0f)
        val cool = ColorGradingEngine.kelvinToRggbGains(7200, tint = 10f)
        assertNotNull(warm)
        assertNotNull(cool)
        assertTrue(warm.blue > cool.blue)
        assertTrue(cool.red > warm.red)
    }

    @Test
    fun timecodeFormatting_matchesCinemaFormat() {
        assertEquals("00:01:05:00", formatTimecode(65_000L))
    }

    @Test
    fun shutterAngleComputation_matchesCinemaRule() {
        val ns = ColorGradingEngine.computeShutterFromAngle(24, ShutterAngle.ANGLE_180)
        assertTrue(ns in 20_000_000L..21_000_000L)
    }
}
