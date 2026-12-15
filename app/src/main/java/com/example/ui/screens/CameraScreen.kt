package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.view.MotionEvent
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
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
import com.example.ui.components.BlackmagicDPadRecordCluster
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
    val webcamStatus by viewModel.webcamStatus.collectAsStateWithLifecycle()
    val aiBlurBitmap by viewModel.aiBlurBitmap.collectAsStateWithLifecycle()

    var isHoldSwitcherExpanded by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val cam = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val aud = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        viewModel.updatePermissions(cam, aud)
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

    BackHandler(enabled = uiState.activeTray != ActiveDialTray.NONE || isHoldSwitcherExpanded) {
        if (isHoldSwitcherExpanded) {
            isHoldSwitcherExpanded = false
        } else {
            viewModel.closeTray()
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

    // Only rebind camera session on structural pipeline changes or screen orientation changes
    val s = uiState.settings
    val isPhotoMode = s.captureMode == CaptureMode.PHOTO_RAW
    LaunchedEffect(
        previewViewRef,
        uiState.hasCameraPermission,
        s.lensFacingBack,
        isPhotoMode,
        s.resolution,
        s.bitrateTier,
        s.cinemaFps,
        s.hdr10BitEnabled,
        s.stabilizationEnabled,
        configuration.orientation,
    ) {
        previewViewRef?.let { pv ->
            viewModel.bindCamera(lifecycleOwner, pv)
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
            )
        }

        // 3. ACTIVE TRAY MODAL (Shutter/EV, ISO/Kelvin, Color Grading, Full Cinema Menu)
        AnimatedVisibility(
            visible = uiState.activeTray != ActiveDialTray.NONE,
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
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
                        onResolution = viewModel::setResolution,
                        onBitrate = viewModel::setBitrateTier,
                        onFps = viewModel::setCinemaFps,
                        onAspect = viewModel::setAspectFrame,
                        onToggleStabilization = viewModel::toggleStabilization,
                        onToggleLowLight = viewModel::toggleLowLightBoost,
                        onToggleAiBlur = viewModel::toggleAiBlur,
                        onAiBlurStrength = viewModel::setAiBlurStrength,
                        onToggleFaceDetection = viewModel::toggleFaceDetection,
                        onToggleHdr10 = viewModel::toggleHdr10Bit,
                        onToggleFocusPeaking = viewModel::toggleFocusPeaking,
                        onToggleZebra = viewModel::toggleZebra,
                        onToggleGrid = viewModel::toggleGrid,
                        onToggleHistogram = viewModel::toggleHistogram,
                        onClose = viewModel::closeTray,
                    )
                }
                ActiveDialTray.FOCUS_ZOOM, ActiveDialTray.NONE -> Unit
            }
        }

        // 4. TRANSIENT STATUS PILL
        AnimatedVisibility(
            visible = uiState.statusBanner != null,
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

/**
 * Transparent Top Bar housing Official Shooter Icon + Shot Mode Switcher + Webcam + Settings.
 */
@Composable
private fun TransparentTopBar(
    uiState: ShooterUiState,
    webcamStatus: WebcamServerStatus,
    onSelectMode: (CaptureMode) -> Unit,
    onOpenWebcamStudio: () -> Unit,
    onOpenCinemaMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = uiState.settings
    val rec = uiState.recording

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassHudSoft)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShooterLogoMark(
            size = 28.dp,
            isRecording = rec.isRecording,
        )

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
            // Shot Settings / Mode Pills directly in the transparent top bar (no bottom clipping!)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CaptureMode.entries.forEach { mode ->
                    val active = mode == s.captureMode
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

        // Webcam Link icon
        Box(
            modifier = Modifier
                .size(32.dp)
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
                modifier = Modifier.size(16.dp),
            )
        }

        // Cinema Rig Menu / Settings icon
        Box(
            modifier = Modifier
                .size(32.dp)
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
                modifier = Modifier.size(16.dp),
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
        // Transparent Top Bar with Official Icon + Shot Modes
        TransparentTopBar(
            uiState = uiState,
            webcamStatus = webcamStatus,
            onSelectMode = viewModel::setCaptureMode,
            onOpenWebcamStudio = onOpenWebcamStudio,
            onOpenCinemaMenu = { viewModel.selectTray(ActiveDialTray.CINEMA_MENU) },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Histogram + Shot Telemetry Pill (Top-Left below top bar)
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
                if (rec.isRecording) {
                    DualAudioVuMeters(
                        ch1 = uiState.telemetry.audioLevelCh1,
                        ch2 = uiState.telemetry.audioLevelCh2,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassHudFill)
                            .border(1.dp, GlassHudBorder, RoundedCornerShape(8.dp))
                            .padding(6.dp),
                    )
                }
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

        // Transparent Bottom Controls Deck (Zero Clipping, No Mode Strip)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Hold-to-Switch Expanded Control Strip (shows when Unified Hub is held ~1s)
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

            // Focus Ruler + Circular AF/MF Button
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

            // Transparent Frosted Control Deck (Unified Hub + Shutter + M/S/I + Telemetry + Gallery/Switch)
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
                // Left Cluster: Gallery + Unified Hold-to-Switch Control Hub
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("gallery_button")
                            .clip(CircleShape)
                            .background(GlassHudFill)
                            .border(1.dp, GlassHudBorder, CircleShape)
                            .clickable(onClick = onOpenLibrary),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (uiState.lastCapturedUri != null) {
                            AsyncImage(
                                model = uiState.lastCapturedUri,
                                contentDescription = stringResource(R.string.cd_gallery),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.cd_gallery),
                                tint = TitaniumWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        }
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

                // Center: Tactile Cinema Record / Shutter Button
                CinemaShutterButton(
                    isPhotoMode = s.captureMode == CaptureMode.PHOTO_RAW,
                    isRecording = rec.isRecording,
                    onClick = viewModel::triggerCaptureOrRecord,
                    size = 64.dp,
                )

                // Right Cluster: M/S/I + SS/EV/ISO + Lens Flip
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

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("switch_lens_button")
                            .clip(CircleShape)
                            .background(GlassHudFill)
                            .border(1.dp, GlassHudBorder, CircleShape)
                            .clickable(onClick = viewModel::switchLens),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = stringResource(R.string.cd_switch_camera),
                            tint = TitaniumWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-Screen Transparent Landscape Cinema Console (Auto-rotates cleanly, zero clipping).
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
) {
    val s = uiState.settings
    val caps = uiState.capabilities
    val rec = uiState.recording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Transparent Top Bar spanning left/center area
        TransparentTopBar(
            uiState = uiState,
            webcamStatus = webcamStatus,
            onSelectMode = viewModel::setCaptureMode,
            onOpenWebcamStudio = onOpenWebcamStudio,
            onOpenCinemaMenu = { viewModel.selectTray(ActiveDialTray.CINEMA_MENU) },
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(end = 158.dp),
        )

        // Bottom-Left Transparent Telemetry & Scopes Strip
        if (!s.cleanHudMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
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
                    DualAudioVuMeters(
                        ch1 = uiState.telemetry.audioLevelCh1,
                        ch2 = uiState.telemetry.audioLevelCh2,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassHudFill)
                            .border(1.dp, GlassHudBorder, RoundedCornerShape(8.dp))
                            .padding(6.dp),
                    )
                }

                // Translucent Blackmagic Telemetry Bar
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassHudSoft)
                        .border(1.dp, GlassHudBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TelemetryReadoutCell(
                        value = "${(caps.focalLengthMm * s.zoomRatio).roundToInt()}mm",
                        label = "LENS",
                        highlighted = false,
                        onClick = {},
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

        // Right Transparent Vertical Thumb Rail (Scrollable so zero clipping on any landscape height!)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(146.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(GlassHudSoft)
                .border(1.dp, GlassHudBorder, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(GlassHudFill)
                        .border(1.dp, GlassHudBorder, CircleShape)
                        .clickable(onClick = onOpenLibrary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_gallery),
                        tint = TitaniumWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(GlassHudFill)
                        .border(1.dp, GlassHudBorder, CircleShape)
                        .clickable(onClick = viewModel::switchLens),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_switch_camera),
                        tint = TitaniumWhite,
                        modifier = Modifier.size(18.dp),
                    )
                }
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
            .size(40.dp)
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
