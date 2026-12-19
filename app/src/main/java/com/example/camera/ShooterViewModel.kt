package com.example.camera

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.data.MediaLibraryRepository
import com.example.data.ShooterPreferencesRepository
import com.example.network.WebcamStreamServer
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

enum class ActiveDialTray {
    NONE,
    SHUTTER_EV,
    ISO_KELVIN,
    FOCUS_ZOOM,
    COLOR_GRADE,
    CINEMA_MENU,
}

data class ShooterUiState(
    val settings: ManualCameraSettings = ManualCameraSettings(),
    val capabilities: CameraHardwareCapabilities = CameraHardwareCapabilities(),
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val recording: RecordingState = RecordingState(),
    val activeTray: ActiveDialTray = ActiveDialTray.NONE,
    val mediaItems: List<CapturedMediaItem> = emptyList(),
    val lastCapturedUri: Uri? = null,
    val statusBanner: String? = null,
    val focusReticleNormalized: Pair<Float, Float>? = null,
    val hasCameraPermission: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val postProcessing: PostProcessingState = PostProcessingState(),
)

@OptIn(FlowPreview::class)
class ShooterViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = ShooterPreferencesRepository(application)
    private val mediaRepo = MediaLibraryRepository(application)
    private val sensorManager = SensorTelemetryManager(application)
    private val aiProcessor = AiVisionProcessor()
    private val audioInputManager = AudioInputManager(application)
    private val cameraController = DslrCameraController(application, mediaRepo, aiProcessor)

    private val _uiState = MutableStateFlow(ShooterUiState())
    val uiState: StateFlow<ShooterUiState> = _uiState.asStateFlow()

    val audioInputDevices: StateFlow<List<AudioInputDeviceOption>> = audioInputManager.inputDevices

    private val _aiBlurBitmap = MutableStateFlow<Bitmap?>(null)
    val aiBlurBitmap: StateFlow<Bitmap?> = _aiBlurBitmap.asStateFlow()

    private val pendingPrefsSave = MutableStateFlow<ManualCameraSettings?>(null)
    private var lastAutoFaceFocusMs = 0L
    private var lastFaceCenter = 0.5f to 0.5f
    private var portraitJob: Job? = null
    private val cancelPortraitFlag = AtomicBoolean(false)

    val webcamServer = WebcamStreamServer(
        mediaRepository = mediaRepo,
        stateSnapshotProvider = {
            val s = _uiState.value
            Triple(s.settings, s.telemetry, s.recording)
        },
        onRemoteCommand = { action -> handleRemoteWebcamCommand(action) },
    )

    val webcamStatus: StateFlow<WebcamServerStatus> = webcamServer.status

    val frameAnalyzer = FrameAnalyzer(
        settingsProvider = { _uiState.value.settings },
        focusCenterProvider = { _uiState.value.focusReticleNormalized ?: (0.5f to 0.45f) },
        isRecordingProvider = { _uiState.value.recording.isRecording },
        shouldEmitJpeg = { webcamServer.hasActiveSubscribers() },
        aiProcessor = aiProcessor,
        onTelemetry = { result ->
            val isBokehOnlyUpdate = result.histogramBins.isEmpty() && result.averageLuma < 0f
            _uiState.update { state ->
                if (isBokehOnlyUpdate) {
                    state.copy(
                        telemetry = state.telemetry.copy(
                            bokehMode = if (state.settings.aiBlurEnabled) result.bokehMode else BokehActiveMode.OFF,
                        )
                    )
                } else {
                    state.copy(
                        telemetry = state.telemetry.copy(
                            histogramBins = result.histogramBins,
                            clippedHighlightPercent = result.clippedHighlightPercent,
                            averageLuma = result.averageLuma,
                            sharpnessScore = result.sharpnessScore,
                            detectedFaces = result.detectedFaces,
                            bokehMode = when {
                                !state.settings.aiBlurEnabled -> BokehActiveMode.OFF
                                result.bokehMode != BokehActiveMode.OFF -> result.bokehMode
                                else -> state.telemetry.bokehMode
                            },
                        )
                    )
                }
            }
            if (!isBokehOnlyUpdate) {
                maybeAutoFocusPrimaryFace(result.detectedFaces)
            }
        },
        onAiBlurPreviewFrame = { bmp ->
            _aiBlurBitmap.value = bmp
        },
        onJpegFrame = { bytes, w, h ->
            webcamServer.pushFrame(bytes, w, h)
        },
    )

    init {
        viewModelScope.launch {
            val loaded = runCatching { prefsRepo.savedDefaults.first() }.getOrDefault(ManualCameraSettings())
            _uiState.update { it.copy(settings = loaded) }
            if (loaded.aiBlurEnabled) {
                aiProcessor.warmUp()
            }
            refreshMediaLibrary()
        }
        viewModelScope.launch {
            pendingPrefsSave
                .debounce(450L)
                .distinctUntilChanged()
                .collect { settings ->
                    if (settings != null) {
                        prefsRepo.saveSettings(settings)
                    }
                }
        }
        viewModelScope.launch {
            sensorManager.observeTelemetry().collect { hw ->
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(
                            rollDegrees = hw.rollDegrees,
                            pitchDegrees = hw.pitchDegrees,
                            batteryPercent = hw.batteryPercent,
                            freeStorageGb = hw.freeStorageGb,
                        )
                    )
                }
            }
        }
    }

    private fun restartPreRecordVuMonitor() {
        val state = _uiState.value
        if (state.recording.isRecording) return
        audioInputManager.startLiveVuMonitor(
            hasAudioPermission = state.hasAudioPermission,
            audioCaptureEnabled = state.settings.audioCaptureEnabled,
            selectedDeviceId = state.settings.selectedAudioDeviceId,
        ) { ch1, ch2 ->
            _uiState.update { cur ->
                if (cur.recording.isRecording) cur
                else cur.copy(telemetry = cur.telemetry.copy(audioLevelCh1 = ch1, audioLevelCh2 = ch2))
            }
        }
    }

    private fun maybeAutoFocusPrimaryFace(faces: List<DetectedFaceBox>) {
        val s = _uiState.value.settings
        if (!s.faceDetectionEnabled || s.focusMode == FocusMode.MF || faces.isEmpty()) return
        val face = faces.first()
        val cx = (face.left + face.right) * 0.5f
        val cy = (face.top + face.bottom) * 0.5f
        val now = System.currentTimeMillis()
        val moved = abs(cx - lastFaceCenter.first) > 0.10f || abs(cy - lastFaceCenter.second) > 0.10f
        if (now - lastAutoFaceFocusMs >= 1800L && moved) {
            lastAutoFaceFocusMs = now
            lastFaceCenter = cx to cy
            cameraController.focusOnNormalizedPoint(cx, cy)
        }
    }

    fun updatePermissions(cameraGranted: Boolean, audioGranted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = cameraGranted,
                hasAudioPermission = audioGranted,
            )
        }
        audioInputManager.refreshDevices()
        restartPreRecordVuMonitor()
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val state = _uiState.value
        if (!state.hasCameraPermission) return
        cameraController.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            settings = state.settings,
            analyzer = frameAnalyzer,
            onCapabilitiesReady = { caps ->
                _uiState.update { it.copy(capabilities = caps) }
            },
            onLowLightStateChanged = { active ->
                _uiState.update {
                    it.copy(telemetry = it.telemetry.copy(lowLightBoostActive = active))
                }
            },
            onError = { msg -> postBanner(msg) },
        )
    }

    fun updateDisplayRotation(rotation: Int) {
        cameraController.updateTargetRotation(rotation)
    }

    fun tapToFocus(x: Float, y: Float, normX: Float, normY: Float) {
        _uiState.update {
            it.copy(
                focusReticleNormalized = normX to normY,
                settings = if (it.settings.focusMode == FocusMode.MF) {
                    it.settings.copy(focusMode = FocusMode.AF_S)
                } else {
                    it.settings
                },
            )
        }
        cameraController.applyLiveManualControls(_uiState.value.settings)
        cameraController.tapToFocus(x, y)
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (mode == CaptureMode.WEBCAM && !webcamServer.status.value.isRunning) {
            webcamServer.start(8080)
        }
        updateSettings { s ->
            when (mode) {
                CaptureMode.YT_PORTRAIT -> s.copy(
                    captureMode = mode,
                    aspectFrame = AspectRatioFrame.RATIO_16_9,
                )
                CaptureMode.NIGHT -> s.copy(
                    captureMode = mode,
                    lowLightBoostEnabled = true,
                    shutterAngle = ShutterAngle.ANGLE_360,
                    shutterSpeedNs = ColorGradingEngine.computeShutterFromAngle(s.cinemaFps.fps, ShutterAngle.ANGLE_360),
                    grading = if (s.grading.profile == ColorProfile.REC_709) {
                        s.grading.copy(profile = ColorProfile.NIGHT_BOOST)
                    } else {
                        s.grading
                    },
                )
                CaptureMode.WEBCAM -> s.copy(
                    captureMode = mode,
                    dualCameraEnabled = false,
                    aspectFrame = AspectRatioFrame.RATIO_16_9,
                )
                else -> s.copy(
                    captureMode = mode,
                    aspectFrame = if (s.aspectFrame == AspectRatioFrame.RATIO_16_9 && mode == CaptureMode.CINE) {
                        AspectRatioFrame.RATIO_FULL
                    } else {
                        s.aspectFrame
                    },
                )
            }
        }
    }

    fun selectSingleCameraLens(lens: CameraLensOption) {
        updateSettings {
            it.copy(
                dualCameraEnabled = false,
                lensFacingBack = lens.isBack,
                selectedCameraId = lens.id,
                zoomRatio = 1.0f,
            )
        }
        postBanner("Camera: ${lens.label}")
    }

    fun setDualCameraEnabled(enabled: Boolean) {
        val caps = _uiState.value.capabilities
        if (enabled && !caps.supportsDualConcurrent) {
            postBanner("Device hardware does not support concurrent dual sensors.")
            return
        }
        updateSettings { s ->
            if (enabled && s.captureMode == CaptureMode.PHOTO_RAW) {
                s.copy(
                    captureMode = CaptureMode.CINE,
                    dualCameraEnabled = true,
                    aiBlurEnabled = false,
                )
            } else {
                s.copy(
                    dualCameraEnabled = enabled,
                    aiBlurEnabled = if (enabled) false else s.aiBlurEnabled,
                )
            }
        }
        if (enabled) {
            postBanner("Dual Camera (${_uiState.value.settings.dualLayout.label}) active")
        }
    }

    fun setDualLayout(layout: DualCameraLayout) {
        updateSettings {
            it.copy(
                dualCameraEnabled = true,
                dualLayout = layout,
                aiBlurEnabled = false,
                captureMode = if (it.captureMode == CaptureMode.PHOTO_RAW) CaptureMode.CINE else it.captureMode,
            )
        }
        postBanner("Dual Layout: ${layout.label}")
    }

    fun setCustomAspectRatio(width: Int, height: Int) {
        val w = width.coerceIn(1, 99)
        val h = height.coerceIn(1, 99)
        updateSettings {
            it.copy(
                aspectFrame = AspectRatioFrame.RATIO_CUSTOM,
                customAspectWidth = w,
                customAspectHeight = h,
            )
        }
        postBanner("Custom Aspect Frame $w:$h")
    }

    fun selectAudioDevice(device: AudioInputDeviceOption) {
        audioInputManager.applyPreferredRouting(device.id)
        updateSettings {
            it.copy(
                audioCaptureEnabled = true,
                selectedAudioDeviceId = device.id,
            )
        }
        restartPreRecordVuMonitor()
        postBanner("Mic: ${device.name}")
    }

    fun toggleAudioCapture() {
        updateSettings { it.copy(audioCaptureEnabled = !it.audioCaptureEnabled) }
        restartPreRecordVuMonitor()
        val on = _uiState.value.settings.audioCaptureEnabled
        postBanner(if (on) "Video Audio Capture ON" else "Video Audio Muted")
    }

    fun refreshAudioDevices() {
        audioInputManager.refreshDevices()
    }

    fun setCustomStorageFolder(treeUri: Uri?, label: String) {
        updateSettings {
            it.copy(
                customStorageTreeUri = treeUri?.toString(),
                customStorageLabel = label,
            )
        }
        refreshMediaLibrary()
        postBanner("Save Location: $label")
    }

    fun setQuickSlot(slot: QuickControlSlot) {
        updateSettings { it.copy(activeQuickSlot = slot) }
    }

    fun triggerQuickSlotAction(slot: QuickControlSlot = _uiState.value.settings.activeQuickSlot) {
        when (slot) {
            QuickControlSlot.LLB -> toggleLowLightBoost()
            QuickControlSlot.LUT -> selectTray(ActiveDialTray.COLOR_GRADE)
            QuickControlSlot.SHUTTER -> selectTray(ActiveDialTray.SHUTTER_EV)
            QuickControlSlot.AI_BLUR -> toggleAiBlur()
            QuickControlSlot.FACE_AF -> toggleFaceDetection()
        }
    }

    fun setExposureMode(mode: ExposureMode) = updateSettings { it.copy(exposureMode = mode) }

    fun setFocusMode(mode: FocusMode) = updateSettings { it.copy(focusMode = mode) }

    fun setIso(iso: Int) = updateSettings { s ->
        val clamped = iso.coerceIn(_uiState.value.capabilities.isoRange.lower, _uiState.value.capabilities.isoRange.upper)
        s.copy(iso = clamped, exposureMode = ExposureMode.MANUAL)
    }

    fun setShutterSpeedNs(ns: Long) = updateSettings { s ->
        val range = _uiState.value.capabilities.exposureTimeRangeNs
        s.copy(
            shutterSpeedNs = ns.coerceIn(range.lower, range.upper),
            useShutterAngle = false,
            exposureMode = ExposureMode.MANUAL,
        )
    }

    fun setShutterAngle(angle: ShutterAngle) = updateSettings { s ->
        val ns = ColorGradingEngine.computeShutterFromAngle(s.cinemaFps.fps, angle)
        s.copy(
            shutterAngle = angle,
            shutterSpeedNs = ns,
            useShutterAngle = true,
            exposureMode = ExposureMode.MANUAL,
        )
    }

    fun setEvIndex(index: Int) = updateSettings { s ->
        val range = _uiState.value.capabilities.evRange
        s.copy(
            evIndex = index.coerceIn(range.lower, range.upper),
            exposureMode = if (s.exposureMode == ExposureMode.MANUAL) ExposureMode.SHUTTER_PRIORITY else s.exposureMode,
        )
    }

    fun setManualFocus(normalized: Float) = updateSettings { s ->
        s.copy(manualFocusNormalized = normalized.coerceIn(0f, 1f), focusMode = FocusMode.MF)
    }

    fun setKelvin(kelvin: Int) = updateSettings { s ->
        s.copy(awbAuto = false, kelvin = kelvin.coerceIn(2500, 8000))
    }

    fun setTint(tint: Float) = updateSettings { s ->
        s.copy(awbAuto = false, tint = tint.coerceIn(-50f, 50f))
    }

    fun toggleAwb() = updateSettings { it.copy(awbAuto = !it.awbAuto) }

    fun toggleAeLock() = updateSettings { it.copy(aeLocked = !it.aeLocked) }

    fun setZoomRatio(zoom: Float) = updateSettings { s ->
        val caps = _uiState.value.capabilities
        s.copy(zoomRatio = zoom.coerceIn(caps.minZoom, caps.maxZoom))
    }

    fun switchLens() {
        updateSettings {
            it.copy(
                dualCameraEnabled = false,
                lensFacingBack = !it.lensFacingBack,
                selectedCameraId = null,
                zoomRatio = 1.0f,
            )
        }
    }

    fun setAspectFrame(frame: AspectRatioFrame) = updateSettings { it.copy(aspectFrame = frame) }

    fun setResolution(res: VideoResolution) = updateSettings { it.copy(resolution = res) }

    fun setBitrateTier(tier: VideoBitrateTier) = updateSettings { it.copy(bitrateTier = tier) }

    fun setCinemaFps(fps: CinemaFps) = updateSettings { s ->
        val ns = if (s.useShutterAngle) {
            ColorGradingEngine.computeShutterFromAngle(fps.fps, s.shutterAngle)
        } else {
            s.shutterSpeedNs
        }
        s.copy(cinemaFps = fps, shutterSpeedNs = ns)
    }

    fun toggleStabilization() = updateSettings { it.copy(stabilizationEnabled = !it.stabilizationEnabled) }

    fun toggleLowLightBoost() = updateSettings {
        val next = !it.lowLightBoostEnabled
        postBanner(if (next) "Low-Light Boost ON" else "Low-Light Boost OFF")
        it.copy(lowLightBoostEnabled = next)
    }

    fun toggleAiBlur() {
        var turnedOn = false
        updateSettings {
            val next = !it.aiBlurEnabled
            turnedOn = next
            if (!next) _aiBlurBitmap.value = null
            postBanner(if (next) "Portrait Bokeh Blur ON (People + Objects)" else "Background Blur OFF")
            it.copy(aiBlurEnabled = next)
        }
        if (turnedOn) {
            aiProcessor.warmUp()
            _uiState.update {
                it.copy(telemetry = it.telemetry.copy(bokehMode = BokehActiveMode.WARMING))
            }
        } else {
            _uiState.update {
                it.copy(telemetry = it.telemetry.copy(bokehMode = BokehActiveMode.OFF))
            }
        }
    }

    fun setAiBlurStrength(strength: Float) = updateSettings {
        it.copy(aiBlurStrength = strength.coerceIn(0.2f, 1.0f))
    }

    fun toggleAutoProcessPortraitVideo() = updateSettings {
        val next = !it.autoProcessPortraitVideo
        postBanner(if (next) "Auto Post-Record Portrait Video ON" else "Auto Post-Record Portrait Video OFF")
        it.copy(autoProcessPortraitVideo = next)
    }

    fun startPortraitVideoProcessing(
        sourceUri: Uri,
        sourceClipName: String,
        blurStrength: Float = _uiState.value.settings.aiBlurStrength.coerceAtLeast(0.55f),
    ) {
        if (_uiState.value.postProcessing.isProcessing) {
            postBanner("Portrait render already in progress.")
            return
        }
        val snapshot = _uiState.value
        val focusPt = snapshot.focusReticleNormalized ?: (0.5f to 0.45f)
        val grading = snapshot.settings.grading
        val customTreeUri = snapshot.settings.customStorageTreeUri

        cancelPortraitFlag.set(false)
        _uiState.update {
            it.copy(
                postProcessing = PostProcessingState(
                    isProcessing = true,
                    progress = 0f,
                    currentFrame = 0,
                    totalFrames = 0,
                    statusText = "Preparing portrait bokeh...",
                    sourceClipName = sourceClipName,
                )
            )
        }

        portraitJob = viewModelScope.launch {
            val savedUri = PortraitVideoProcessor.processVideoClip(
                context = getApplication(),
                sourceUri = sourceUri,
                sourceClipName = sourceClipName,
                blurStrength = blurStrength,
                grading = grading,
                focusCenterNorm = focusPt,
                customStorageTreeUri = customTreeUri,
                mediaRepository = mediaRepo,
                aiProcessor = aiProcessor,
                onProgress = { progress, frame, total, statusText ->
                    _uiState.update {
                        it.copy(
                            postProcessing = it.postProcessing.copy(
                                isProcessing = true,
                                progress = progress,
                                currentFrame = frame,
                                totalFrames = total,
                                statusText = statusText,
                            )
                        )
                    }
                },
                onCancelCheck = { cancelPortraitFlag.get() },
            )
            val wasCancelled = cancelPortraitFlag.get()
            _uiState.update {
                it.copy(
                    postProcessing = PostProcessingState(outputUri = savedUri),
                    lastCapturedUri = savedUri ?: it.lastCapturedUri,
                )
            }
            when {
                wasCancelled -> postBanner("Portrait video processing cancelled.")
                savedUri != null -> {
                    refreshMediaLibrary()
                    postBanner("Portrait bokeh video saved!")
                }
                else -> postBanner("Could not process portrait video for this clip.")
            }
        }
    }

    fun cancelPortraitVideoProcessing() {
        cancelPortraitFlag.set(true)
        _uiState.update {
            it.copy(
                postProcessing = it.postProcessing.copy(statusText = "Cancelling...")
            )
        }
    }

    fun toggleFaceDetection() = updateSettings {
        val next = !it.faceDetectionEnabled
        postBanner(if (next) "AI Face Detection AF ON" else "Face Detection OFF")
        it.copy(faceDetectionEnabled = next)
    }

    fun toggleTorch() = updateSettings { it.copy(torchEnabled = !it.torchEnabled) }

    fun toggleHdr10Bit() = updateSettings { it.copy(hdr10BitEnabled = !it.hdr10BitEnabled) }

    fun toggleFocusPeaking() = updateSettings { it.copy(focusPeakingEnabled = !it.focusPeakingEnabled) }

    fun toggleZebra() = updateSettings { it.copy(zebraEnabled = !it.zebraEnabled) }

    fun toggleGrid() = updateSettings { it.copy(gridOverlayEnabled = !it.gridOverlayEnabled) }

    fun toggleHistogram() = updateSettings { it.copy(histogramEnabled = !it.histogramEnabled) }

    fun toggleCleanHud() = updateSettings { it.copy(cleanHudMode = !it.cleanHudMode) }

    fun updateColorGrading(grading: ColorGradingSettings) = updateSettings { it.copy(grading = grading) }

    fun selectTray(tray: ActiveDialTray) {
        _uiState.update { state ->
            state.copy(activeTray = if (state.activeTray == tray) ActiveDialTray.NONE else tray)
        }
    }

    fun closeTray() {
        _uiState.update { it.copy(activeTray = ActiveDialTray.NONE) }
    }

    fun toggleWebcamServer() {
        if (webcamServer.status.value.isRunning) {
            webcamServer.stop()
            postBanner("PC Webcam link stopped.")
        } else {
            webcamServer.start(8080)
            postBanner("PC Webcam server live on port 8080.")
        }
    }

    fun triggerCaptureOrRecord() {
        val state = _uiState.value
        if (state.settings.captureMode == CaptureMode.PHOTO_RAW) {
            capturePhoto()
        } else {
            toggleRecording()
        }
    }

    fun toggleRecording() {
        val state = _uiState.value
        if (state.recording.isRecording) {
            cameraController.stopVideoRecording()
            return
        }

        // Release live VU AudioRecord right before CameraX Recorder opens the mic!
        audioInputManager.stopLiveVuMonitor()
        val enableAudio = state.hasAudioPermission && state.settings.audioCaptureEnabled
        if (enableAudio) {
            audioInputManager.applyPreferredRouting(state.settings.selectedAudioDeviceId)
        } else if (state.settings.audioCaptureEnabled && !state.hasAudioPermission) {
            postBanner("Recording without audio (Mic permission missing).")
        }

        val clipName = cameraController.startVideoRecording(
            settings = state.settings,
            enableAudio = enableAudio,
        ) { event, safOutputUri ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    _uiState.update {
                        it.copy(
                            recording = it.recording.copy(
                                isRecording = true,
                                isPaused = false,
                                elapsedMs = 0L,
                                recordedBytes = 0L,
                                flaggedMarkersMs = emptyList(),
                            )
                        )
                    }
                }
                is VideoRecordEvent.Status -> {
                    val stats = event.recordingStats
                    val amp = stats.audioStats.audioAmplitude.toFloat().coerceIn(0f, 1f)
                    _uiState.update {
                        it.copy(
                            recording = it.recording.copy(
                                elapsedMs = stats.recordedDurationNanos / 1_000_000L,
                                recordedBytes = stats.numBytesRecorded,
                            ),
                            telemetry = it.telemetry.copy(
                                audioLevelCh1 = if (enableAudio) (amp * 1.25f).coerceIn(0.05f, 1f) else 0.02f,
                                audioLevelCh2 = if (enableAudio) (amp * 1.05f).coerceIn(0.05f, 1f) else 0.02f,
                            ),
                        )
                    }
                }
                is VideoRecordEvent.Pause -> {
                    _uiState.update { it.copy(recording = it.recording.copy(isPaused = true)) }
                }
                is VideoRecordEvent.Resume -> {
                    _uiState.update { it.copy(recording = it.recording.copy(isPaused = false)) }
                }
                is VideoRecordEvent.Finalize -> {
                    val resultUri = if (!event.hasError()) {
                        val u = event.outputResults.outputUri
                        if (u == Uri.EMPTY) safOutputUri else u
                    } else {
                        null
                    }
                    _uiState.update {
                        it.copy(
                            recording = RecordingState(),
                            lastCapturedUri = resultUri ?: it.lastCapturedUri,
                            telemetry = it.telemetry.copy(audioLevelCh1 = 0.04f, audioLevelCh2 = 0.04f),
                        )
                    }
                    restartPreRecordVuMonitor()
                    if (event.hasError()) {
                        Log.e("ShooterRec", "Recording finalize error=${event.error}", event.cause)
                        postBanner("Recording stopped (error code ${event.error}).")
                    } else {
                        val savedClipName = _uiState.value.recording.currentClipName.ifBlank { "SHOOTER_CLIP" }
                        val currentSettings = _uiState.value.settings
                        postBanner("Saved clip to ${currentSettings.customStorageLabel}.")
                        refreshMediaLibrary()
                        // Automatic post-recording portrait bokeh & LUT pass (Cinematic Mode style)
                        val shouldPostProcess = resultUri != null &&
                            currentSettings.autoProcessPortraitVideo &&
                            (currentSettings.aiBlurEnabled || currentSettings.grading.profile != ColorProfile.REC_709)
                        if (shouldPostProcess && resultUri != null) {
                            startPortraitVideoProcessing(
                                sourceUri = resultUri,
                                sourceClipName = savedClipName,
                                blurStrength = if (currentSettings.aiBlurEnabled) {
                                    currentSettings.aiBlurStrength
                                } else {
                                    0f
                                },
                            )
                        }
                    }
                }
            }
        }
        if (clipName != null) {
            _uiState.update { it.copy(recording = it.recording.copy(currentClipName = clipName)) }
        } else {
            restartPreRecordVuMonitor()
        }
    }

    fun togglePauseRecording() {
        val rec = _uiState.value.recording
        if (!rec.isRecording) return
        cameraController.pauseOrResumeRecording(!rec.isPaused)
    }

    fun flagCurrentMoment() {
        val rec = _uiState.value.recording
        if (!rec.isRecording) {
            postBanner("Start recording to drop a timeline flag.")
            return
        }
        _uiState.update {
            it.copy(recording = it.recording.copy(flaggedMarkersMs = it.recording.flaggedMarkersMs + rec.elapsedMs))
        }
        postBanner("Flagged marker at ${formatTimecode(rec.elapsedMs)}")
    }

    fun capturePhoto() {
        cameraController.capturePhoto(
            settings = _uiState.value.settings,
            onSaved = { uri ->
                _uiState.update { it.copy(lastCapturedUri = uri ?: it.lastCapturedUri) }
                postBanner("Saved photo to ${_uiState.value.settings.customStorageLabel}.")
                refreshMediaLibrary()
            },
            onError = { msg -> postBanner(msg) },
        )
    }

    fun refreshMediaLibrary() {
        val treeUri = _uiState.value.settings.customStorageTreeUri
        viewModelScope.launch {
            val items = mediaRepo.loadCapturedMedia(treeUri)
            _uiState.update { state ->
                state.copy(
                    mediaItems = items,
                    lastCapturedUri = state.lastCapturedUri ?: items.firstOrNull()?.uri,
                )
            }
        }
    }

    fun deleteMediaItem(item: CapturedMediaItem) {
        viewModelScope.launch {
            if (mediaRepo.deleteItem(item)) {
                refreshMediaLibrary()
                postBanner("Deleted ${item.displayName}")
            }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun postBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    private fun updateSettings(transform: (ManualCameraSettings) -> ManualCameraSettings) {
        var latestSettings: ManualCameraSettings? = null
        _uiState.update { state ->
            val updated = transform(state.settings)
            latestSettings = updated
            state.copy(settings = updated)
        }
        latestSettings?.let { updated ->
            cameraController.applyLiveManualControls(updated)
            pendingPrefsSave.value = updated
        }
    }

    private fun handleRemoteWebcamCommand(action: String) {
        viewModelScope.launch {
            when (action) {
                "toggle_record" -> {
                    if (_uiState.value.settings.captureMode == CaptureMode.PHOTO_RAW) {
                        setCaptureMode(CaptureMode.CINE)
                    }
                    toggleRecording()
                }
                "snap_photo" -> {
                    if (_uiState.value.settings.captureMode != CaptureMode.PHOTO_RAW) {
                        setCaptureMode(CaptureMode.PHOTO_RAW)
                    } else {
                        capturePhoto()
                    }
                }
                "toggle_torch" -> toggleTorch()
                "toggle_ai_blur" -> toggleAiBlur()
                "next_lut" -> {
                    val profiles = ColorProfile.entries
                    val currentIdx = profiles.indexOf(_uiState.value.settings.grading.profile)
                    val next = profiles[(currentIdx + 1) % profiles.size]
                    updateColorGrading(_uiState.value.settings.grading.copy(profile = next))
                }
            }
        }
    }

    override fun onCleared() {
        cancelPortraitFlag.set(true)
        portraitJob?.cancel()
        audioInputManager.release()
        webcamServer.stop()
        cameraController.release()
        aiProcessor.close()
        super.onCleared()
    }
}

fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val frames = ((ms % 1000L) / 41L).coerceIn(0L, 23L)
    return String.format("%02d:%02d:%02d:%02d", hours, mins, secs, frames)
}
