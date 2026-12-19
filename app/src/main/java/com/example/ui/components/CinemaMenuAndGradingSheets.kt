package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import com.example.camera.AudioInputDeviceOption
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.LevelGreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.camera.AspectRatioFrame
import com.example.camera.CameraHardwareCapabilities
import com.example.camera.CinemaFps
import com.example.camera.ColorGradingEngine
import com.example.camera.ColorGradingSettings
import com.example.camera.ColorProfile
import com.example.camera.ManualCameraSettings
import com.example.camera.ShutterAngle
import com.example.camera.VideoBitrateTier
import com.example.camera.VideoResolution
import com.example.ui.theme.AmberRing
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.DialElevated
import com.example.ui.theme.DialSurface
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite
import kotlin.math.roundToInt

@Composable
fun ColorGradingPanel(
    grading: ColorGradingSettings,
    onUpdate: (ColorGradingSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.96f))
            .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "COLOR GRADING & LUT",
                    style = MaterialTheme.typography.labelLarge,
                    color = TitaniumWhite,
                )
                Text(
                    text = grading.profile.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateSilver,
                )
            }
            Row {
                IconButton(onClick = { onUpdate(ColorGradingSettings()) }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset color grading",
                        tint = SlateSilver,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close color grading",
                        tint = TitaniumWhite,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ColorProfile.entries.forEach { profile ->
                val selected = profile == grading.profile
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) TallyOrange.copy(alpha = 0.2f) else DialSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) TallyOrange else HairlineStroke,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onUpdate(grading.copy(profile = profile)) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = profile.shortCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) TallyOrange else TitaniumWhite,
                    )
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver,
                    )
                }
            }
        }

        GradeSliderRow(
            label = "CONTRAST",
            valueText = String.format("%.2f", grading.contrast),
            value = grading.contrast,
            range = 0.6f..1.5f,
            onValueChange = { onUpdate(grading.copy(contrast = it)) },
        )
        GradeSliderRow(
            label = "SATURATION",
            valueText = String.format("%.2f", grading.saturation),
            value = grading.saturation,
            range = 0.0f..1.6f,
            onValueChange = { onUpdate(grading.copy(saturation = it)) },
        )
        GradeSliderRow(
            label = "WARMTH",
            valueText = String.format("%+.2f", grading.warmth),
            value = grading.warmth,
            range = -0.4f..0.4f,
            onValueChange = { onUpdate(grading.copy(warmth = it)) },
        )
        GradeSliderRow(
            label = "SHADOW LIFT (DARK)",
            valueText = String.format("+%.0f%%", grading.shadowLift * 100f),
            value = grading.shadowLift,
            range = 0.0f..0.35f,
            onValueChange = { onUpdate(grading.copy(shadowLift = it)) },
        )
    }
}

@Composable
private fun GradeSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = TallyOrange,
                activeTrackColor = TallyOrange,
                inactiveTrackColor = HairlineStroke,
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}

@Composable
fun ShutterAndEvPanel(
    settings: ManualCameraSettings,
    capabilities: CameraHardwareCapabilities,
    onSelectShutterAngle: (ShutterAngle) -> Unit,
    onShutterNormalized: (Float) -> Unit,
    onEvChange: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shutterPresets = listOf(
        125_000_000L, // 1/8s (dark)
        66_666_666L,  // 1/15s
        41_666_666L,  // 1/24s
        20_833_333L,  // 1/48s
        16_666_666L,  // 1/60s
        8_333_333L,   // 1/120s
        4_000_000L,   // 1/250s
        2_000_000L,   // 1/500s
        1_000_000L,   // 1/1000s
        500_000L,     // 1/2000s
        250_000L,     // 1/4000s
    )
    val nearestIdx = shutterPresets.indices.minByOrNull { idx ->
        kotlin.math.abs(shutterPresets[idx] - settings.shutterSpeedNs)
    } ?: 3
    val shutterNorm = nearestIdx.toFloat() / (shutterPresets.size - 1).toFloat()

    val evMin = capabilities.evRange.lower
    val evMax = capabilities.evRange.upper
    val evSpan = (evMax - evMin).coerceAtLeast(1)
    val evNorm = (settings.evIndex - evMin).toFloat() / evSpan.toFloat()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.96f))
            .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SHUTTER ANGLE & EXPOSURE",
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumWhite,
            )
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close shutter panel", tint = TitaniumWhite)
            }
        }

        // Cinema Shutter Angle quick presets (90, 180, 270, 360)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShutterAngle.entries.forEach { angle ->
                val active = settings.useShutterAngle && settings.shutterAngle == angle
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) TallyOrange.copy(alpha = 0.22f) else DialSurface)
                        .border(1.dp, if (active) TallyOrange else HairlineStroke, RoundedCornerShape(10.dp))
                        .clickable { onSelectShutterAngle(angle) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = angle.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) TallyOrange else TitaniumWhite,
                    )
                }
            }
        }

        PrecisionRulerSlider(
            title = "SHUTTER SPEED (MANUAL)",
            valueLabel = ColorGradingEngine.formatShutterSpeed(settings.shutterSpeedNs),
            value = shutterNorm,
            onValueChange = onShutterNormalized,
            accentColor = TallyOrange,
        )

        PrecisionRulerSlider(
            title = "EV COMPENSATION",
            valueLabel = String.format("%+.1f EV", settings.evIndex * capabilities.evStep),
            value = evNorm,
            onValueChange = { norm ->
                val idx = (evMin + (norm * evSpan).roundToInt()).coerceIn(evMin, evMax)
                onEvChange(idx)
            },
            accentColor = AmberRing,
        )
    }
}

@Composable
fun IsoAndKelvinPanel(
    settings: ManualCameraSettings,
    capabilities: CameraHardwareCapabilities,
    onIsoChange: (Int) -> Unit,
    onKelvinChange: (Int) -> Unit,
    onToggleAwb: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isoMin = capabilities.isoRange.lower
    val isoMax = capabilities.isoRange.upper.coerceAtLeast(isoMin + 100)
    val isoNorm = (settings.iso - isoMin).toFloat() / (isoMax - isoMin).toFloat()
    val kelvinNorm = (settings.kelvin - 2500).toFloat() / (8000 - 2500).toFloat()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.96f))
            .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ISO SENSITIVITY & KELVIN WB",
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumWhite,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (settings.awbAuto) TallyOrange.copy(alpha = 0.22f) else DialSurface)
                        .border(1.dp, if (settings.awbAuto) TallyOrange else HairlineStroke, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleAwb)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (settings.awbAuto) "AWB ON" else "MANUAL WB",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.awbAuto) TallyOrange else TitaniumWhite,
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close ISO panel", tint = TitaniumWhite)
                }
            }
        }

        // Quick ISO stops
        val isoStops = listOf(100, 200, 400, 800, 1600, 3200, 6400).filter {
            it in isoMin..isoMax
        }.ifEmpty { listOf(isoMin, isoMax) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            isoStops.forEach { stop ->
                val selected = kotlin.math.abs(settings.iso - stop) < 40
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) TallyOrange.copy(alpha = 0.22f) else DialSurface)
                        .border(1.dp, if (selected) TallyOrange else HairlineStroke, RoundedCornerShape(8.dp))
                        .clickable { onIsoChange(stop) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "$stop",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) TallyOrange else TitaniumWhite,
                    )
                }
            }
        }

        PrecisionRulerSlider(
            title = "SENSOR ISO (${isoMin}–${isoMax})",
            valueLabel = "ISO ${settings.iso}",
            value = isoNorm,
            onValueChange = { norm ->
                val raw = isoMin + (norm * (isoMax - isoMin)).roundToInt()
                val stepped = ((raw / 50.0).roundToInt() * 50).coerceIn(isoMin, isoMax)
                onIsoChange(stepped)
            },
            accentColor = TallyOrange,
        )

        PrecisionRulerSlider(
            title = "WHITE BALANCE KELVIN",
            valueLabel = if (settings.awbAuto) "AWB (${settings.kelvin}K)" else "${settings.kelvin}K",
            value = kelvinNorm,
            onValueChange = { norm ->
                val raw = 2500 + (norm * 5500).roundToInt()
                val stepped = ((raw / 100.0).roundToInt() * 100).coerceIn(2500, 8000)
                onKelvinChange(stepped)
            },
            accentColor = PeakingCyan,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaFullMenuPanel(
    settings: ManualCameraSettings,
    capabilities: CameraHardwareCapabilities,
    hasAudioPermission: Boolean,
    audioDevices: List<AudioInputDeviceOption>,
    onResolution: (VideoResolution) -> Unit,
    onBitrate: (VideoBitrateTier) -> Unit,
    onFps: (CinemaFps) -> Unit,
    onAspect: (AspectRatioFrame) -> Unit,
    onToggleStabilization: () -> Unit,
    onToggleLowLight: () -> Unit,
    onToggleAiBlur: () -> Unit,
    onAiBlurStrength: (Float) -> Unit,
    onToggleAutoProcessPortrait: () -> Unit,
    onToggleFaceDetection: () -> Unit,
    onToggleHdr10: () -> Unit,
    onToggleFocusPeaking: () -> Unit,
    onToggleZebra: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleHistogram: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onToggleAudioCapture: () -> Unit,
    onSelectAudioDevice: (AudioInputDeviceOption) -> Unit,
    onRefreshAudioDevices: () -> Unit,
    onPickStorageFolder: () -> Unit,
    onResetDefaultStorage: () -> Unit,
    onOpenCameraPicker: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.97f))
            .border(1.dp, HairlineStroke, RoundedCornerShape(18.dp))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "CINEMA RIG MENU",
                style = MaterialTheme.typography.titleMedium,
                color = TitaniumWhite,
            )
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close cinema menu", tint = TitaniumWhite)
            }
        }

        // MULTI-CAMERA & DUAL RECORDING SHORTCUT
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface.copy(alpha = 0.9f))
                .border(
                    1.dp,
                    if (settings.dualCameraEnabled) PeakingCyan else HairlineStroke,
                    RoundedCornerShape(12.dp),
                )
                .clickable {
                    onClose()
                    onOpenCameraPicker()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = null, tint = TallyOrange, modifier = Modifier.size(20.dp))
                Column {
                    Text(
                        text = if (settings.dualCameraEnabled) "Dual Camera (${settings.dualLayout.label})" else "Camera Lenses & Dual Recording",
                        style = MaterialTheme.typography.labelLarge,
                        color = TitaniumWhite,
                    )
                    Text(
                        text = "${capabilities.availableLenses.size.coerceAtLeast(2)} lenses · PiP, Podcast, Grid, Director",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateSilver,
                    )
                }
            }
            Text(
                text = "Select",
                style = MaterialTheme.typography.labelMedium,
                color = PeakingCyan,
            )
        }

        // STORAGE LOCATION PICKER (Android SAF Folder / SD Card)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface.copy(alpha = 0.9f))
                .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = AmberRing, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "STORAGE LOCATION", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                    Text(text = settings.customStorageLabel, style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TallyOrange.copy(alpha = 0.22f))
                        .border(1.dp, TallyOrange, RoundedCornerShape(10.dp))
                        .clickable(onClick = onPickStorageFolder)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Choose Folder / SD", style = MaterialTheme.typography.labelMedium, color = TallyOrange)
                }
                if (settings.customStorageTreeUri != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(DialElevated)
                            .border(1.dp, HairlineStroke, RoundedCornerShape(10.dp))
                            .clickable(onClick = onResetDefaultStorage)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Default", style = MaterialTheme.typography.labelMedium, color = SlateSilver)
                    }
                }
            }
        }

        // AUDIO & MICROPHONE INPUT DEVICE
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface.copy(alpha = 0.9f))
                .border(1.dp, HairlineStroke, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (settings.audioCaptureEnabled && hasAudioPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = null,
                        tint = if (settings.audioCaptureEnabled && hasAudioPermission) LevelGreen else CinemaRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(text = "AUDIO & MICROPHONE INPUT", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                }
                IconButton(onClick = onRefreshAudioDevices, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh microphones", tint = SlateSilver, modifier = Modifier.size(16.dp))
                }
            }
            if (!hasAudioPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TallyOrange)
                        .clickable(onClick = onRequestAudioPermission)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Grant Microphone Permission", style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
                }
            }
            MenuToggleRow(
                title = "Record Audio in Video Clips",
                subtitle = "48 kHz AAC 192 kbps camcorder audio track",
                checked = settings.audioCaptureEnabled,
                onCheckedChange = { onToggleAudioCapture() },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                audioDevices.forEach { dev ->
                    val selected = settings.selectedAudioDeviceId == dev.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) LevelGreen.copy(alpha = 0.2f) else DialElevated)
                            .border(1.dp, if (selected) LevelGreen else HairlineStroke, RoundedCornerShape(10.dp))
                            .clickable { onSelectAudioDevice(dev) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "${dev.name} (${dev.typeLabel})",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) LevelGreen else TitaniumWhite,
                        )
                    }
                }
            }
        }

        MenuChipGroup(
            title = "RESOLUTION",
            items = VideoResolution.entries.map { it to it.label },
            selected = settings.resolution,
            onSelect = onResolution,
        )

        MenuChipGroup(
            title = "ENCODING BITRATE",
            items = VideoBitrateTier.entries.map { it to it.label },
            selected = settings.bitrateTier,
            onSelect = onBitrate,
        )

        MenuChipGroup(
            title = "CINEMA FRAME RATE",
            items = CinemaFps.entries.map { it to "${it.label} FPS" },
            selected = settings.cinemaFps,
            onSelect = onFps,
        )

        MenuChipGroup(
            title = "FRAME LINES / ASPECT",
            items = AspectRatioFrame.entries.map { it to it.label },
            selected = settings.aspectFrame,
            onSelect = onAspect,
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MenuToggleRow(
                title = "AI Auto Background Blur (Bokeh)",
                subtitle = "On-device ML Kit subject segmentation & f/1.4 blur",
                checked = settings.aiBlurEnabled,
                onCheckedChange = { onToggleAiBlur() },
            )
            if (settings.aiBlurEnabled) {
                GradeSliderRow(
                    label = "BOKEH STRENGTH",
                    valueText = String.format("%.0f%%", settings.aiBlurStrength * 100f),
                    value = settings.aiBlurStrength,
                    range = 0.2f..1.0f,
                    onValueChange = onAiBlurStrength,
                )
            }
            MenuToggleRow(
                title = "Post-Record Portrait Video Processing",
                subtitle = "After recording stops, renders smooth bokeh + LUT while keeping original master",
                checked = settings.autoProcessPortraitVideo,
                onCheckedChange = { onToggleAutoProcessPortrait() },
            )
            MenuToggleRow(
                title = "AI Face Detection & Auto-AF",
                subtitle = "Real-time face tracking brackets & priority focus",
                checked = settings.faceDetectionEnabled,
                onCheckedChange = { onToggleFaceDetection() },
            )
            MenuToggleRow(
                title = "Low-Light Dark Optimization",
                subtitle = if (capabilities.supportsLowLightBoost) "Hardware LLB + 360° Shutter" else "Extended Exposure + Shadow Lift",
                checked = settings.lowLightBoostEnabled,
                onCheckedChange = { onToggleLowLight() },
            )
            MenuToggleRow(
                title = "Cinema Optical/EIS Stabilization",
                subtitle = "Smooth handheld walking shots",
                checked = settings.stabilizationEnabled,
                onCheckedChange = { onToggleStabilization() },
            )
            MenuToggleRow(
                title = "10-Bit HLG HDR Video",
                subtitle = "Wide dynamic range (device dependent)",
                checked = settings.hdr10BitEnabled,
                onCheckedChange = { onToggleHdr10() },
            )
            MenuToggleRow(
                title = "Focus Peaking Sharpness Scope",
                subtitle = "Live edge sharpness telemetry",
                checked = settings.focusPeakingEnabled,
                onCheckedChange = { onToggleFocusPeaking() },
            )
            MenuToggleRow(
                title = "Highlight Zebra Clipping Alert",
                subtitle = "Warns when highlights exceed 95% luma",
                checked = settings.zebraEnabled,
                onCheckedChange = { onToggleZebra() },
            )
            MenuToggleRow(
                title = "Rule-of-Thirds & Horizon Level",
                subtitle = "DSLR grid overlay",
                checked = settings.gridOverlayEnabled,
                onCheckedChange = { onToggleGrid() },
            )
            MenuToggleRow(
                title = "Live Luminance Histogram",
                subtitle = "Real-time tonal exposure graph",
                checked = settings.histogramEnabled,
                onCheckedChange = { onToggleHistogram() },
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MenuChipGroup(
    title: String,
    items: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { (item, label) ->
                val isSelected = item == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) TallyOrange.copy(alpha = 0.22f) else DialSurface)
                        .border(1.dp, if (isSelected) TallyOrange else HairlineStroke, RoundedCornerShape(10.dp))
                        .clickable { onSelect(item) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) TallyOrange else TitaniumWhite,
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DialSurface.copy(alpha = 0.7f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TitaniumWhite)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = SlateSilver)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TitaniumWhite,
                checkedTrackColor = TallyOrange,
                uncheckedThumbColor = SlateSilver,
                uncheckedTrackColor = DialElevated,
            ),
        )
    }
}
