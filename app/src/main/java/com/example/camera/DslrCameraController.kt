package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.net.Uri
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
import androidx.camera.core.CameraSelector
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
import androidx.camera.video.FallbackStrategy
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

    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var previewViewRef: PreviewView? = null

    private var lastBoundSignature: String = ""

    // Coalesces high-frequency dial drags so Camera2 binder calls never queue up
    private val isCamera2Busy = AtomicBoolean(false)
    private val pendingCamera2Settings = AtomicReference<ManualCameraSettings?>(null)
    private var lastAppliedZoom = -1f
    private var lastAppliedTorch = false
    private var lastAppliedLlb = false
    private var lastAppliedEv = Int.MIN_VALUE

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

        // Only rebind hardware session when structural pipeline parameters change
        val targetSignature = buildString {
            append(settings.lensFacingBack)
            append("|").append(isPhotoMode)
            append("|").append(settings.resolution)
            append("|").append(settings.bitrateTier)
            append("|").append(settings.cinemaFps)
            append("|").append(settings.hdr10BitEnabled)
            append("|").append(settings.stabilizationEnabled)
            append("|").append(displayRotation)
        }

        if (targetSignature == lastBoundSignature && boundCamera != null) {
            applyLiveManualControls(settings)
            return
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val lensFacing = if (settings.lensFacingBack) {
                    CameraSelector.LENS_FACING_BACK
                } else {
                    CameraSelector.LENS_FACING_FRONT
                }
                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                if (!provider.hasCamera(selector)) {
                    onError("Requested camera lens is unavailable on this device.")
                    return@addListener
                }

                provider.unbindAll()

                val previewBuilder = Preview.Builder()
                applySessionFpsAndStabilization(previewBuilder, settings)
                val preview = previewBuilder.build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }

                val analysisResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(960, 540),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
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

                if (isPhotoMode) {
                    val imgCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCapture = imgCapture
                    videoCapture = null
                    useCaseGroupBuilder.addUseCase(imgCapture)
                } else {
                    val targetQuality = when (settings.resolution) {
                        VideoResolution.UHD_4K -> Quality.UHD
                        VideoResolution.FHD_1080 -> Quality.FHD
                        VideoResolution.HD_720 -> Quality.HD
                    }
                    val qualitySelector = QualitySelector.fromOrderedList(
                        listOf(targetQuality, Quality.FHD, Quality.HD, Quality.SD),
                        FallbackStrategy.higherQualityOrLowerThan(Quality.HD),
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .setAspectRatio(
                            if (settings.aspectFrame == AspectRatioFrame.RATIO_4_3) {
                                AspectRatio.RATIO_4_3
                            } else {
                                AspectRatio.RATIO_16_9
                            }
                        )
                        .setTargetVideoEncodingBitRate(settings.bitrateTier.bps)
                        .build()
                    val vidBuilder = VideoCapture.Builder(recorder)
                    if (settings.hdr10BitEnabled) {
                        vidBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
                    }
                    val vidCapture = vidBuilder.build()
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
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        imageCapture = img
                        videoCapture = null
                        fallbackGroup.addUseCase(img)
                    } else {
                        val rec = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.fromOrderedList(
                                    listOf(Quality.FHD, Quality.HD, Quality.SD),
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
                                )
                            )
                            .setTargetVideoEncodingBitRate(settings.bitrateTier.bps)
                            .build()
                        val vid = VideoCapture.withOutput(rec)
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

                val caps = extractCapabilities(camera)
                onCapabilitiesReady(caps)

                camera.cameraInfo.lowLightBoostState.observe(lifecycleOwner) { state ->
                    onLowLightStateChanged(state == LowLightBoostState.ACTIVE)
                }

                applyLiveManualControls(settings)
            } catch (e: Exception) {
                Log.e("ShooterCamera", "Failed to bind camera", e)
                onError(e.localizedMessage ?: "Unable to initialize camera hardware.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applySessionFpsAndStabilization(
        builder: Preview.Builder,
        settings: ManualCameraSettings,
    ) {
        val extender = Camera2Interop.Extender(builder)
        val targetFps = if (settings.lowLightBoostEnabled || settings.captureMode == CaptureMode.NIGHT) {
            Range(15, settings.cinemaFps.fps.coerceAtLeast(24))
        } else {
            Range(settings.cinemaFps.fps, settings.cinemaFps.fps)
        }
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, targetFps)
        if (settings.stabilizationEnabled) {
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON,
            )
        }
    }

    fun applyLiveManualControls(settings: ManualCameraSettings) {
        val camera = boundCamera ?: return
        val control = camera.cameraControl
        val info = camera.cameraInfo

        // Fast CameraX direct controls (only dispatch when changed)
        val zoomState = info.zoomState.value
        val minZ = zoomState?.minZoomRatio ?: 1.0f
        val maxZ = zoomState?.maxZoomRatio ?: 8.0f
        val targetZoom = settings.zoomRatio.coerceIn(minZ, maxZ)
        if (kotlin.math.abs(targetZoom - lastAppliedZoom) > 0.01f) {
            lastAppliedZoom = targetZoom
            control.setZoomRatio(targetZoom)
        }

        if (info.hasFlashUnit() && settings.torchEnabled != lastAppliedTorch) {
            lastAppliedTorch = settings.torchEnabled
            control.enableTorch(settings.torchEnabled)
        }

        val wantLlb = (settings.lowLightBoostEnabled || settings.captureMode == CaptureMode.NIGHT) &&
            settings.exposureMode != ExposureMode.MANUAL
        if (info.isLowLightBoostSupported && wantLlb != lastAppliedLlb) {
            lastAppliedLlb = wantLlb
            control.enableLowLightBoostAsync(wantLlb)
        }

        if (settings.exposureMode != ExposureMode.MANUAL) {
            val evRange = info.exposureState.exposureCompensationRange
            val clampedEv = settings.evIndex.coerceIn(evRange.lower, evRange.upper)
            if (clampedEv != lastAppliedEv) {
                lastAppliedEv = clampedEv
                control.setExposureCompensationIndex(clampedEv)
            }
        }

        // Coalesced Camera2Interop update so sliders respond instantly without queuing
        pendingCamera2Settings.set(settings)
        drainCamera2Options(camera)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun drainCamera2Options(camera: Camera) {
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
                if (pendingCamera2Settings.get() != null) {
                    drainCamera2Options(camera)
                }
            }, cameraExecutor)
        }.onFailure {
            isCamera2Busy.set(false)
            Log.w("ShooterCamera", "Camera2 manual control option unsupported", it)
        }
    }

    fun tapToFocus(x: Float, y: Float) {
        val previewView = previewViewRef ?: return
        val camera = boundCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
        )
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        camera.cameraControl.startFocusAndMetering(action)
    }

    fun focusOnNormalizedPoint(normX: Float, normY: Float) {
        val previewView = previewViewRef ?: return
        if (previewView.width <= 0 || previewView.height <= 0) return
        val x = normX.coerceIn(0.05f, 0.95f) * previewView.width.toFloat()
        val y = normY.coerceIn(0.05f, 0.95f) * previewView.height.toFloat()
        tapToFocus(x, y)
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        enableAudio: Boolean,
        onEvent: (VideoRecordEvent) -> Unit,
    ): String? {
        val vidCapture = videoCapture ?: return null
        if (activeRecording != null) return null

        val clipName = mediaRepository.createVideoClipName()
        val outputOptions = mediaRepository.createVideoOutputOptions(clipName)

        var pending = when (outputOptions) {
            is androidx.camera.video.MediaStoreOutputOptions ->
                vidCapture.output.prepareRecording(context, outputOptions)
            is androidx.camera.video.FileOutputOptions ->
                vidCapture.output.prepareRecording(context, outputOptions)
            else -> return null
        }

        if (enableAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                activeRecording = null
            }
            onEvent(event)
        }
        return clipName
    }

    fun pauseOrResumeRecording(pause: Boolean) {
        if (pause) {
            activeRecording?.pause()
        } else {
            activeRecording?.resume()
        }
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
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
                    image.use { proxy ->
                        val buffer = proxy.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (decoded == null) {
                            ContextCompat.getMainExecutor(context).execute {
                                onError("Failed to decode captured photo.")
                            }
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
                        val savedUri = mediaRepository.saveJpegBytesToGallery(outStream.toByteArray(), fileName)

                        if (graded !== current) graded.recycle()
                        current.recycle()

                        ContextCompat.getMainExecutor(context).execute {
                            onSaved(savedUri)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    ContextCompat.getMainExecutor(context).execute {
                        onError(exception.localizedMessage ?: "Photo capture failed.")
                    }
                }
            },
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun extractCapabilities(camera: Camera): CameraHardwareCapabilities {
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
            val videoCaps = Recorder.getVideoCapabilities(info)
            val supportedQualities = videoCaps.getSupportedQualities(DynamicRange.SDR)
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
            )
        }.getOrDefault(
            CameraHardwareCapabilities(
                evRange = evState.exposureCompensationRange,
                evStep = evState.exposureCompensationStep.toFloat(),
                minZoom = zoom?.minZoomRatio ?: 1.0f,
                maxZoom = zoom?.maxZoomRatio ?: 8.0f,
                supportsLowLightBoost = info.isLowLightBoostSupported,
            )
        )
    }

    fun release() {
        stopVideoRecording()
        cameraProvider?.unbindAll()
        analysisExecutor.shutdown()
        cameraExecutor.shutdown()
    }
}
