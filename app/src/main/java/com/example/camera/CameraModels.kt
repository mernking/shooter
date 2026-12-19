package com.example.camera

import android.net.Uri
import android.util.Range
import android.util.Rational

enum class CaptureMode(val label: String, val badge: String) {
    CINE("CINE", "PRO CINE"),
    YT_PORTRAIT("YT 16:9", "YT HOLD"),
    PHOTO_RAW("RAW+J", "DSLR"),
    NIGHT("NIGHT", "LOW-LIGHT"),
    WEBCAM("WEBCAM", "PC CAM"),
}

enum class QuickControlSlot(val shortLabel: String, val title: String) {
    LLB("LLB", "Low-Light Boost"),
    LUT("LUT", "Color Grading"),
    SHUTTER("SS", "Shutter Speed / Angle"),
    AI_BLUR("BLUR", "AI Bokeh Blur"),
    FACE_AF("FACE", "Face Detection AF"),
}

enum class ExposureMode(val shortLabel: String, val title: String) {
    MANUAL("M", "Manual Exposure"),
    SHUTTER_PRIORITY("S", "Shutter / EV"),
    INTELLIGENT_AUTO("I", "Intelligent Auto"),
}

enum class FocusMode(val shortLabel: String, val title: String) {
    AF_S("AF-S", "Single AF"),
    AF_C("AF-C", "Continuous AF"),
    MF("MF", "Manual Focus"),
}

enum class AspectRatioFrame(val label: String, val rational: Rational) {
    RATIO_FULL("FULL", Rational(9, 16)),
    RATIO_16_9("16:9", Rational(16, 9)),
    RATIO_9_16("9:16", Rational(9, 16)),
    RATIO_4_3("4:3", Rational(4, 3)),
    RATIO_1_1("1:1", Rational(1, 1)),
    RATIO_239_1("2.39:1", Rational(239, 100)),
    RATIO_CUSTOM("CUSTOM", Rational(21, 9)),
}

enum class DualCameraLayout(val label: String, val description: String) {
    PIP("PiP", "Main full-screen + inset corner cam"),
    PODCAST("Podcast", "50/50 split for two hosts"),
    GRID("Grid", "Balanced studio 2-up grid"),
    DIRECTORS("Director", "70/30 hero + side reaction cam"),
}

data class CameraLensOption(
    val id: String,
    val label: String,
    val badge: String,
    val isBack: Boolean,
    val focalMm: Int,
)

data class AudioInputDeviceOption(
    val id: Int?,
    val name: String,
    val typeLabel: String,
)

enum class VideoResolution(val label: String, val shortLabel: String) {
    UHD_4K("4K UHD", "4K"),
    FHD_1080("1080p FHD", "FHD"),
    HD_720("720p HD", "HD"),
}

enum class VideoBitrateTier(val label: String, val bps: Int) {
    STANDARD("25 Mbps", 25_000_000),
    HIGH("50 Mbps", 50_000_000),
    PRO("80 Mbps", 80_000_000),
    CINEMA_MAX("120 Mbps", 120_000_000),
}

enum class CinemaFps(val label: String, val fps: Int) {
    FPS_24("23.98", 24),
    FPS_30("30", 30),
    FPS_60("60", 60),
}

enum class BokehActiveMode(val badge: String) {
    OFF(""),
    WARMING("AI BOKEH..."),
    AI_PERSON("AI PERSON BOKEH"),
    OPTICAL_DOF("OPTICAL DOF BOKEH"),
}

data class PostProcessingState(
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val statusText: String = "",
    val sourceClipName: String = "",
    val outputUri: Uri? = null,
)

enum class ShutterAngle(val label: String, val degrees: Int) {
    ANGLE_90("90.0°", 90),
    ANGLE_180("180.0°", 180),
    ANGLE_270("270.0°", 270),
    ANGLE_360("360.0°", 360),
}

enum class ColorProfile(val displayName: String, val shortCode: String, val description: String) {
    REC_709("Rec.709", "709", "Broadcast true-to-life color"),
    SHOOTER_LOG("Shooter Log", "LOG", "Flat cine curve for grading"),
    CINE_TEAL_ORANGE("Teal & Orange", "T&O", "Blockbuster cinema contrast"),
    KODAK_2383("Film 2383", "2383", "Warm analog film print look"),
    NOIR_BW("Noir B&W", "NOIR", "High-contrast monochrome"),
    NIGHT_BOOST("Night Vision", "LUMEN", "Shadow-lifted dark scene LUT"),
}

data class ColorGradingSettings(
    val profile: ColorProfile = ColorProfile.REC_709,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f,
    val shadowLift: Float = 0.0f,
)

data class ManualCameraSettings(
    val captureMode: CaptureMode = CaptureMode.CINE,
    val activeQuickSlot: QuickControlSlot = QuickControlSlot.LUT,
    val exposureMode: ExposureMode = ExposureMode.SHUTTER_PRIORITY,
    val focusMode: FocusMode = FocusMode.AF_C,
    val lensFacingBack: Boolean = true,
    val selectedCameraId: String? = null,
    val dualCameraEnabled: Boolean = false,
    val secondaryCameraId: String? = null,
    val dualLayout: DualCameraLayout = DualCameraLayout.PIP,
    val iso: Int = 400,
    val shutterSpeedNs: Long = 20_833_333L,
    val shutterAngle: ShutterAngle = ShutterAngle.ANGLE_180,
    val useShutterAngle: Boolean = true,
    val evIndex: Int = 0,
    val manualFocusNormalized: Float = 0.25f,
    val awbAuto: Boolean = true,
    val kelvin: Int = 5600,
    val tint: Float = 0f,
    val aeLocked: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val aspectFrame: AspectRatioFrame = AspectRatioFrame.RATIO_FULL,
    val customAspectWidth: Int = 21,
    val customAspectHeight: Int = 9,
    val resolution: VideoResolution = VideoResolution.FHD_1080,
    val bitrateTier: VideoBitrateTier = VideoBitrateTier.HIGH,
    val cinemaFps: CinemaFps = CinemaFps.FPS_30,
    val stabilizationEnabled: Boolean = true,
    val lowLightBoostEnabled: Boolean = false,
    val aiBlurEnabled: Boolean = false,
    val aiBlurStrength: Float = 0.72f,
    val autoProcessPortraitVideo: Boolean = true,
    val faceDetectionEnabled: Boolean = true,
    val torchEnabled: Boolean = false,
    val hdr10BitEnabled: Boolean = false,
    val focusPeakingEnabled: Boolean = false,
    val zebraEnabled: Boolean = false,
    val gridOverlayEnabled: Boolean = true,
    val histogramEnabled: Boolean = true,
    val cleanHudMode: Boolean = false,
    val audioCaptureEnabled: Boolean = true,
    val selectedAudioDeviceId: Int? = null,
    val customStorageTreeUri: String? = null,
    val customStorageLabel: String = "Default (Movies/Shooter)",
    val grading: ColorGradingSettings = ColorGradingSettings(),
) {
    fun effectiveAspectRatioFloat(): Float {
        return if (aspectFrame == AspectRatioFrame.RATIO_CUSTOM) {
            customAspectWidth.coerceAtLeast(1).toFloat() / customAspectHeight.coerceAtLeast(1).toFloat()
        } else {
            aspectFrame.rational.toFloat()
        }
    }

    fun activeAspectLabel(): String {
        return if (aspectFrame == AspectRatioFrame.RATIO_CUSTOM) {
            "${customAspectWidth}:${customAspectHeight}"
        } else {
            aspectFrame.label
        }
    }
}

data class CameraHardwareCapabilities(
    val isoRange: Range<Int> = Range(50, 6400),
    val exposureTimeRangeNs: Range<Long> = Range(100_000L, 250_000_000L),
    val evRange: Range<Int> = Range(-12, 12),
    val evStep: Float = 0.33f,
    val minFocusDistanceDiopters: Float = 10f,
    val apertureFNumber: Float = 1.8f,
    val minZoom: Float = 1.0f,
    val maxZoom: Float = 8.0f,
    val supportsRaw: Boolean = false,
    val supportsLowLightBoost: Boolean = false,
    val supports4K: Boolean = true,
    val supports60Fps: Boolean = true,
    val focalLengthMm: Int = 26,
    val availableLenses: List<CameraLensOption> = emptyList(),
    val supportsDualConcurrent: Boolean = false,
)

data class DetectedFaceBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val trackingId: Int? = null,
)

data class DeviceTelemetry(
    val batteryPercent: Int = 85,
    val freeStorageGb: Float = 64.0f,
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val histogramBins: List<Float> = List(32) { 0.1f },
    val audioLevelCh1: Float = 0.05f,
    val audioLevelCh2: Float = 0.05f,
    val clippedHighlightPercent: Float = 0f,
    val sharpnessScore: Float = 0f,
    val lowLightBoostActive: Boolean = false,
    val averageLuma: Float = 0.5f,
    val detectedFaces: List<DetectedFaceBox> = emptyList(),
    val bokehMode: BokehActiveMode = BokehActiveMode.OFF,
)

data class RecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val recordedBytes: Long = 0L,
    val currentClipName: String = "",
    val flaggedMarkersMs: List<Long> = emptyList(),
)

data class CapturedMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean,
    val isRaw: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val resolutionLabel: String,
    val localFilePath: String? = null,
)

data class WebcamServerStatus(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val localUrls: List<String> = emptyList(),
    val connectedClients: Int = 0,
    val framesStreamed: Long = 0L,
    val streamResolution: String = "1280x720",
    val lastError: String? = null,
)
