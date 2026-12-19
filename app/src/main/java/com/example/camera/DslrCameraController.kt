package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.CamcorderProfile
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import android.util.Range
import android.util.Rational
import android.util.Size
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CompositionSettings
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.LowLightBoostState
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.AudioSpec
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileDescriptorOutputOptions
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.MediaLibraryRepository
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class DslrCameraController(
    private val context: Context,
    private val mediaRepository: MediaLibraryRepository,
    private val aiProcessor: AiVisionProcessor,
) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var activeSafPfd: ParcelFileDescriptor? = null
    private var previewViewRef: PreviewView? = null

    private var lastBoundSignature: String = ""

    // Coalesces high-frequency dial drags so Camera2 binder calls never queue up
    private val isCamera2Busy = AtomicBoolean(false)
    private val pendingCamera2Settings = AtomicReference<ManualCameraSettings?>(null)
    private var lastAppliedZoom = -1f
    private var lastAppliedTorch = false
    private var lastAppliedLlb = false
    private var lastAppliedEv = Int.MIN_VALUE

    // Prevents duplicate overlapping async bindCamera calls (e.g. LaunchedEffect + ON_RESUME race)
    @Volatile
    private var inFlightBindSignature: String = ""

    // Cache resolved Recorder capabilities source + supported qualities per camera & dynamic range
    private val videoCapsCache = mutableMapOf<String, Pair<Int, List<Quality>>>()

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        settings: ManualCameraSettings,
        analyzer: FrameAnalyzer,
        onCapabilitiesReady: (CameraHardwareCapabilities) -> Unit,
        onLowLightStateChanged: (Boolean) -> Unit,
        onError: (String) -> Unit,
    ) {
        previewViewRef = previewView
        val displayRotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val isPhotoMode = settings.captureMode == CaptureMode.PHOTO_RAW
        val isWebcamMode = settings.captureMode == CaptureMode.WEBCAM
        val previewIdentity = System.identityHashCode(previewView)
        val lifecycleIdentity = System.identityHashCode(lifecycleOwner)

        // NOTE: displayRotation is intentionally excluded from lastBoundSignature!
        // Rotation updates targetRotation in-place so rotating the phone never tears down recording/preview.
        // previewIdentity + lifecycleIdentity ARE included so navigating back from WebcamStudio or Vault
        // always binds the newly created PreviewView surface!
        val targetSignature = buildString {
            append(previewIdentity)
            append("|").append(lifecycleIdentity)
            append("|").append(settings.lensFacingBack)
            append("|").append(settings.selectedCameraId ?: "auto")
            append("|").append(settings.dualCameraEnabled)
            append("|").append(settings.secondaryCameraId ?: "auto2")
            append("|").append(settings.dualLayout)
            append("|").append(isPhotoMode)
            append("|").append(isWebcamMode)
            append("|").append(settings.resolution)
            append("|").append(settings.bitrateTier)
            append("|").append(settings.cinemaFps)
            append("|").append(settings.hdr10BitEnabled)
            append("|").append(settings.stabilizationEnabled)
        }

        val currentCamState = boundCamera?.cameraInfo?.cameraState?.value?.type
        val cameraStillOpen = boundCamera != null && currentCamState != androidx.camera.core.CameraState.Type.CLOSED
        if ((targetSignature == lastBoundSignature && cameraStillOpen) || targetSignature == inFlightBindSignature) {
            previewUseCase?.surfaceProvider = previewView.surfaceProvider
            updateTargetRotation(displayRotation)
            applyLiveManualControls(settings)
            return
        }

        // Prevent tearing down an active recording mid-clip; still reattach Preview surface if recreated
        if (activeRecording != null) {
            previewUseCase?.surfaceProvider = previewView.surfaceProvider
            updateTargetRotation(displayRotation)
            applyLiveManualControls(settings)
            return
        }

        inFlightBindSignature = targetSignature
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val lenses = discoverCameraLenses(provider)
                val supportsConcurrent = provider.availableConcurrentCameraInfos.isNotEmpty()

                // Dual-Camera Concurrent Recording Mode (Samsung Dual-Rec style)
                if (settings.dualCameraEnabled && !isPhotoMode && supportsConcurrent) {
                    val dualBound = tryBindConcurrentCameras(
                        provider = provider,
                        lifecycleOwner = lifecycleOwner,
                        previewView = previewView,
                        settings = settings,
                        displayRotation = displayRotation,
                        lenses = lenses,
                        onCapabilitiesReady = onCapabilitiesReady,
                        onError = onError,
                    )
                    if (dualBound) {
                        lastBoundSignature = targetSignature
                        return@addListener
                    }
                }

                // Single-Camera Mode (supports selecting ANY physical/logical lens by ID)
                val selector = buildSelectorForCamera(
                    cameraId = settings.selectedCameraId,
                    lensFacingBack = settings.lensFacingBack,
                    provider = provider,
                )

                provider.unbindAll()

                val previewBuilder = Preview.Builder()
                    .setTargetRotation(displayRotation)
                applySessionFpsAndStabilization(previewBuilder, settings)
                val preview = previewBuilder.build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                previewUseCase = preview

                val analysisTargetSize = Size(640, 480)
                val analysisResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            analysisTargetSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setTargetRotation(displayRotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(analysisResolution)
                    .build()
                    .apply {
                        setAnalyzer(analysisExecutor, analyzer)
                    }
                imageAnalysis = analysis

                val viewPortRational = when (displayRotation) {
                    Surface.ROTATION_90, Surface.ROTATION_270 -> Rational(16, 9)
                    else -> Rational(9, 16)
                }

                val useCaseGroupBuilder = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(analysis)
                    .setViewPort(
                        ViewPort.Builder(viewPortRational, displayRotation)
                            .setScaleType(ViewPort.FILL_CENTER)
                            .build()
                    )

                val targetCameraInfo = runCatching {
                    selector.filter(provider.availableCameraInfos).firstOrNull()
                }.getOrNull()

                if (isPhotoMode) {
                    val imgCapture = ImageCapture.Builder()
                        .setTargetRotation(displayRotation)
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCapture = imgCapture
                    videoCapture = null
                    useCaseGroupBuilder.addUseCase(imgCapture)
                } else {
                    val vidCapture = buildVideoCapture(settings, displayRotation, targetCameraInfo)
                    videoCapture = vidCapture
                    imageCapture = null
                    useCaseGroupBuilder.addUseCase(vidCapture)
                }

                val camera = try {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        useCaseGroupBuilder.build(),
                    )
                } catch (e: Exception) {
                    Log.w("ShooterCamera", "Primary bind failed, retrying standard fallback", e)
                    provider.unbindAll()
                    val fallbackGroup = UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis)
                    if (isPhotoMode) {
                        val img = ImageCapture.Builder()
                            .setTargetRotation(displayRotation)
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        imageCapture = img
                        videoCapture = null
                        fallbackGroup.addUseCase(img)
                    } else {
                        val (capsSource, supportedQualities) = resolveVideoCapabilitiesSource(targetCameraInfo, DynamicRange.SDR)
                        val fallbackQualityList = supportedQualities
                            .filter { it == Quality.FHD || it == Quality.HD || it == Quality.SD }
                            .ifEmpty { listOf(Quality.FHD, Quality.HD, Quality.SD) }
                        val rec = Recorder.Builder()
                            .setExecutor(cameraExecutor)
                            .setVideoCapabilitiesSource(capsSource)
                            .setQualitySelector(
                                QualitySelector.fromOrderedList(
                                    fallbackQualityList,
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
                                )
                            )
                            .setAudioSource(AudioSpec.SOURCE_CAMCORDER)
                            .setTargetVideoEncodingBitRate(settings.bitrateTier.bps.coerceAtMost(28_000_000))
                            .build()
                        val vid = VideoCapture.withOutput(rec).apply {
                            targetRotation = displayRotation
                        }
                        videoCapture = vid
                        imageCapture = null
                        fallbackGroup.addUseCase(vid)
                    }
                    provider.bindToLifecycle(lifecycleOwner, selector, fallbackGroup.build())
                }

                boundCamera = camera
                lastBoundSignature = targetSignature
                lastAppliedZoom = -1f
                lastAppliedEv = Int.MIN_VALUE

                val caps = extractCapabilities(camera, lenses, supportsConcurrent)
                onCapabilitiesReady(caps)

                camera.cameraInfo.lowLightBoostState.removeObservers(lifecycleOwner)
                camera.cameraInfo.lowLightBoostState.observe(lifecycleOwner) { state ->
                    onLowLightStateChanged(state == LowLightBoostState.ACTIVE)
                }

                applyLiveManualControls(settings)
            } catch (e: Exception) {
                Log.e("ShooterCamera", "Failed to bind camera", e)
                onError(e.localizedMessage ?: "Unable to initialize camera hardware.")
            } finally {
                if (inFlightBindSignature == targetSignature) {
                    inFlightBindSignature = ""
                }
            }
        }, mainExecutor)
    }

    fun updateTargetRotation(rotation: Int) {
        runCatching {
            previewUseCase?.targetRotation = rotation
            videoCapture?.targetRotation = rotation
            imageCapture?.targetRotation = rotation
            imageAnalysis?.targetRotation = rotation
        }
    }

    @Suppress("DEPRECATION")
    private fun hasCamcorderEncoderProfiles(cameraId: String?): Boolean {
        val intId = cameraId?.toIntOrNull() ?: return false
        val qualities = intArrayOf(
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P,
        )
        // hasProfile() checks presence silently without MediaProfiles E/ log spam from getAll()
        return qualities.any { q ->
            runCatching { CamcorderProfile.hasProfile(intId, q) }.getOrDefault(false)
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun discoverSupportedQualitiesFromCamera2(cameraInfo: CameraInfo): List<Quality> {
        val sizes = runCatching {
            val map = Camera2CameraInfo.from(cameraInfo)
                .getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            map?.getOutputSizes(MediaRecorder::class.java)
        }.getOrNull() ?: return listOf(Quality.FHD, Quality.HD, Quality.SD)

        val result = mutableListOf<Quality>()
        if (sizes.any { maxOf(it.width, it.height) >= 3840 && minOf(it.width, it.height) >= 2160 }) {
            result.add(Quality.UHD)
        }
        if (sizes.any { maxOf(it.width, it.height) >= 1920 && minOf(it.width, it.height) >= 1080 }) {
            result.add(Quality.FHD)
        }
        if (sizes.any { maxOf(it.width, it.height) >= 1280 && minOf(it.width, it.height) >= 720 }) {
            result.add(Quality.HD)
        }
        if (sizes.any { maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480 }) {
            result.add(Quality.SD)
        }
        return result.ifEmpty { listOf(Quality.HD, Quality.SD) }
    }

    private fun resolveVideoCapabilitiesSource(
        cameraInfo: CameraInfo?,
        dynamicRange: DynamicRange,
    ): Pair<Int, List<Quality>> {
        if (cameraInfo == null) {
            return Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES to listOf(Quality.FHD, Quality.HD, Quality.SD)
        }
        val camId = safeCameraId(cameraInfo) ?: "default"
        val cacheKey = "$camId|${dynamicRange.encoding}|${dynamicRange.bitDepth}"
        videoCapsCache[cacheKey]?.let { return it }

        // Avoid calling Recorder.getVideoCapabilities() up front so CameraX does not spin up
        // duplicate CapabilitiesByQuality instances before bindToLifecycle.
        val qualities = discoverSupportedQualitiesFromCamera2(cameraInfo)
        val source = if (hasCamcorderEncoderProfiles(camId)) {
            Recorder.VIDEO_CAPABILITIES_SOURCE_CAMCORDER_PROFILE
        } else {
            Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES
        }
        val resolved = source to qualities
        videoCapsCache[cacheKey] = resolved
        return resolved
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun resolveSupportedFpsRange(
        cameraInfo: CameraInfo?,
        settings: ManualCameraSettings,
    ): Range<Int> {
        val desired = if (settings.lowLightBoostEnabled || settings.captureMode == CaptureMode.NIGHT) {
            Range(15, settings.cinemaFps.fps.coerceAtLeast(30))
        } else {
            Range(settings.cinemaFps.fps, settings.cinemaFps.fps)
        }
        val available = runCatching {
            cameraInfo?.let {
                Camera2CameraInfo.from(it).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            }
        }.getOrNull()
        if (available.isNullOrEmpty()) return desired
        if (available.any { it.lower == desired.lower && it.upper == desired.upper }) return desired
        // Closest supported range capped around desired FPS
        return available
            .filter { it.upper <= settings.cinemaFps.fps.coerceAtLeast(30) }
            .maxByOrNull { it.upper * 100 + it.lower }
            ?: available.first()
    }

    private fun buildVideoCapture(
        settings: ManualCameraSettings,
        displayRotation: Int,
        cameraInfo: CameraInfo?,
    ): VideoCapture<Recorder> {
        // In Webcam streaming mode, keep VideoCapture <= 1080p so Camera2 hardware never starves
        // the phone Preview surface while ImageAnalysis simultaneously encodes MJPEG frames.
        val effectiveResolution = if (settings.captureMode == CaptureMode.WEBCAM && settings.resolution == VideoResolution.UHD_4K) {
            VideoResolution.FHD_1080
        } else {
            settings.resolution
        }
        val wantsHdr = settings.hdr10BitEnabled && runCatching {
            cameraInfo?.querySupportedDynamicRanges(setOf(DynamicRange.HLG_10_BIT))
                ?.contains(DynamicRange.HLG_10_BIT) == true
        }.getOrDefault(false)
        val effectiveDynamicRange = if (wantsHdr) DynamicRange.HLG_10_BIT else DynamicRange.SDR

        val (capsSource, supportedQualities) = resolveVideoCapabilitiesSource(cameraInfo, effectiveDynamicRange)

        val targetQuality = when (effectiveResolution) {
            VideoResolution.UHD_4K -> Quality.UHD
            VideoResolution.FHD_1080 -> Quality.FHD
            VideoResolution.HD_720 -> Quality.HD
        }
        val preferredOrder = listOf(targetQuality, Quality.FHD, Quality.HD, Quality.SD).distinct()
        val orderedQualities = if (supportedQualities.isNotEmpty()) {
            val matching = preferredOrder.filter { it in supportedQualities }
            if (matching.isNotEmpty()) matching else supportedQualities
        } else {
            preferredOrder
        }
        val qualitySelector = QualitySelector.fromOrderedList(
            orderedQualities,
            FallbackStrategy.higherQualityOrLowerThan(orderedQualities.first()),
        )
        // Adaptive encoder bitrate keeps recordings crisp, fast-starting, and free of dropped frames
        val smartBitrate = when (effectiveResolution) {
            VideoResolution.HD_720 -> settings.bitrateTier.bps.coerceAtMost(20_000_000)
            VideoResolution.FHD_1080 -> when (settings.bitrateTier) {
                VideoBitrateTier.CINEMA_MAX -> 50_000_000
                VideoBitrateTier.PRO -> 36_000_000
                VideoBitrateTier.HIGH -> 28_000_000
                VideoBitrateTier.STANDARD -> 18_000_000
            }
            VideoResolution.UHD_4K -> settings.bitrateTier.bps.coerceAtMost(85_000_000)
        }
        val recorder = Recorder.Builder()
            .setExecutor(cameraExecutor)
            .setVideoCapabilitiesSource(capsSource)
            .setQualitySelector(qualitySelector)
            .setAspectRatio(
                if (settings.aspectFrame == AspectRatioFrame.RATIO_4_3) {
                    AspectRatio.RATIO_4_3
                } else {
                    AspectRatio.RATIO_16_9
                }
            )
            .setAudioSource(AudioSpec.SOURCE_CAMCORDER)
            .setTargetVideoEncodingBitRate(smartBitrate)
            .build()

        val targetFpsRange = resolveSupportedFpsRange(cameraInfo, settings)

        val vidBuilder = VideoCapture.Builder<Recorder>(recorder)
            .setTargetRotation(displayRotation)
            .setTargetFrameRate(targetFpsRange)
            .setVideoStabilizationEnabled(settings.stabilizationEnabled)
        if (wantsHdr) {
            vidBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
        }
        return vidBuilder.build()
    }

    private fun tryBindConcurrentCameras(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        settings: ManualCameraSettings,
        displayRotation: Int,
        lenses: List<CameraLensOption>,
        onCapabilitiesReady: (CameraHardwareCapabilities) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        return try {
            val concurrentSets = provider.availableConcurrentCameraInfos
            if (concurrentSets.isEmpty()) return false

            var primaryInfo: CameraInfo? = null
            var secondaryInfo: CameraInfo? = null

            for (set in concurrentSets) {
                val desiredPrimary = if (settings.selectedCameraId != null) {
                    set.firstOrNull { safeCameraId(it) == settings.selectedCameraId }
                } else {
                    set.firstOrNull {
                        it.lensFacing == if (settings.lensFacingBack) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT
                    }
                }
                val desiredSecondary = if (settings.secondaryCameraId != null) {
                    set.firstOrNull { safeCameraId(it) == settings.secondaryCameraId && it != desiredPrimary }
                } else {
                    set.firstOrNull { it != desiredPrimary }
                }
                if (desiredPrimary != null && desiredSecondary != null) {
                    primaryInfo = desiredPrimary
                    secondaryInfo = desiredSecondary
                    break
                }
            }

            if (primaryInfo == null || secondaryInfo == null) {
                val firstSet = concurrentSets.first()
                if (firstSet.size < 2) return false
                primaryInfo = firstSet[0]
                secondaryInfo = firstSet[1]
            }

            val primarySelector = selectorForCameraInfo(primaryInfo)
            val secondarySelector = selectorForCameraInfo(secondaryInfo)

            val preview = Preview.Builder()
                .setTargetRotation(displayRotation)
                .build()
                .apply {
                    surfaceProvider = previewView.surfaceProvider
                }
            previewUseCase = preview

            val (dualCapsSource, dualSupported) = resolveVideoCapabilitiesSource(primaryInfo, DynamicRange.SDR)
            val dualOrder = listOf(Quality.FHD, Quality.HD).filter { dualSupported.isEmpty() || it in dualSupported }
                .ifEmpty { dualSupported.ifEmpty { listOf(Quality.HD) } }
            val recorder = Recorder.Builder()
                .setExecutor(cameraExecutor)
                .setVideoCapabilitiesSource(dualCapsSource)
                .setQualitySelector(
                    QualitySelector.fromOrderedList(
                        dualOrder,
                        FallbackStrategy.higherQualityOrLowerThan(dualOrder.first()),
                    )
                )
                .setAudioSource(AudioSpec.SOURCE_CAMCORDER)
                .setTargetVideoEncodingBitRate(settings.bitrateTier.bps.coerceAtMost(50_000_000))
                .build()
            val vidCapture = VideoCapture.Builder<Recorder>(recorder)
                .setTargetRotation(displayRotation)
                .build()
            videoCapture = vidCapture
            imageCapture = null
            imageAnalysis = null

            val sharedGroup = UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(vidCapture)
                .build()

            val (comp1, comp2) = buildDualCompositionSettings(settings.dualLayout)

            val config1 = ConcurrentCamera.SingleCameraConfig(
                primarySelector,
                sharedGroup,
                comp1,
                lifecycleOwner,
            )
            val config2 = ConcurrentCamera.SingleCameraConfig(
                secondarySelector,
                sharedGroup,
                comp2,
                lifecycleOwner,
            )

            provider.unbindAll()
            val concurrent = provider.bindToLifecycle(listOf(config1, config2))
            val mainCam = concurrent.cameras.firstOrNull()
            boundCamera = mainCam
            if (mainCam != null) {
                onCapabilitiesReady(extractCapabilities(mainCam, lenses, supportsConcurrent = true))
            }
            true
        } catch (e: Exception) {
            Log.w("ShooterCamera", "Concurrent dual camera bind failed, falling back to single lens", e)
            onError("Dual camera mode unavailable for this lens pair; switched to single lens.")
            false
        }
    }

    private fun buildDualCompositionSettings(layout: DualCameraLayout): Pair<CompositionSettings, CompositionSettings> {
        return when (layout) {
            DualCameraLayout.PIP -> {
                val main = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0f, 0f)
                    .setScale(1f, 1f)
                    .build()
                val pip = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0.55f, -0.52f)
                    .setScale(0.32f, 0.32f)
                    .build()
                main to pip
            }
            DualCameraLayout.PODCAST -> {
                val top = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0f, -0.5f)
                    .setScale(1f, 0.5f)
                    .build()
                val bottom = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0f, 0.5f)
                    .setScale(1f, 0.5f)
                    .build()
                top to bottom
            }
            DualCameraLayout.GRID -> {
                val left = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(-0.5f, 0f)
                    .setScale(0.5f, 0.72f)
                    .build()
                val right = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0.5f, 0f)
                    .setScale(0.5f, 0.72f)
                    .build()
                left to right
            }
            DualCameraLayout.DIRECTORS -> {
                val hero = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(-0.3f, 0f)
                    .setScale(0.7f, 1f)
                    .build()
                val side = CompositionSettings.Builder()
                    .setAlpha(1f)
                    .setOffset(0.7f, 0f)
                    .setScale(0.3f, 1f)
                    .build()
                hero to side
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun discoverCameraLenses(provider: ProcessCameraProvider): List<CameraLensOption> {
        val list = mutableListOf<CameraLensOption>()
        var backIdx = 1
        var frontIdx = 1
        provider.availableCameraInfos.forEach { info ->
            val id = safeCameraId(info) ?: return@forEach
            val isBack = info.lensFacing == CameraSelector.LENS_FACING_BACK
            val focalMm = runCatching {
                val cam2 = Camera2CameraInfo.from(info)
                val fls = cam2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ((fls?.firstOrNull() ?: 4.5f) * 5.6f).roundToInt().coerceIn(12, 200)
            }.getOrDefault(if (isBack) 26 else 24)

            val badge = if (isBack) {
                when {
                    focalMm <= 18 -> "0.5x UW"
                    focalMm >= 50 -> "TELE"
                    backIdx == 1 -> "1x WIDE"
                    else -> "BACK $backIdx"
                }.also { backIdx++ }
            } else {
                if (frontIdx == 1) "FRONT" else "FRONT $frontIdx".also { frontIdx++ }
            }
            val label = if (isBack) "$badge · ${focalMm}mm" else "$badge · ${focalMm}mm"
            list.add(
                CameraLensOption(
                    id = id,
                    label = label,
                    badge = badge,
                    isBack = isBack,
                    focalMm = focalMm,
                )
            )
        }
        return list.distinctBy { it.id }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun safeCameraId(info: CameraInfo): String? {
        return runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun selectorForCameraInfo(info: CameraInfo): CameraSelector {
        val targetId = safeCameraId(info)
        return CameraSelector.Builder()
            .requireLensFacing(info.lensFacing)
            .addCameraFilter { infos ->
                val match = infos.filter { safeCameraId(it) == targetId }
                match.ifEmpty { infos.take(1) }
            }
            .build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildSelectorForCamera(
        cameraId: String?,
        lensFacingBack: Boolean,
        provider: ProcessCameraProvider,
    ): CameraSelector {
        if (!cameraId.isNullOrBlank()) {
            val matchingInfo = provider.availableCameraInfos.firstOrNull { safeCameraId(it) == cameraId }
            if (matchingInfo != null) {
                return selectorForCameraInfo(matchingInfo)
            }
        }
        val desiredFacing = if (lensFacingBack) {
            CameraSelector.LENS_FACING_BACK
        } else {
            CameraSelector.LENS_FACING_FRONT
        }
        val defaultSelector = CameraSelector.Builder().requireLensFacing(desiredFacing).build()
        return if (runCatching { provider.hasCamera(defaultSelector) }.getOrDefault(false)) {
            defaultSelector
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applySessionFpsAndStabilization(
        builder: Preview.Builder,
        settings: ManualCameraSettings,
    ) {
        val extender = Camera2Interop.Extender(builder)
        val maxFps = settings.cinemaFps.fps.coerceAtLeast(30)
        // Use a flexible min FPS on Preview so autofocus/exposure respond instantaneously;
        // VideoCapture carries the locked recording frame rate & stabilization flag.
        val previewFps = if (settings.lowLightBoostEnabled || settings.captureMode == CaptureMode.NIGHT) {
            Range(15, maxFps)
        } else {
            Range(minOf(24, settings.cinemaFps.fps), maxFps)
        }
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, previewFps)
    }

    fun applyLiveManualControls(settings: ManualCameraSettings) {
        val camera = boundCamera ?: return
        val control = camera.cameraControl
        val info = camera.cameraInfo

        val zoomState = info.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1.0f
        val maxZ = zoomState?.maxZoomRatio ?: 8.0f
        val targetZoom = settings.zoomRatio.coerceIn(minZ, maxZ)
        if (kotlin.math.abs(targetZoom - lastAppliedZoom) > 0.01f) {
            lastAppliedZoom = targetZoom
            runCatching { control.setZoomRatio(targetZoom) }
        }

        if (info.hasFlashUnit() && settings.torchEnabled != lastAppliedTorch) {
            lastAppliedTorch = settings.torchEnabled
            runCatching { control.enableTorch(settings.torchEnabled) }
        }

        val wantLlb = (settings.lowLightBoostEnabled || settings.captureMode == CaptureMode.NIGHT) &&
            settings.exposureMode != ExposureMode.MANUAL
        if (info.isLowLightBoostSupported && wantLlb != lastAppliedLlb) {
            lastAppliedLlb = wantLlb
            runCatching { control.enableLowLightBoostAsync(wantLlb) }
        }

        if (settings.exposureMode != ExposureMode.MANUAL) {
            val evRange = info.exposureState.exposureCompensationRange
            val clampedEv = settings.evIndex.coerceIn(evRange.lower, evRange.upper)
            if (clampedEv != lastAppliedEv) {
                lastAppliedEv = clampedEv
                runCatching { control.setExposureCompensationIndex(clampedEv) }
            }
        }

        pendingCamera2Settings.set(settings)
        drainCamera2Options(camera)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun drainCamera2Options(camera: Camera) {
        if (camera !== boundCamera) {
            isCamera2Busy.set(false)
            return
        }
        if (!isCamera2Busy.compareAndSet(false, true)) return
        val settings = pendingCamera2Settings.getAndSet(null)
        if (settings == null) {
            isCamera2Busy.set(false)
            return
        }

        runCatching {
            val info = camera.cameraInfo
            val cam2Info = Camera2CameraInfo.from(info)
            val isoRange = cam2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val expRange = cam2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val minFocusDist = cam2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f

            val optionsBuilder = CaptureRequestOptions.Builder()

            when (settings.exposureMode) {
                ExposureMode.MANUAL -> {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CameraMetadata.CONTROL_AE_MODE_OFF,
                    )
                    val targetIso = settings.iso.coerceIn(
                        isoRange?.lower ?: 50,
                        isoRange?.upper ?: 6400,
                    )
                    val targetExp = settings.shutterSpeedNs.coerceIn(
                        expRange?.lower ?: 100_000L,
                        expRange?.upper ?: 250_000_000L,
                    )
                    optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
                    optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, targetExp)
                }
                ExposureMode.SHUTTER_PRIORITY, ExposureMode.INTELLIGENT_AUTO -> {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CameraMetadata.CONTROL_AE_MODE_ON,
                    )
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_LOCK,
                        settings.aeLocked,
                    )
                }
            }

            when (settings.focusMode) {
                FocusMode.MF -> {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AF_MODE,
                        CameraMetadata.CONTROL_AF_MODE_OFF,
                    )
                    val targetDiopters = (settings.manualFocusNormalized.coerceIn(0f, 1f)) * minFocusDist
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.LENS_FOCUS_DISTANCE,
                        targetDiopters,
                    )
                }
                FocusMode.AF_S -> {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AF_MODE,
                        CameraMetadata.CONTROL_AF_MODE_AUTO,
                    )
                }
                FocusMode.AF_C -> {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AF_MODE,
                        CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                    )
                }
            }

            if (settings.awbAuto) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_AUTO,
                )
            } else {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CameraMetadata.CONTROL_AWB_MODE_OFF,
                )
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_MODE,
                    CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX,
                )
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_GAINS,
                    ColorGradingEngine.kelvinToRggbGains(settings.kelvin, settings.tint),
                )
            }

            val future = Camera2CameraControl.from(camera.cameraControl)
                .setCaptureRequestOptions(optionsBuilder.build())
            future.addListener({
                isCamera2Busy.set(false)
                if (pendingCamera2Settings.get() != null && boundCamera === camera) {
                    drainCamera2Options(camera)
                }
            }, cameraExecutor)
        }.onFailure {
            isCamera2Busy.set(false)
            Log.w("ShooterCamera", "Camera2 manual control option unsupported", it)
        }
    }

    fun tapToFocus(x: Float, y: Float) {
        mainExecutor.execute {
            runCatching {
                val previewView = previewViewRef ?: return@execute
                val camera = boundCamera ?: return@execute
                val point = previewView.meteringPointFactory.createPoint(x, y)
                val action = FocusMeteringAction.Builder(
                    point,
                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                )
                    .setAutoCancelDuration(4, TimeUnit.SECONDS)
                    .build()
                camera.cameraControl.startFocusAndMetering(action)
            }
        }
    }

    fun focusOnNormalizedPoint(normX: Float, normY: Float) {
        mainExecutor.execute {
            val previewView = previewViewRef ?: return@execute
            if (previewView.width <= 0 || previewView.height <= 0) return@execute
            val x = normX.coerceIn(0.05f, 0.95f) * previewView.width.toFloat()
            val y = normY.coerceIn(0.05f, 0.95f) * previewView.height.toFloat()
            tapToFocus(x, y)
        }
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        settings: ManualCameraSettings,
        enableAudio: Boolean,
        onEvent: (VideoRecordEvent, Uri?) -> Unit,
    ): String? {
        val vidCapture = videoCapture ?: return null
        if (activeRecording != null) return null

        val clipName = mediaRepository.createVideoClipName()
        val target = mediaRepository.createVideoOutputTarget(clipName, settings.customStorageTreeUri)
        activeSafPfd = target.parcelFileDescriptor

        var pending = when (val opts = target.outputOptions) {
            is MediaStoreOutputOptions -> vidCapture.output.prepareRecording(context, opts)
            is FileOutputOptions -> vidCapture.output.prepareRecording(context, opts)
            is FileDescriptorOutputOptions -> vidCapture.output.prepareRecording(context, opts)
            else -> return null
        }

        if (enableAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(mainExecutor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                activeRecording = null
                runCatching { activeSafPfd?.close() }
                activeSafPfd = null
            }
            onEvent(event, target.outputUriHint)
        }
        return clipName
    }

    fun pauseOrResumeRecording(pause: Boolean) {
        runCatching {
            if (pause) {
                activeRecording?.pause()
            } else {
                activeRecording?.resume()
            }
        }
    }

    fun stopVideoRecording() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun capturePhoto(
        settings: ManualCameraSettings,
        onSaved: (Uri?) -> Unit,
        onError: (String) -> Unit,
    ) {
        val imgCapture = imageCapture ?: run {
            onError("Switch to RAW+J mode to capture high-res stills.")
            return
        }
        val fileName = mediaRepository.createVideoClipName().replace("SHOOTER_", "IMG_")

        imgCapture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    runCatching {
                        image.use { proxy ->
                            val buffer = proxy.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (decoded == null) {
                                mainExecutor.execute { onError("Failed to decode captured photo.") }
                                return
                            }
                            val matrix = Matrix().apply {
                                postRotate(proxy.imageInfo.rotationDegrees.toFloat())
                                if (!settings.lensFacingBack) {
                                    postScale(-1f, 1f)
                                }
                            }
                            var current = Bitmap.createBitmap(
                                decoded,
                                0,
                                0,
                                decoded.width,
                                decoded.height,
                                matrix,
                                true,
                            )
                            decoded.recycle()

                            if (settings.aiBlurEnabled) {
                                val blurred = aiProcessor.applyAiBackgroundBlur(current, settings.aiBlurStrength)
                                if (blurred !== current) {
                                    current.recycle()
                                    current = blurred
                                }
                            }

                            val graded = ColorGradingEngine.applyToBitmap(current, settings.grading)
                            val outStream = ByteArrayOutputStream()
                            graded.compress(Bitmap.CompressFormat.JPEG, 96, outStream)
                            val savedUri = mediaRepository.saveJpegBytesToGallery(
                                bytes = outStream.toByteArray(),
                                fileName = fileName,
                                customStorageTreeUri = settings.customStorageTreeUri,
                            )

                            if (graded !== current) graded.recycle()
                            current.recycle()

                            mainExecutor.execute {
                                onSaved(savedUri)
                            }
                        }
                    }.onFailure { err ->
                        mainExecutor.execute { onError(err.localizedMessage ?: "Photo processing error.") }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    mainExecutor.execute {
                        onError(exception.localizedMessage ?: "Photo capture failed.")
                    }
                }
            },
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun extractCapabilities(
        camera: Camera,
        lenses: List<CameraLensOption>,
        supportsConcurrent: Boolean,
    ): CameraHardwareCapabilities {
        val info = camera.cameraInfo
        val zoom = info.zoomState.value
        val evState = info.exposureState

        return runCatching {
            val cam2 = Camera2CameraInfo.from(info)
            val isoRange = cam2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                ?: Range(50, 6400)
            val expRange = cam2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                ?: Range(100_000L, 250_000_000L)
            val minFocus = cam2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
                ?: 10f
            val apertures = cam2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            val focalLengths = cam2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val capabilities = cam2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                ?: IntArray(0)
            val supportsRaw = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
            val (_, supportedQualities) = resolveVideoCapabilitiesSource(info, DynamicRange.SDR)
            val eqFocalMm = ((focalLengths?.firstOrNull() ?: 4.5f) * 5.6f).roundToInt().coerceIn(14, 120)

            CameraHardwareCapabilities(
                isoRange = isoRange,
                exposureTimeRangeNs = expRange,
                evRange = evState.exposureCompensationRange,
                evStep = evState.exposureCompensationStep.toFloat(),
                minFocusDistanceDiopters = minFocus,
                apertureFNumber = apertures?.firstOrNull() ?: 1.8f,
                minZoom = zoom?.minZoomRatio ?: 1.0f,
                maxZoom = zoom?.maxZoomRatio ?: 8.0f,
                supportsRaw = supportsRaw,
                supportsLowLightBoost = info.isLowLightBoostSupported,
                supports4K = supportedQualities.contains(Quality.UHD),
                supports60Fps = true,
                focalLengthMm = eqFocalMm,
                availableLenses = lenses,
                supportsDualConcurrent = supportsConcurrent,
            )
        }.getOrDefault(
            CameraHardwareCapabilities(
                evRange = evState.exposureCompensationRange,
                evStep = evState.exposureCompensationStep.toFloat(),
                minZoom = zoom?.minZoomRatio ?: 1.0f,
                maxZoom = zoom?.maxZoomRatio ?: 8.0f,
                supportsLowLightBoost = info.isLowLightBoostSupported,
                availableLenses = lenses,
                supportsDualConcurrent = supportsConcurrent,
            )
        )
    }

    fun release() {
        stopVideoRecording()
        runCatching { activeSafPfd?.close() }
        activeSafPfd = null
        runCatching { cameraProvider?.unbindAll() }
        analysisExecutor.shutdown()
        cameraExecutor.shutdown()
    }
}
