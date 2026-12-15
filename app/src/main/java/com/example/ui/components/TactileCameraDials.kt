package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShutterSpeed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.camera.ExposureMode
import com.example.camera.ManualCameraSettings
import com.example.camera.QuickControlSlot
import com.example.ui.theme.AmberRing
import com.example.ui.theme.ChassisSurface
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.DialElevated
import com.example.ui.theme.DialSurface
import com.example.ui.theme.DimTick
import com.example.ui.theme.GlassHudBorder
import com.example.ui.theme.GlassHudFill
import com.example.ui.theme.GlassHudSoft
import com.example.ui.theme.HairlineStroke
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Tactile horizontal precision ruler with transparent frosted glass background.
 */
@Composable
fun PrecisionRulerSlider(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    leftIcon: (@Composable () -> Unit)? = null,
    rightIcon: (@Composable () -> Unit)? = null,
    accentColor: Color = TallyOrange,
) {
    var current by remember(value) { mutableFloatStateOf(value.coerceIn(0f, 1f)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(GlassHudSoft)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                leftIcon?.invoke()
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateSilver,
                )
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = TitaniumWhite,
            )
            rightIcon?.invoke() ?: Spacer(modifier = Modifier.width(12.dp))
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount.x / (size.width.toFloat().coerceAtLeast(1f))
                        current = (current + delta).coerceIn(0f, 1f)
                        onValueChange(current)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(30.dp)) {
                val w = size.width
                val h = size.height
                val tickCount = 34
                val centerX = w * current

                for (i in 0..tickCount) {
                    val x = (i.toFloat() / tickCount) * w
                    val isMajor = i % 6 == 0
                    val tickH = if (isMajor) h * 0.56f else h * 0.30f
                    val dist = kotlin.math.abs(x - centerX) / w
                    val alpha = (1f - dist * 1.4f).coerceIn(0.28f, 1f)
                    drawLine(
                        color = if (isMajor) TitaniumWhite.copy(alpha = alpha) else SlateSilver.copy(alpha = alpha * 0.7f),
                        start = Offset(x, h),
                        end = Offset(x, h - tickH),
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                drawLine(
                    color = accentColor,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, h),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = accentColor,
                    radius = 3.8.dp.toPx(),
                    center = Offset(centerX, 4.dp.toPx()),
                )
            }
        }
    }
}

/**
 * Translucent Focus Ruler Bar with a CIRCULAR AF / MF toggle button.
 */
@Composable
fun FocusRulerBar(
    focusNormalized: Float,
    isManualFocus: Boolean,
    onFocusChange: (Float) -> Unit,
    onToggleAfMf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrecisionRulerSlider(
            title = if (isManualFocus) "MF DISTANCE" else "FOCUS",
            valueLabel = if (isManualFocus) {
                if (focusNormalized < 0.08f) "∞" else String.format("%.1fm", (1f - focusNormalized) * 4.5f + 0.1f)
            } else {
                "AUTO"
            },
            value = focusNormalized,
            onValueChange = onFocusChange,
            leftIcon = {
                Icon(
                    imageVector = Icons.Outlined.Landscape,
                    contentDescription = "Infinity focus",
                    tint = SlateSilver,
                    modifier = Modifier.size(14.dp),
                )
            },
            rightIcon = {
                Icon(
                    imageVector = Icons.Outlined.FilterVintage,
                    contentDescription = "Macro focus",
                    tint = SlateSilver,
                    modifier = Modifier.size(14.dp),
                )
            },
            accentColor = PeakingCyan,
            modifier = Modifier.weight(1f),
        )

        CircularAfMfButton(
            isManualFocus = isManualFocus,
            onClick = onToggleAfMf,
        )
    }
}

@Composable
fun CircularAfMfButton(
    isManualFocus: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(50.dp)
            .testTag("af_mf_circular_button")
            .clip(CircleShape)
            .background(if (isManualFocus) PeakingCyan.copy(alpha = 0.24f) else GlassHudFill)
            .border(
                width = 1.4.dp,
                color = if (isManualFocus) PeakingCyan else GlassHudBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isManualFocus) "MF" else "AF",
            style = MaterialTheme.typography.labelLarge,
            color = if (isManualFocus) PeakingCyan else TitaniumWhite,
        )
    }
}

/**
 * Unified Hold-to-Switch Control Hub:
 * Combines LLB, Color Grading (LUT), Shutter, AI Background Blur, and Face AF into ONE space.
 * Tap -> Triggers active control.
 * Press & Hold (~850ms) -> Opens sleek transparent switcher strip to switch controls.
 */
@Composable
fun UnifiedHoldControlHub(
    settings: ManualCameraSettings,
    isSwitcherExpanded: Boolean,
    onExpandSwitcher: (Boolean) -> Unit,
    onTapActive: () -> Unit,
    onSelectAndTriggerSlot: (QuickControlSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isHolding) {
        if (isHolding) {
            holdProgress = 0f
            val steps = 16
            val stepDelay = 50L // 16 * 50ms = 800ms (~1s hold)
            for (i in 1..steps) {
                delay(stepDelay)
                if (!isHolding) break
                holdProgress = i.toFloat() / steps.toFloat()
            }
            if (isHolding) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onExpandSwitcher(true)
                isHolding = false
                holdProgress = 0f
            }
        } else {
            holdProgress = 0f
        }
    }

    val activeSlot = settings.activeQuickSlot
    val slotIsActive = when (activeSlot) {
        QuickControlSlot.LLB -> settings.lowLightBoostEnabled
        QuickControlSlot.LUT -> settings.grading.profile.shortCode != "709"
        QuickControlSlot.SHUTTER -> settings.exposureMode == ExposureMode.MANUAL
        QuickControlSlot.AI_BLUR -> settings.aiBlurEnabled
        QuickControlSlot.FACE_AF -> settings.faceDetectionEnabled
    }
    val displayLabel = when (activeSlot) {
        QuickControlSlot.LUT -> settings.grading.profile.shortCode
        else -> activeSlot.shortLabel
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(50.dp)
                .testTag("unified_hold_control_hub")
                .clip(CircleShape)
                .background(if (slotIsActive) TallyOrange.copy(alpha = 0.22f) else GlassHudFill)
                .pointerInput(activeSlot, isSwitcherExpanded) {
                    detectTapGestures(
                        onPress = {
                            isHolding = true
                            val released = tryAwaitRelease()
                            val wasStillHolding = isHolding
                            isHolding = false
                            if (released && wasStillHolding && holdProgress < 0.9f) {
                                if (isSwitcherExpanded) {
                                    onExpandSwitcher(false)
                                } else {
                                    onTapActive()
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // Color wheel / ring border + hold progress arc
            Canvas(modifier = Modifier.size(48.dp)) {
                if (activeSlot == QuickControlSlot.LUT) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF3B30),
                                Color(0xFFFF9500),
                                Color(0xFF34C759),
                                Color(0xFF00C7BE),
                                Color(0xFF007AFF),
                                Color(0xFFAF52DE),
                                Color(0xFFFF3B30),
                            )
                        ),
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        color = if (slotIsActive) TallyOrange else GlassHudBorder,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
                if (holdProgress > 0f) {
                    drawArc(
                        color = TallyOrange,
                        startAngle = -90f,
                        sweepAngle = 360f * holdProgress,
                        useCenter = false,
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (slotIsActive) TallyOrange else TitaniumWhite,
                )
                Text(
                    text = "HOLD",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.72f),
                    color = SlateSilver,
                )
            }
        }
    }
}

@Composable
fun HoldControlSwitcherBar(
    settings: ManualCameraSettings,
    onSelectSlot: (QuickControlSlot) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(GlassHudFill)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(999.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickControlSlot.entries.forEach { slot ->
            val selected = settings.activeQuickSlot == slot
            val enabled = when (slot) {
                QuickControlSlot.LLB -> settings.lowLightBoostEnabled
                QuickControlSlot.LUT -> settings.grading.profile.shortCode != "709"
                QuickControlSlot.SHUTTER -> settings.exposureMode == ExposureMode.MANUAL
                QuickControlSlot.AI_BLUR -> settings.aiBlurEnabled
                QuickControlSlot.FACE_AF -> settings.faceDetectionEnabled
            }
            val icon = when (slot) {
                QuickControlSlot.LLB -> Icons.Rounded.NightlightRound
                QuickControlSlot.LUT -> Icons.Rounded.Palette
                QuickControlSlot.SHUTTER -> Icons.Rounded.ShutterSpeed
                QuickControlSlot.AI_BLUR -> Icons.Rounded.BlurOn
                QuickControlSlot.FACE_AF -> Icons.Rounded.Face
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        when {
                            selected -> TallyOrange.copy(alpha = 0.28f)
                            enabled -> PeakingCyan.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        1.dp,
                        when {
                            selected -> TallyOrange
                            enabled -> PeakingCyan.copy(alpha = 0.7f)
                            else -> GlassHudBorder
                        },
                        RoundedCornerShape(999.dp),
                    )
                    .clickable {
                        onSelectSlot(slot)
                        onDismiss()
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = slot.title,
                    tint = if (selected) TallyOrange else if (enabled) PeakingCyan else TitaniumWhite,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = slot.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) TallyOrange else TitaniumWhite,
                )
            }
        }
    }
}

@Composable
fun KnurledRotaryDial(
    valueText: String,
    subLabel: String,
    normalizedValue: Float,
    minLabel: String,
    maxLabel: String,
    onDragDelta: (Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 70.dp,
    accentColor: Color = TitaniumWhite,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(diameter)
                .clip(CircleShape)
                .background(GlassHudFill)
                .clickable(onClick = onClick)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragDelta((dragAmount.x - dragAmount.y) / 160f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(diameter)) {
                val r = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawArc(
                    color = GlassHudBorder,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = accentColor,
                    startAngle = 140f,
                    sweepAngle = 260f * normalizedValue.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
                val angleRad = Math.toRadians((140f + 260f * normalizedValue.coerceIn(0f, 1f)).toDouble())
                val dotR = r - 6.dp.toPx()
                val dx = cx + (dotR * cos(angleRad)).toFloat()
                val dy = cy + (dotR * sin(angleRad)).toFloat()
                drawCircle(color = accentColor, radius = 3.dp.toPx(), center = Offset(dx, dy))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = valueText, style = MaterialTheme.typography.labelLarge, color = TitaniumWhite)
                Text(text = subLabel, style = MaterialTheme.typography.labelSmall, color = SlateSilver)
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.width(diameter),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = minLabel, style = MaterialTheme.typography.labelSmall, color = DimTick)
            Text(text = maxLabel, style = MaterialTheme.typography.labelSmall, color = DimTick)
        }
    }
}

@Composable
fun ExposureModeSegmentedPill(
    selected: ExposureMode,
    onSelect: (ExposureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(GlassHudFill)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(999.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExposureMode.entries.forEach { mode ->
            val active = mode == selected
            Box(
                modifier = Modifier
                    .size(width = 26.dp, height = 26.dp)
                    .clip(CircleShape)
                    .background(if (active) TallyOrange.copy(alpha = 0.25f) else Color.Transparent)
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) TallyOrange else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(mode) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) TitaniumWhite else SlateSilver,
                )
            }
        }
    }
}

@Composable
fun CinemaShutterButton(
    isPhotoMode: Boolean,
    isRecording: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 66.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .testTag("shutter_record_button")
            .clip(CircleShape)
            .background(GlassHudFill)
            .border(
                width = 2.8.dp,
                color = if (isRecording) CinemaRed else TitaniumWhite.copy(alpha = 0.9f),
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isPhotoMode) {
            Box(
                modifier = Modifier
                    .size(size - 14.dp)
                    .clip(CircleShape)
                    .background(TitaniumWhite),
            )
        } else if (isRecording) {
            Box(
                modifier = Modifier
                    .size(size * 0.36f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(CinemaRed),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size * 0.44f)
                    .clip(CircleShape)
                    .background(CinemaRed),
            )
        }
    }
}

@Composable
fun BlackmagicDPadRecordCluster(
    isRecording: Boolean,
    isPaused: Boolean,
    isPhotoMode: Boolean,
    torchEnabled: Boolean,
    onRecordOrSnap: () -> Unit,
    onPauseResume: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleCleanHud: () -> Unit,
    onFlagClip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(120.dp)
            .clip(CircleShape)
            .background(GlassHudFill)
            .border(1.2.dp, GlassHudBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onPauseResume),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = "Pause or resume recording",
                tint = if (isRecording) TitaniumWhite else DimTick,
                modifier = Modifier.size(16.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleCleanHud),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = "Toggle clean display HUD",
                tint = SlateSilver,
                modifier = Modifier.size(15.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleTorch),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = "Toggle torch",
                tint = if (torchEnabled) AmberRing else SlateSilver,
                modifier = Modifier.size(16.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClick = onFlagClip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Flag,
                contentDescription = "Flag current moment",
                tint = if (isRecording) TallyOrange else SlateSilver,
                modifier = Modifier.size(15.dp),
            )
        }
        CinemaShutterButton(
            isPhotoMode = isPhotoMode,
            isRecording = isRecording,
            onClick = onRecordOrSnap,
            size = 56.dp,
        )
    }
}
