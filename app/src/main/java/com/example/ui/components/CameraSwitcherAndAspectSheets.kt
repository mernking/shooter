package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.camera.AspectRatioFrame
import com.example.camera.AudioInputDeviceOption
import com.example.camera.CameraHardwareCapabilities
import com.example.camera.CameraLensOption
import com.example.camera.DualCameraLayout
import com.example.camera.ManualCameraSettings
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.DialElevated
import com.example.ui.theme.DialSurface
import com.example.ui.theme.GlassHudBorder
import com.example.ui.theme.GlassHudFill
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AspectRatioDropdownSheet(
    settings: ManualCameraSettings,
    onSelectAspect: (AspectRatioFrame) -> Unit,
    onApplyCustomAspect: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var customW by remember(settings.customAspectWidth) { mutableIntStateOf(settings.customAspectWidth) }
    var customH by remember(settings.customAspectHeight) { mutableIntStateOf(settings.customAspectHeight) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.94f))
            .border(1.dp, GlassHudBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ASPECT RATIO & CUSTOM FRAME",
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumWhite,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close aspect selector", tint = TitaniumWhite)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectRatioFrame.entries.forEach { frame ->
                val selected = settings.aspectFrame == frame
                val text = if (frame == AspectRatioFrame.RATIO_CUSTOM) {
                    "CUSTOM ($customW:$customH)"
                } else {
                    frame.label
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) TallyOrange.copy(alpha = 0.24f) else DialSurface)
                        .border(1.dp, if (selected) TallyOrange else HairlineStroke, RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectAspect(frame)
                            if (frame != AspectRatioFrame.RATIO_CUSTOM) {
                                onDismiss()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) TallyOrange else TitaniumWhite,
                    )
                }
            }
        }

        // Custom Width : Height controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface.copy(alpha = 0.85f))
                .border(1.dp, GlassHudBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "CUSTOM W:H", style = MaterialTheme.typography.labelSmall, color = SlateSilver)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmallStepperChip(label = "W", value = customW, onMinus = { customW = (customW - 1).coerceAtLeast(1) }, onPlus = { customW = (customW + 1).coerceAtMost(99) })
                Text(text = ":", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                SmallStepperChip(label = "H", value = customH, onMinus = { customH = (customH - 1).coerceAtLeast(1) }, onPlus = { customH = (customH + 1).coerceAtMost(99) })
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(TallyOrange)
                    .clickable {
                        onApplyCustomAspect(customW, customH)
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(text = "Apply", style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
            }
        }
    }
}

@Composable
private fun SmallStepperChip(
    label: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(DialElevated)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        IconButton(onClick = onMinus, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = TitaniumWhite, modifier = Modifier.size(14.dp))
        }
        Text(text = "$value", style = MaterialTheme.typography.labelLarge, color = PeakingCyan)
        IconButton(onClick = onPlus, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = TitaniumWhite, modifier = Modifier.size(14.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraAndDualLayoutSheet(
    settings: ManualCameraSettings,
    capabilities: CameraHardwareCapabilities,
    onSelectSingleLens: (CameraLensOption) -> Unit,
    onQuickFlip: () -> Unit,
    onToggleDualCamera: (Boolean) -> Unit,
    onSelectDualLayout: (DualCameraLayout) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.95f))
            .border(1.dp, GlassHudBorder, RoundedCornerShape(18.dp))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Cameraswitch, contentDescription = null, tint = TallyOrange, modifier = Modifier.size(18.dp))
                Text(
                    text = "CAMERA LENSES & DUAL RECORDING",
                    style = MaterialTheme.typography.labelLarge,
                    color = TitaniumWhite,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close camera picker", tint = TitaniumWhite)
            }
        }

        Text(
            text = "AVAILABLE HARDWARE CAMERAS",
            style = MaterialTheme.typography.labelSmall,
            color = SlateSilver,
        )

        if (capabilities.availableLenses.isEmpty()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(DialSurface)
                    .border(1.dp, HairlineStroke, RoundedCornerShape(10.dp))
                    .clickable {
                        onQuickFlip()
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = if (settings.lensFacingBack) "Switch to Front Camera" else "Switch to Back Camera",
                    style = MaterialTheme.typography.labelMedium,
                    color = TitaniumWhite,
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                capabilities.availableLenses.forEach { lens ->
                    val selected = !settings.dualCameraEnabled && (
                        settings.selectedCameraId == lens.id ||
                            (settings.selectedCameraId == null && settings.lensFacingBack == lens.isBack &&
                                capabilities.availableLenses.firstOrNull { it.isBack == settings.lensFacingBack }?.id == lens.id)
                        )
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) TallyOrange.copy(alpha = 0.24f) else DialSurface)
                            .border(1.dp, if (selected) TallyOrange else HairlineStroke, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectSingleLens(lens)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = lens.badge,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TallyOrange else TitaniumWhite,
                        )
                        Text(
                            text = "ID ${lens.id} · ${lens.focalMm}mm",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver,
                        )
                    }
                }
            }
        }

        // Samsung-style Dual Camera Toggle + Layouts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface.copy(alpha = 0.85f))
                .border(
                    1.dp,
                    if (settings.dualCameraEnabled) PeakingCyan else HairlineStroke,
                    RoundedCornerShape(12.dp),
                )
                .clickable { onToggleDualCamera(!settings.dualCameraEnabled) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Dual Camera Recording (Both Lenses)",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (capabilities.supportsDualConcurrent) TitaniumWhite else SlateSilver,
                )
                Text(
                    text = if (capabilities.supportsDualConcurrent) {
                        "Hardware ConcurrentCamera ready: record Front + Back together"
                    } else {
                        "Hardware concurrent dual-camera not reported by this chipset"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateSilver,
                )
            }
            Switch(
                checked = settings.dualCameraEnabled,
                onCheckedChange = { onToggleDualCamera(it) },
                enabled = capabilities.supportsDualConcurrent,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TitaniumWhite,
                    checkedTrackColor = PeakingCyan,
                    uncheckedThumbColor = SlateSilver,
                    uncheckedTrackColor = DialElevated,
                ),
            )
        }

        if (capabilities.supportsDualConcurrent) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.ViewQuilt, contentDescription = null, tint = PeakingCyan, modifier = Modifier.size(16.dp))
                Text(text = "DUAL CAMERA LAYOUT STYLE", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DualCameraLayout.entries.forEach { layout ->
                    val active = settings.dualCameraEnabled && settings.dualLayout == layout
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) PeakingCyan.copy(alpha = 0.22f) else DialSurface)
                            .border(1.dp, if (active) PeakingCyan else HairlineStroke, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectDualLayout(layout)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = layout.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) PeakingCyan else TitaniumWhite,
                        )
                        Text(
                            text = layout.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateSilver,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioDeviceQuickSheet(
    settings: ManualCameraSettings,
    hasAudioPermission: Boolean,
    audioDevices: List<AudioInputDeviceOption>,
    onRequestAudioPermission: () -> Unit,
    onToggleAudioCapture: () -> Unit,
    onSelectAudioDevice: (AudioInputDeviceOption) -> Unit,
    onRefreshDevices: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ChassisSurface.copy(alpha = 0.95f))
            .border(1.dp, GlassHudBorder, RoundedCornerShape(18.dp))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (settings.audioCaptureEnabled && hasAudioPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = null,
                    tint = if (settings.audioCaptureEnabled && hasAudioPermission) LevelGreen else CinemaRed,
                    modifier = Modifier.size(18.dp),
                )
                Text(text = "AUDIO CAPTURE & MIC INPUT", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
            }
            Row {
                IconButton(onClick = onRefreshDevices, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh microphones", tint = SlateSilver)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close audio menu", tint = TitaniumWhite)
                }
            }
        }

        if (!hasAudioPermission) {
            Button(
                onClick = onRequestAudioPermission,
                colors = ButtonDefaults.buttonColors(containerColor = TallyOrange, contentColor = TitaniumWhite),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Grant Microphone Permission for Audio")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DialSurface)
                .clickable(onClick = onToggleAudioCapture)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Record Audio Track in Video", style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                Text("48 kHz · 192 kbps AAC Camcorder Audio", style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            }
            Switch(
                checked = settings.audioCaptureEnabled,
                onCheckedChange = { onToggleAudioCapture() },
                colors = SwitchDefaults.colors(checkedThumbColor = TitaniumWhite, checkedTrackColor = LevelGreen),
            )
        }

        Text(text = "SELECT MICROPHONE DEVICE", style = MaterialTheme.typography.labelSmall, color = SlateSilver)

        audioDevices.forEach { dev ->
            val selected = settings.selectedAudioDeviceId == dev.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) LevelGreen.copy(alpha = 0.16f) else GlassHudFill)
                    .border(1.dp, if (selected) LevelGreen else HairlineStroke, RoundedCornerShape(10.dp))
                    .clickable {
                        onSelectAudioDevice(dev)
                        onDismiss()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(dev.name, style = MaterialTheme.typography.labelMedium, color = TitaniumWhite)
                    Text(dev.typeLabel, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
                }
                if (selected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = LevelGreen, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
