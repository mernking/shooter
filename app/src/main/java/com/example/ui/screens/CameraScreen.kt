package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.camera.ActiveDialTray
import com.example.camera.CaptureMode
import com.example.camera.ColorGradingEngine
import com.example.camera.ColorProfile
import com.example.camera.FocusMode
import com.example.camera.ShooterUiState
import com.example.camera.ShooterViewModel
import com.example.camera.WebcamServerStatus
import com.example.camera.formatTimecode
import com.example.ui.components.AspectRatioDropdownSheet
import com.example.ui.components.AudioDeviceQuickSheet
import com.example.ui.components.BlackmagicDPadRecordCluster
import com.example.ui.components.CameraAndDualLayoutSheet
import com.example.ui.components.CinemaFullMenuPanel
import com.example.ui.components.CinemaShutterButton
import com.example.ui.components.CircularAfMfButton
import com.example.ui.components.ColorGradingPanel
import com.example.ui.components.DualAudioVuMeters
import com.example.ui.components.ExposureModeSegmentedPill
import com.example.ui.components.FocusRulerBar
import com.example.ui.components.HoldControlSwitcherBar
import com.example.ui.components.IsoAndKelvinPanel
import com.example.ui.components.LiveHistogramWidget
import com.example.ui.components.ProViewfinderOverlays
import com.example.ui.components.ShooterLogoMark
import com.example.ui.components.ShutterAndEvPanel
import com.example.ui.components.UnifiedHoldControlHub
import com.example.ui.theme.AmberRing
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassHudBorder
import com.example.ui.theme.GlassHudFill
import com.example.ui.theme.GlassHudSoft
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class ActiveSheetOverlay {
    NONE,
    ASPECT_DROPDOWN,
    CAMERA_DUAL_PICKER,
    AUDIO_DEVICES,
}

@Composable
fun CameraScreen(
    viewModel: ShooterViewModel,
    onOpenLibrary: () -> Unit,
    onOpenWebcamStudio: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val audioDevices by viewModel.audioInputDevices.collectAsStateWithLifecycle()
    val webcamStatus by viewModel.webcamStatus.collectAsStateWithLifecycle()
    val aiBlurBitmap by viewModel.aiBlurBitmap.collectAsStateWithLifecycle()

    var isHoldSwitcherExpanded by remember { mutableStateOf(false) }
    var activeOverlay by remember { mutableStateOf(ActiveSheetOverlay.NONE) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val cam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val aud = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissions(cam, aud)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val aud = granted ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissions(cam, aud)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val folderName = runCatching {
                DocumentFile.fromTreeUri(context, treeUri)?.name
            }.getOrNull() ?: "Custom Folder"
            viewModel.setCustomStorageFolder(treeUri, folderName)
        }
    }

    LaunchedEffect(Unit) {
        val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val audGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissions(camGranted, audGranted)
    }

    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            delay(2400L)
            viewModel.clearBanner()
        }
    }

    BackHandler(
        enabled = uiState.activeTray != ActiveDialTray.NONE ||
            isHoldSwitcherExpanded ||
            activeOverlay != ActiveSheetOverlay.NONE,
    ) {
        when {
            isHoldSwitcherExpanded -> isHoldSwitcherExpanded = false
            activeOverlay != ActiveSheetOverlay.NONE -> activeOverlay = ActiveSheetOverlay.NONE
            else -> viewModel.closeTray()
        }
    }

    if (!uiState.hasCameraPermission) {
        PermissionOnboardingView(
            onRequestPermissions = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
        )
        return
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val s = uiState.settings
    val isPhotoMode = s.captureMode == CaptureMode.PHOTO_RAW
    val isWebcamMode = s.captureMode == CaptureMode.WEBCAM

    // Notice configuration.orientation is NOT a bindCamera key — rotating updates targetRotation in-place
    // so the camera stream & active recording never tear down or crash!
    LaunchedEffect(
        previewViewRef,
        uiState.hasCameraPermission,
        s.lensFacingBack,
        s.selectedCameraId,
        s.dualCameraEnabled,
        s.dualLayout,
        isPhotoMode,
        isWebcamMode,
        s.resolution,
        s.bitrateTier,
        s.cinemaFps,
        s.hdr10BitEnabled,
        s.stabilizationEnabled,
    ) {
        previewViewRef?.let { pv ->
            viewModel.bindCamera(lifecycleOwner, pv)
        }
    }

    // Re-attach PreviewView when returning from WebcamStudio or background (skip initial ON_RESUME duplicate)
    DisposableEffect(lifecycleOwner, previewViewRef, uiState.hasCameraPermission) {
        var wasPaused = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> wasPaused = true
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (wasPaused && uiState.hasCameraPermission) {
                        wasPaused = false
                        previewViewRef?.let { pv ->
                            viewModel.bindCamera(lifecycleOwner, pv)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Update CameraX targetRotation smoothly in-place when configuration/display rotates
    LaunchedEffect(configuration.orientation, previewViewRef) {
        val rot = previewViewRef?.display?.rotation ?: if (configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            Surface.ROTATION_90
        } else {
            Surface.ROTATION_0
        }
        viewModel.updateDisplayRotation(rot)
    }

    DisposableEffect(context, previewViewRef) {
        var lastDisplayRot = previewViewRef?.display?.rotation ?: -1
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                val curRot = previewViewRef?.display?.rotation ?: return
                if (curRot != lastDisplayRot) {
                    lastDisplayRot = curRot
                    viewModel.updateDisplayRotation(curRot)
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose {
            listener.disable()
        }
    }

    // Apply live GPU RenderEffect ColorMatrix LUT on Android 12+ PreviewView
    LaunchedEffect(previewViewRef, s.grading) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val isDefault = s.grading.profile == ColorProfile.REC_709 &&
                s.grading.contrast == 1.0f &&
                s.grading.saturation == 1.0f &&
                s.grading.warmth == 0.0f &&
                s.grading.shadowLift == 0.0f
            if (isDefault) {
                pv.setRenderEffect(null)
            } else {
                val cm = ColorGradingEngine.buildColorMatrix(s.grading)
                pv.setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)))
            }
        }
    }

    val openOverlay: (ActiveSheetOverlay) -> Unit = { target ->
        viewModel.closeTray()
        activeOverlay = if (activeOverlay == target) ActiveSheetOverlay.NONE else target
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val isLandscape = maxWidth > maxHeight

        // 1. FULL-SCREEN EDGE-TO-EDGE CAMERA VIEWPORT
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        setOnTouchListener { v, event ->
                            if (event.action == MotionEvent.ACTION_UP && width > 0 && height > 0) {
                                isHoldSwitcherExpanded = false
                                activeOverlay = ActiveSheetOverlay.NONE
                                viewModel.tapToFocus(
                                    x = event.x,
                                    y = event.y,
                                    normX = (event.x / width.toFloat()).coerceIn(0.1f, 0.9f),
                                    normY = (event.y / height.toFloat()).coerceIn(0.1f, 0.9f),
                                )
                                v.performClick()
                            }
                            true
                        }
                    }.also { previewViewRef = it }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Live AI Bokeh Background Blur overlay when AI Blur is active
            val liveBlur = aiBlurBitmap
            if (s.aiBlurEnabled && liveBlur != null && !liveBlur.isRecycled) {
                Image(
                    bitmap = liveBlur.asImageBitmap(),
                    contentDescription = "AI background blur live feed",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Viewfinder guides, horizon level, face detection brackets, focus reticle
            ProViewfinderOverlays(
                settings = s,
                telemetry = uiState.telemetry,
                focusReticleNormalized = uiState.focusReticleNormalized,
                isPortraitHoldYoutube = s.captureMode == CaptureMode.YT_PORTRAIT && !isLandscape,
                displayRotation = previewViewRef?.display?.rotation ?: if (isLandscape) Surface.ROTATION_90 else Surface.ROTATION_0,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 2. TRANSPARENT FLOATING CONTROLS OVERLAY
        if (isLandscape) {
            TransparentLandscapeOverlay(
                uiState = uiState,
                webcamStatus = webcamStatus,
                isHoldSwitcherExpanded = isHoldSwitcherExpanded,
                onExpandSwitcher = { isHoldSwitcherExpanded = it },
                viewModel = viewModel,
                onOpenLibrary = onOpenLibrary,
                onOpenWebcamStudio = onOpenWebcamStudio,
                onOpenAspectDropdown = { openOverlay(ActiveSheetOverlay.ASPECT_DROPDOWN) },
                onOpenCameraPicker = { openOverlay(ActiveSheetOverlay.CAMERA_DUAL_PICKER) },
                onOpenAudioDevices = {
                    if (!uiState.hasAudioPermission) {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    openOverlay(ActiveSheetOverlay.AUDIO_DEVICES)
                },
            )
        } else {
            TransparentPortraitOverlay(
                uiState = uiState,
                webcamStatus = webcamStatus,
                isHoldSwitcherExpanded = isHoldSwitcherExpanded,
                onExpandSwitcher = { isHoldSwitcherExpanded = it },
                viewModel = viewModel,
                onOpenLibrary = onOpenLibrary,
                onOpenWebcamStudio = onOpenWebcamStudio,
                onOpenAspectDropdown = { openOverlay(ActiveSheetOverlay.ASPECT_DROPDOWN) },
                onOpenCameraPicker = { openOverlay(ActiveSheetOverlay.CAMERA_DUAL_PICKER) },
                onOpenAudioDevices = {
                    if (!uiState.hasAudioPermission) {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    openOverlay(ActiveSheetOverlay.AUDIO_DEVICES)
                },
            )
        }

        // 3. TOP-ANCHORED DROPDOWNS (Aspect Ratio Dropdown, Camera/Dual Picker, Audio Input Picker)
        AnimatedVisibility(
            visible = activeOverlay != ActiveSheetOverlay.NONE,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut() + slideOutVertically { -it / 4 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 560.dp)
                .padding(horizontal = 12.dp, vertical = 56.dp),
        ) {
            when (activeOverlay) {
                ActiveSheetOverlay.ASPECT_DROPDOWN -> {
                    AspectRatioDropdownSheet(
                        settings = uiState.settings,
                        onSelectAspect = viewModel::setAspectFrame,
                        onApplyCustomAspect = viewModel::setCustomAspectRatio,
                        onDismiss = { activeOverlay = ActiveSheetOverlay.NONE },
                    )
                }
                ActiveSheetOverlay.CAMERA_DUAL_PICKER -> {
                    CameraAndDualLayoutSheet(
                        settings = uiState.settings,
                        capabilities = uiState.capabilities,
                        onSelectSingleLens = viewModel::selectSingleCameraLens,
                        onQuickFlip = viewModel::switchLens,
                        onToggleDualCamera = viewModel::setDualCameraEnabled,
                        onSelectDualLayout = viewModel::setDualLayout,
                        onDismiss = { activeOverlay = ActiveSheetOverlay.NONE },
                    )
                }
                ActiveSheetOverlay.AUDIO_DEVICES -> {
                    AudioDeviceQuickSheet(
                        settings = uiState.settings,
                        hasAudioPermission = uiState.hasAudioPermission,
                        audioDevices = audioDevices,
                        onRequestAudioPermission = {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onToggleAudioCapture = viewModel::toggleAudioCapture,
                        onSelectAudioDevice = viewModel::selectAudioDevice,
                        onRefreshDevices = viewModel::refreshAudioDevices,
                        onDismiss = { activeOverlay = ActiveSheetOverlay.NONE },
                    )
                }
                ActiveSheetOverlay.NONE -> Unit
            }
        }

        // 4. ACTIVE TRAY MODAL (Shutter/EV, ISO/Kelvin, Color Grading, Full Cinema Menu)
        AnimatedVisibility(
            visible = uiState.activeTray != ActiveDialTray.NONE,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 560.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            when (uiState.activeTray) {
                ActiveDialTray.SHUTTER_EV -> {
                    ShutterAndEvPanel(
                        settings = uiState.settings,
                        capabilities = uiState.capabilities,
                        onSelectShutterAngle = viewModel::setShutterAngle,
                        onShutterNormalized = { norm ->
                            val presets = listOf(
                                125_000_000L, 66_666_666L, 41_666_666L, 20_833_333L,
                                16_666_666L, 8_333_333L, 4_000_000L, 2_000_000L,
                                1_000_000L, 500_000L, 250_000L,
                            )
                            val idx = (norm * (presets.size - 1)).roundToInt().coerceIn(0, presets.lastIndex)
                            viewModel.setShutterSpeedNs(presets[idx])
                        },
                        onEvChange = viewModel::setEvIndex,
                        onClose = viewModel::closeTray,
                    )
                }
                ActiveDialTray.ISO_KELVIN -> {
                    IsoAndKelvinPanel(
                        settings = uiState.settings,
                        capabilities = uiState.capabilities,
                        onIsoChange = viewModel::setIso,
                        onKelvinChange = viewModel::setKelvin,
                        onToggleAwb = viewModel::toggleAwb,
                        onClose = viewModel::closeTray,
                    )
                }
                ActiveDialTray.COLOR_GRADE -> {
                    ColorGradingPanel(
                        grading = uiState.settings.grading,
                        onUpdate = viewModel::updateColorGrading,
                        onClose = viewModel::closeTray,
                    )
                }
                ActiveDialTray.CINEMA_MENU -> {
                    CinemaFullMenuPanel(
                        settings = uiState.settings,
                        capabilities = uiState.capabilities,
                        hasAudioPermission = uiState.hasAudioPermission,
                        audioDevices = audioDevices,
                        onResolution = viewModel::setResolution,
                        onBitrate = viewModel::setBitrateTier,
                        onFps = viewModel::setCinemaFps,
                        onAspect = viewModel::setAspectFrame,
                        onToggleStabilization = viewModel::toggleStabilization,
                        onToggleLowLight = viewModel::toggleLowLightBoost,
                        onToggleAiBlur = viewModel::toggleAiBlur,
                        onAiBlurStrength = viewModel::setAiBlurStrength,
                        onToggleAutoProcessPortrait = viewModel::toggleAutoProcessPortraitVideo,
                        onToggleFaceDetection = viewModel::toggleFaceDetection,
                        onToggleHdr10 = viewModel::toggleHdr10Bit,
                        onToggleFocusPeaking = viewModel::toggleFocusPeaking,
                        onToggleZebra = viewModel::toggleZebra,
                        onToggleGrid = viewModel::toggleGrid,
                        onToggleHistogram = viewModel::toggleHistogram,
                        onRequestAudioPermission = {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onToggleAudioCapture = viewModel::toggleAudioCapture,
                        onSelectAudioDevice = viewModel::selectAudioDevice,
                        onRefreshAudioDevices = viewModel::refreshAudioDevices,
                        onPickStorageFolder = { folderPickerLauncher.launch(null) },
                        onResetDefaultStorage = {
                            viewModel.setCustomStorageFolder(null, "Default (Movies/Shooter)")
                        },
                        onOpenCameraPicker = { openOverlay(ActiveSheetOverlay.CAMERA_DUAL_PICKER) },
                        onClose = viewModel::closeTray,
                    )
                }
                ActiveDialTray.FOCUS_ZOOM, ActiveDialTray.NONE -> Unit
            }
        }

        // 5. POST-RECORDING PORTRAIT PROCESSING HUD
        AnimatedVisibility(
            visible = uiState.postProcessing.isProcessing,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .widthIn(max = 380.dp)
                .padding(top = 60.dp, start = 16.dp, end = 16.dp),
        ) {
            val proc = uiState.postProcessing
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("portrait_processing_card")
                    .clip(RoundedCornerShape(16.dp))
                    .background(ChassisSurface.copy(alpha = 0.94f))
                    .border(1.dp, TallyOrange.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "RENDERING PORTRAIT VIDEO · ${(proc.progress * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = TallyOrange,
                        )
                        Text(
                            text = proc.statusText.ifBlank { "Processing frames..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumWhite,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .testTag("cancel_portrait_processing_button")
                            .clip(RoundedCornerShape(999.dp))
                            .background(CinemaRed.copy(alpha = 0.2f))
                            .border(1.dp, CinemaRed.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
                            .clickable { viewModel.cancelPortraitVideoProcessing() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaRed,
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { proc.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = TallyOrange,
                    trackColor = GlassHudFill,
                )
            }
        }

        // 6. TRANSIENT STATUS PILL
        AnimatedVisibility(
            visible = uiState.statusBanner != null && !uiState.postProcessing.isProcessing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 62.dp),
        ) {
            uiState.statusBanner?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = TitaniumWhite,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(GlassHudFill)
                        .border(1.dp, TallyOrange.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun VideoAwareGalleryThumbnail(
    uri: Uri?,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (uri != null) {
        val request = remember(uri) {
            ImageRequest.Builder(context)
                .data(uri)
                .videoFrameMillis(500L)
                .crossfade(true)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = contentDescription,
            tint = TitaniumWhite,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Transparent Top Bar housing Shot Mode Switcher + YT Aspect Ratio Dropdown + Mic + Webcam + Settings.
 */
@Composable
private fun TransparentTopBar(
    uiState: ShooterUiState,
    webcamStatus: WebcamServerStatus,
    onSelectMode: (CaptureMode) -> Unit,
    onOpenAspectDropdown: () -> Unit,
    onOpenAudioDevices: () -> Unit,
    onOpenWebcamStudio: () -> Unit,
    onOpenCinemaMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = uiState.settings
    val rec = uiState.recording
    val audioHealthy = uiState.hasAudioPermission && s.audioCaptureEnabled

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassHudSoft)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {

        if (rec.isRecording) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(CinemaRed.copy(alpha = 0.28f))
                        .border(1.dp, CinemaRed, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(CinemaRed))
                    Text(
                        text = "REC ${formatTimecode(rec.elapsedMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TitaniumWhite,
                    )
                }
                Text(
                    text = "${s.resolution.shortLabel} · ${s.cinemaFps.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumWhite,
                )
            }
        } else {
            // Shot Settings / Mode Pills + Interactive YT Aspect Ratio Dropdown
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CaptureMode.entries.forEach { mode ->
                    val active = mode == s.captureMode
                    if (mode == CaptureMode.YT_PORTRAIT) {
                        val ratioLabel = s.activeAspectLabel()
                        Row(
                            modifier = Modifier
                                .testTag("aspect_ratio_dropdown_button")
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) TallyOrange.copy(alpha = 0.28f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (active) TallyOrange else GlassHudBorder,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable {
                                    if (!active) onSelectMode(CaptureMode.YT_PORTRAIT)
                                    onOpenAspectDropdown()
                                }
                                .padding(start = 9.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "YT $ratioLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) TitaniumWhite else SlateSilver,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = stringResource(R.string.cd_aspect_dropdown),
                                tint = if (active) TallyOrange else SlateSilver,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) TallyOrange.copy(alpha = 0.28f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (active) TallyOrange else GlassHudBorder,
                                    RoundedCornerShape(999.dp),
                                )
                                .clickable { onSelectMode(mode) }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) TitaniumWhite else SlateSilver,
                            )
                        }
                    }
                }
            }
        }

        // Microphone status & device quick picker
        Box(
            modifier = Modifier
                .size(30.dp)
                .testTag("mic_device_button")
                .clip(CircleShape)
                .background(if (audioHealthy) LevelGreen.copy(alpha = 0.18f) else CinemaRed.copy(alpha = 0.22f))
                .border(
                    1.dp,
                    if (audioHealthy) LevelGreen else CinemaRed,
                    CircleShape,
                )
                .clickable(onClick = onOpenAudioDevices),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (audioHealthy) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                contentDescription = stringResource(R.string.cd_audio_device),
                tint = if (audioHealthy) LevelGreen else CinemaRed,
                modifier = Modifier.size(15.dp),
            )
        }

        // Webcam Link icon
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (webcamStatus.isRunning) LevelGreen.copy(alpha = 0.22f) else GlassHudFill)
                .border(
                    1.dp,
                    if (webcamStatus.isRunning) LevelGreen else GlassHudBorder,
                    CircleShape,
                )
                .clickable(onClick = onOpenWebcamStudio),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CastConnected,
                contentDescription = stringResource(R.string.cd_webcam_link),
                tint = if (webcamStatus.isRunning) LevelGreen else TitaniumWhite,
                modifier = Modifier.size(15.dp),
            )
        }

        // Cinema Rig Menu / Settings icon
        Box(
            modifier = Modifier
                .size(30.dp)
                .testTag("cinema_menu_button")
                .clip(CircleShape)
                .background(GlassHudFill)
                .border(1.dp, GlassHudBorder, CircleShape)
                .clickable(onClick = onOpenCinemaMenu),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.cd_settings),
                tint = TitaniumWhite,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun ClickableAudioVuChip(
    uiState: ShooterUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audioActive = uiState.hasAudioPermission && uiState.settings.audioCaptureEnabled
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(GlassHudFill)
            .border(
                1.dp,
                if (audioActive) GlassHudBorder else CinemaRed.copy(alpha = 0.7f),
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = if (audioActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
            contentDescription = stringResource(R.string.cd_audio_device),
            tint = if (audioActive) LevelGreen else CinemaRed,
            modifier = Modifier.size(13.dp),
        )
        DualAudioVuMeters(
            ch1 = if (audioActive) uiState.telemetry.audioLevelCh1 else 0f,
            ch2 = if (audioActive) uiState.telemetry.audioLevelCh2 else 0f,
        )
    }
}

@Composable
private fun CameraLensPickerButton(
    uiState: ShooterUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = uiState.settings
    val badge = when {
        s.dualCameraEnabled -> s.dualLayout.label.take(4).uppercase()
        !s.lensFacingBack -> "SELF"
        else -> {
            uiState.capabilities.availableLenses
                .firstOrNull { it.id == s.selectedCameraId }
                ?.badge
                ?.substringBefore(" ")
                ?: "1x"
        }
    }
    Box(
        modifier = modifier
            .size(38.dp)
            .testTag("switch_lens_button")
            .clip(CircleShape)
            .background(if (s.dualCameraEnabled) PeakingCyan.copy(alpha = 0.2f) else GlassHudFill)
            .border(
                1.dp,
                if (s.dualCameraEnabled) PeakingCyan else GlassHudBorder,
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Cameraswitch,
                contentDescription = stringResource(R.string.cd_camera_picker),
                tint = if (s.dualCameraEnabled) PeakingCyan else TitaniumWhite,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = if (s.dualCameraEnabled) PeakingCyan else SlateSilver,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TransparentPortraitOverlay(
    uiState: ShooterUiState,
    webcamStatus: WebcamServerStatus,
    isHoldSwitcherExpanded: Boolean,
    onExpandSwitcher: (Boolean) -> Unit,
    viewModel: ShooterViewModel,
    onOpenLibrary: () -> Unit,
    onOpenWebcamStudio: () -> Unit,
    onOpenAspectDropdown: () -> Unit,
    onOpenCameraPicker: () -> Unit,
    onOpenAudioDevices: () -> Unit,
) {
    val s = uiState.settings
    val rec = uiState.recording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        TransparentTopBar(
            uiState = uiState,
            webcamStatus = webcamStatus,
            onSelectMode = viewModel::setCaptureMode,
            onOpenAspectDropdown = onOpenAspectDropdown,
            onOpenAudioDevices = onOpenAudioDevices,
            onOpenWebcamStudio = onOpenWebcamStudio,
            onOpenCinemaMenu = { viewModel.selectTray(ActiveDialTray.CINEMA_MENU) },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Histogram + Always-visible Live Clickable Audio VU Meters (Top-Left below top bar)
        if (!s.cleanHudMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 54.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (s.histogramEnabled) {
                    LiveHistogramWidget(bins = uiState.telemetry.histogramBins)
                }
                ClickableAudioVuChip(
                    uiState = uiState,
                    onClick = onOpenAudioDevices,
                )
            }
        }

        // Right-Edge Translucent Floating Quick-Lock Pills
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FloatingHudIconPill(
                icon = if (s.aeLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                active = s.aeLocked,
                activeColor = AmberRing,
                contentDescription = stringResource(R.string.cd_ael_toggle),
                onClick = viewModel::toggleAeLock,
            )
            FloatingHudIconPill(
                icon = Icons.Rounded.BlurOn,
                active = s.aiBlurEnabled,
                activeColor = PeakingCyan,
                contentDescription = "Toggle AI background blur",
                onClick = viewModel::toggleAiBlur,
            )
            FloatingHudIconPill(
                icon = Icons.Rounded.Bolt,
                active = s.torchEnabled,
                activeColor = TallyOrange,
                contentDescription = stringResource(R.string.cd_flash_toggle),
                onClick = viewModel::toggleTorch,
            )
            FloatingHudIconPill(
                icon = if (s.cleanHudMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                active = s.cleanHudMode,
                activeColor = PeakingCyan,
                contentDescription = stringResource(R.string.cd_disp_toggle),
                onClick = viewModel::toggleCleanHud,
            )
        }

        // Transparent Bottom Controls Deck
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = isHoldSwitcherExpanded,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                HoldControlSwitcherBar(
                    settings = s,
                    onSelectSlot = { slot ->
                        viewModel.setQuickSlot(slot)
                        viewModel.triggerQuickSlotAction(slot)
                    },
                    onDismiss = { onExpandSwitcher(false) },
                )
            }

            if (!s.cleanHudMode) {
                FocusRulerBar(
                    focusNormalized = s.manualFocusNormalized,
                    isManualFocus = s.focusMode == FocusMode.MF,
                    onFocusChange = viewModel::setManualFocus,
                    onToggleAfMf = {
                        viewModel.setFocusMode(if (s.focusMode == FocusMode.MF) FocusMode.AF_C else FocusMode.MF)
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassHudSoft)
                    .border(1.dp, GlassHudBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("gallery_button")
                            .clip(CircleShape)
                            .background(GlassHudFill)
                            .border(1.dp, GlassHudBorder, CircleShape)
                            .clickable(onClick = onOpenLibrary),
                        contentAlignment = Alignment.Center,
                    ) {
                        VideoAwareGalleryThumbnail(
                            uri = uiState.lastCapturedUri,
                            contentDescription = stringResource(R.string.cd_gallery),
                        )
                    }

                    UnifiedHoldControlHub(
                        settings = s,
                        isSwitcherExpanded = isHoldSwitcherExpanded,
                        onExpandSwitcher = onExpandSwitcher,
                        onTapActive = { viewModel.triggerQuickSlotAction() },
                        onSelectAndTriggerSlot = { slot ->
                            viewModel.setQuickSlot(slot)
                            viewModel.triggerQuickSlotAction(slot)
                        },
                    )
                }

                CinemaShutterButton(
                    isPhotoMode = s.captureMode == CaptureMode.PHOTO_RAW,
                    isRecording = rec.isRecording,
                    onClick = viewModel::triggerCaptureOrRecord,
                    size = 64.dp,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ExposureModeSegmentedPill(
                            selected = s.exposureMode,
                            onSelect = viewModel::setExposureMode,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TelemetryReadoutCell(
                                value = if (s.useShutterAngle) s.shutterAngle.label else ColorGradingEngine.formatShutterSpeed(s.shutterSpeedNs),
                                label = "SS",
                                highlighted = uiState.activeTray == ActiveDialTray.SHUTTER_EV,
                                onClick = { viewModel.selectTray(ActiveDialTray.SHUTTER_EV) },
                            )
                            TelemetryReadoutCell(
                                value = String.format("%+.1f", s.evIndex * uiState.capabilities.evStep),
                                label = "EV",
                                highlighted = uiState.activeTray == ActiveDialTray.SHUTTER_EV,
                                onClick = { viewModel.selectTray(ActiveDialTray.SHUTTER_EV) },
                            )
                            TelemetryReadoutCell(
                                value = if (s.iso >= 1000) String.format("%.1fK", s.iso / 1000f) else "${s.iso}",
                                label = "ISO",
                                highlighted = uiState.activeTray == ActiveDialTray.ISO_KELVIN,
                                onClick = { viewModel.selectTray(ActiveDialTray.ISO_KELVIN) },
                            )
                        }
                    }

                    CameraLensPickerButton(
                        uiState = uiState,
                        onClick = onOpenCameraPicker,
                    )
                }
            }
        }
    }
}

/**
 * Full-Screen Transparent Landscape Cinema Console (Auto-rotates smoothly, full feature parity, zero clipping).
 */
@Composable
private fun TransparentLandscapeOverlay(
    uiState: ShooterUiState,
    webcamStatus: WebcamServerStatus,
    isHoldSwitcherExpanded: Boolean,
    onExpandSwitcher: (Boolean) -> Unit,
    viewModel: ShooterViewModel,
    onOpenLibrary: () -> Unit,
    onOpenWebcamStudio: () -> Unit,
    onOpenAspectDropdown: () -> Unit,
    onOpenCameraPicker: () -> Unit,
    onOpenAudioDevices: () -> Unit,
) {
    val s = uiState.settings
    val caps = uiState.capabilities
    val rec = uiState.recording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        TransparentTopBar(
            uiState = uiState,
            webcamStatus = webcamStatus,
            onSelectMode = viewModel::setCaptureMode,
            onOpenAspectDropdown = onOpenAspectDropdown,
            onOpenAudioDevices = onOpenAudioDevices,
            onOpenWebcamStudio = onOpenWebcamStudio,
            onOpenCinemaMenu = { viewModel.selectTray(ActiveDialTray.CINEMA_MENU) },
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(end = 158.dp),
        )

        // Bottom-Left Transparent Telemetry, Histogram, Clickable VU & Focus Ruler
        if (!s.cleanHudMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(end = 158.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (s.histogramEnabled) {
                        LiveHistogramWidget(bins = uiState.telemetry.histogramBins)
                    }
                    ClickableAudioVuChip(
                        uiState = uiState,
                        onClick = onOpenAudioDevices,
                    )
                }

                FocusRulerBar(
                    focusNormalized = s.manualFocusNormalized,
                    isManualFocus = s.focusMode == FocusMode.MF,
                    onFocusChange = viewModel::setManualFocus,
                    onToggleAfMf = {
                        viewModel.setFocusMode(if (s.focusMode == FocusMode.MF) FocusMode.AF_C else FocusMode.MF)
                    },
                )

                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassHudSoft)
                        .border(1.dp, GlassHudBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TelemetryReadoutCell(
                        value = "${(caps.focalLengthMm * s.zoomRatio).roundToInt()}mm",
                        label = "LENS",
                        highlighted = false,
                        onClick = onOpenCameraPicker,
                    )
                    TelemetryReadoutCell(
                        value = "${s.iso}",
                        label = "ISO",
                        highlighted = uiState.activeTray == ActiveDialTray.ISO_KELVIN,
                        onClick = { viewModel.selectTray(ActiveDialTray.ISO_KELVIN) },
                    )
                    TelemetryReadoutCell(
                        value = if (s.useShutterAngle) s.shutterAngle.label else ColorGradingEngine.formatShutterSpeed(s.shutterSpeedNs),
                        label = "SS",
                        highlighted = uiState.activeTray == ActiveDialTray.SHUTTER_EV,
                        onClick = { viewModel.selectTray(ActiveDialTray.SHUTTER_EV) },
                    )
                    TelemetryReadoutCell(
                        value = String.format("%+.1f", s.evIndex * caps.evStep),
                        label = "EV",
                        highlighted = uiState.activeTray == ActiveDialTray.SHUTTER_EV,
                        onClick = { viewModel.selectTray(ActiveDialTray.SHUTTER_EV) },
                    )
                    TelemetryReadoutCell(
                        value = "${s.kelvin}K",
                        label = "WB",
                        highlighted = false,
                        onClick = { viewModel.selectTray(ActiveDialTray.ISO_KELVIN) },
                    )
                    Column {
                        Text(
                            text = "${s.resolution.shortLabel} · ${uiState.telemetry.batteryPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = TitaniumWhite,
                        )
                        Text(
                            text = String.format("%.1f GB", uiState.telemetry.freeStorageGb),
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver,
                        )
                    }
                }
            }
        }

        // Hold-to-Switch Floating Bar in Landscape
        AnimatedVisibility(
            visible = isHoldSwitcherExpanded,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 158.dp),
        ) {
            HoldControlSwitcherBar(
                settings = s,
                onSelectSlot = { slot ->
                    viewModel.setQuickSlot(slot)
                    viewModel.triggerQuickSlotAction(slot)
                },
                onDismiss = { onExpandSwitcher(false) },
            )
        }

        // Right Transparent Vertical Thumb Rail (Scrollable so zero clipping on any landscape height)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(148.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(GlassHudSoft)
                .border(1.dp, GlassHudBorder, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExposureModeSegmentedPill(
                selected = s.exposureMode,
                onSelect = viewModel::setExposureMode,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnifiedHoldControlHub(
                    settings = s,
                    isSwitcherExpanded = isHoldSwitcherExpanded,
                    onExpandSwitcher = onExpandSwitcher,
                    onTapActive = { viewModel.triggerQuickSlotAction() },
                    onSelectAndTriggerSlot = { slot ->
                        viewModel.setQuickSlot(slot)
                        viewModel.triggerQuickSlotAction(slot)
                    },
                )
                CircularAfMfButton(
                    isManualFocus = s.focusMode == FocusMode.MF,
                    onClick = {
                        viewModel.setFocusMode(if (s.focusMode == FocusMode.MF) FocusMode.AF_C else FocusMode.MF)
                    },
                )
            }

            BlackmagicDPadRecordCluster(
                isRecording = rec.isRecording,
                isPaused = rec.isPaused,
                isPhotoMode = s.captureMode == CaptureMode.PHOTO_RAW,
                torchEnabled = s.torchEnabled,
                onRecordOrSnap = viewModel::triggerCaptureOrRecord,
                onPauseResume = viewModel::togglePauseRecording,
                onToggleTorch = viewModel::toggleTorch,
                onToggleCleanHud = viewModel::toggleCleanHud,
                onFlagClip = viewModel::flagCurrentMoment,
            )

            // Quick Locks Row (AE-L & AI Blur parity in Landscape)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingHudIconPill(
                    icon = if (s.aeLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    active = s.aeLocked,
                    activeColor = AmberRing,
                    contentDescription = stringResource(R.string.cd_ael_toggle),
                    onClick = viewModel::toggleAeLock,
                )
                FloatingHudIconPill(
                    icon = Icons.Rounded.BlurOn,
                    active = s.aiBlurEnabled,
                    activeColor = PeakingCyan,
                    contentDescription = "Toggle AI background blur",
                    onClick = viewModel::toggleAiBlur,
                )
            }

            // Gallery Video Thumbnail & Camera/Dual Picker Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("gallery_button")
                        .clip(CircleShape)
                        .background(GlassHudFill)
                        .border(1.dp, GlassHudBorder, CircleShape)
                        .clickable(onClick = onOpenLibrary),
                    contentAlignment = Alignment.Center,
                ) {
                    VideoAwareGalleryThumbnail(
                        uri = uiState.lastCapturedUri,
                        contentDescription = stringResource(R.string.cd_gallery),
                    )
                }
                CameraLensPickerButton(
                    uiState = uiState,
                    onClick = onOpenCameraPicker,
                )
            }
        }
    }
}

@Composable
private fun FloatingHudIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) activeColor.copy(alpha = 0.25f) else GlassHudFill)
            .border(1.dp, if (active) activeColor else GlassHudBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeColor else TitaniumWhite,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TelemetryReadoutCell(
    value: String,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) TallyOrange.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) TallyOrange else TitaniumWhite,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateSilver,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PermissionOnboardingView(onRequestPermissions: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(ChassisSurface)
                .border(1.dp, HairlineStroke, RoundedCornerShape(24.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShooterLogoMark(size = 84.dp)
            Text(
                text = "SHOOTER // PRO DSLR",
                style = MaterialTheme.typography.titleLarge,
                color = TitaniumWhite,
            )
            Text(
                text = stringResource(R.string.permission_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = SlateSilver,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TallyOrange,
                    contentColor = TitaniumWhite,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("grant_camera_permission_button"),
            ) {
                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.permission_grant),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
