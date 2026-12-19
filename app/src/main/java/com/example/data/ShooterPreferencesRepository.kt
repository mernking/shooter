package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.camera.AspectRatioFrame
import com.example.camera.CinemaFps
import com.example.camera.ColorGradingSettings
import com.example.camera.ColorProfile
import com.example.camera.DualCameraLayout
import com.example.camera.ManualCameraSettings
import com.example.camera.ShutterAngle
import com.example.camera.VideoBitrateTier
import com.example.camera.VideoResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shooterDataStore: DataStore<Preferences> by preferencesDataStore(name = "shooter_cinema_prefs")

class ShooterPreferencesRepository(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val BITRATE = stringPreferencesKey("bitrate")
        val FPS = stringPreferencesKey("fps")
        val SHUTTER_ANGLE = stringPreferencesKey("shutter_angle")
        val ASPECT_FRAME = stringPreferencesKey("aspect_frame")
        val CUSTOM_ASPECT_W = intPreferencesKey("custom_aspect_w")
        val CUSTOM_ASPECT_H = intPreferencesKey("custom_aspect_h")
        val DUAL_LAYOUT = stringPreferencesKey("dual_layout")
        val COLOR_PROFILE = stringPreferencesKey("color_profile")
        val CONTRAST = floatPreferencesKey("contrast")
        val SATURATION = floatPreferencesKey("saturation")
        val WARMTH = floatPreferencesKey("warmth")
        val SHADOW_LIFT = floatPreferencesKey("shadow_lift")
        val GRID_ENABLED = booleanPreferencesKey("grid_enabled")
        val HISTOGRAM_ENABLED = booleanPreferencesKey("histogram_enabled")
        val STABILIZATION_ENABLED = booleanPreferencesKey("stabilization_enabled")
        val FOCUS_PEAKING_ENABLED = booleanPreferencesKey("focus_peaking_enabled")
        val ZEBRA_ENABLED = booleanPreferencesKey("zebra_enabled")
        val AI_BLUR_ENABLED = booleanPreferencesKey("ai_blur_enabled")
        val FACE_DETECTION_ENABLED = booleanPreferencesKey("face_detection_enabled")
        val AUDIO_CAPTURE_ENABLED = booleanPreferencesKey("audio_capture_enabled")
        val CUSTOM_STORAGE_URI = stringPreferencesKey("custom_storage_uri")
        val CUSTOM_STORAGE_LABEL = stringPreferencesKey("custom_storage_label")
        val WEBCAM_PORT = intPreferencesKey("webcam_port")
    }

    val savedDefaults: Flow<ManualCameraSettings> = context.shooterDataStore.data.map { prefs ->
        val res = runCatching { VideoResolution.valueOf(prefs[Keys.RESOLUTION] ?: "") }
            .getOrDefault(VideoResolution.UHD_4K)
        val bitrate = runCatching { VideoBitrateTier.valueOf(prefs[Keys.BITRATE] ?: "") }
            .getOrDefault(VideoBitrateTier.PRO)
        val fps = runCatching { CinemaFps.valueOf(prefs[Keys.FPS] ?: "") }
            .getOrDefault(CinemaFps.FPS_24)
        val angle = runCatching { ShutterAngle.valueOf(prefs[Keys.SHUTTER_ANGLE] ?: "") }
            .getOrDefault(ShutterAngle.ANGLE_180)
        val frame = runCatching { AspectRatioFrame.valueOf(prefs[Keys.ASPECT_FRAME] ?: "") }
            .getOrDefault(AspectRatioFrame.RATIO_FULL)
        val dualLayout = runCatching { DualCameraLayout.valueOf(prefs[Keys.DUAL_LAYOUT] ?: "") }
            .getOrDefault(DualCameraLayout.PIP)
        val profile = runCatching { ColorProfile.valueOf(prefs[Keys.COLOR_PROFILE] ?: "") }
            .getOrDefault(ColorProfile.REC_709)

        ManualCameraSettings(
            resolution = res,
            bitrateTier = bitrate,
            cinemaFps = fps,
            shutterAngle = angle,
            aspectFrame = frame,
            customAspectWidth = (prefs[Keys.CUSTOM_ASPECT_W] ?: 21).coerceIn(1, 99),
            customAspectHeight = (prefs[Keys.CUSTOM_ASPECT_H] ?: 9).coerceIn(1, 99),
            dualLayout = dualLayout,
            gridOverlayEnabled = prefs[Keys.GRID_ENABLED] ?: true,
            histogramEnabled = prefs[Keys.HISTOGRAM_ENABLED] ?: true,
            stabilizationEnabled = prefs[Keys.STABILIZATION_ENABLED] ?: true,
            focusPeakingEnabled = prefs[Keys.FOCUS_PEAKING_ENABLED] ?: false,
            zebraEnabled = prefs[Keys.ZEBRA_ENABLED] ?: false,
            aiBlurEnabled = prefs[Keys.AI_BLUR_ENABLED] ?: false,
            faceDetectionEnabled = prefs[Keys.FACE_DETECTION_ENABLED] ?: true,
            audioCaptureEnabled = prefs[Keys.AUDIO_CAPTURE_ENABLED] ?: true,
            customStorageTreeUri = prefs[Keys.CUSTOM_STORAGE_URI],
            customStorageLabel = prefs[Keys.CUSTOM_STORAGE_LABEL] ?: "Default (Movies/Shooter)",
            grading = ColorGradingSettings(
                profile = profile,
                contrast = prefs[Keys.CONTRAST] ?: 1.0f,
                saturation = prefs[Keys.SATURATION] ?: 1.0f,
                warmth = prefs[Keys.WARMTH] ?: 0.0f,
                shadowLift = prefs[Keys.SHADOW_LIFT] ?: 0.0f,
            ),
        )
    }

    val webcamPort: Flow<Int> = context.shooterDataStore.data.map { prefs ->
        prefs[Keys.WEBCAM_PORT] ?: 8080
    }

    suspend fun saveSettings(settings: ManualCameraSettings) {
        context.shooterDataStore.edit { prefs ->
            prefs[Keys.RESOLUTION] = settings.resolution.name
            prefs[Keys.BITRATE] = settings.bitrateTier.name
            prefs[Keys.FPS] = settings.cinemaFps.name
            prefs[Keys.SHUTTER_ANGLE] = settings.shutterAngle.name
            prefs[Keys.ASPECT_FRAME] = settings.aspectFrame.name
            prefs[Keys.CUSTOM_ASPECT_W] = settings.customAspectWidth
            prefs[Keys.CUSTOM_ASPECT_H] = settings.customAspectHeight
            prefs[Keys.DUAL_LAYOUT] = settings.dualLayout.name
            prefs[Keys.COLOR_PROFILE] = settings.grading.profile.name
            prefs[Keys.CONTRAST] = settings.grading.contrast
            prefs[Keys.SATURATION] = settings.grading.saturation
            prefs[Keys.WARMTH] = settings.grading.warmth
            prefs[Keys.SHADOW_LIFT] = settings.grading.shadowLift
            prefs[Keys.GRID_ENABLED] = settings.gridOverlayEnabled
            prefs[Keys.HISTOGRAM_ENABLED] = settings.histogramEnabled
            prefs[Keys.STABILIZATION_ENABLED] = settings.stabilizationEnabled
            prefs[Keys.FOCUS_PEAKING_ENABLED] = settings.focusPeakingEnabled
            prefs[Keys.ZEBRA_ENABLED] = settings.zebraEnabled
            prefs[Keys.AI_BLUR_ENABLED] = settings.aiBlurEnabled
            prefs[Keys.FACE_DETECTION_ENABLED] = settings.faceDetectionEnabled
            prefs[Keys.AUDIO_CAPTURE_ENABLED] = settings.audioCaptureEnabled
            if (settings.customStorageTreeUri != null) {
                prefs[Keys.CUSTOM_STORAGE_URI] = settings.customStorageTreeUri
            } else {
                prefs.remove(Keys.CUSTOM_STORAGE_URI)
            }
            prefs[Keys.CUSTOM_STORAGE_LABEL] = settings.customStorageLabel
        }
    }

    suspend fun saveWebcamPort(port: Int) {
        context.shooterDataStore.edit { prefs ->
            prefs[Keys.WEBCAM_PORT] = port
        }
    }
}
