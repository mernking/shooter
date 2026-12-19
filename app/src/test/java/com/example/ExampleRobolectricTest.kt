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

    @Test
    fun customAspectRatio_computesCorrectFloatAndLabel() {
        val custom = ManualCameraSettings(
            aspectFrame = AspectRatioFrame.RATIO_CUSTOM,
            customAspectWidth = 21,
            customAspectHeight = 9,
        )
        assertEquals("21:9", custom.activeAspectLabel())
        assertEquals(21f / 9f, custom.effectiveAspectRatioFloat(), 0.001f)
    }

    @Test
    fun dualCameraLayoutsAndAudioDefaults_areConfigured() {
        val defaults = ManualCameraSettings()
        assertTrue(defaults.audioCaptureEnabled)
        assertEquals(4, com.example.camera.DualCameraLayout.entries.size)
        assertEquals("Default (Movies/Shooter)", defaults.customStorageLabel)
    }

    @Test
    fun videoRecordingDefaults_prioritizeFastSmoothCaptureAndPortraitPostProcess() {
        val defaults = ManualCameraSettings()
        assertEquals(com.example.camera.VideoResolution.FHD_1080, defaults.resolution)
        assertEquals(com.example.camera.CinemaFps.FPS_30, defaults.cinemaFps)
        assertEquals(com.example.camera.VideoBitrateTier.HIGH, defaults.bitrateTier)
        assertTrue(defaults.autoProcessPortraitVideo)
        assertTrue(defaults.aiBlurStrength in 0.6f..0.85f)
    }

    @Test
    fun bokehActiveModesAndPostProcessingState_areValid() {
        assertEquals("", com.example.camera.BokehActiveMode.OFF.badge)
        assertEquals("AI PERSON BOKEH", com.example.camera.BokehActiveMode.AI_PERSON.badge)
        assertEquals("OPTICAL DOF BOKEH", com.example.camera.BokehActiveMode.OPTICAL_DOF.badge)
        assertEquals("AI BOKEH...", com.example.camera.BokehActiveMode.WARMING.badge)

        val idle = com.example.camera.PostProcessingState()
        assertEquals(false, idle.isProcessing)
        assertEquals(0f, idle.progress, 0.001f)
        assertEquals(0, idle.currentFrame)
        assertEquals(0, idle.totalFrames)
    }
}
