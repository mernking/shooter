package com.example.ui.components

import android.view.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.camera.AspectRatioFrame
import com.example.camera.DeviceTelemetry
import com.example.camera.ManualCameraSettings
import com.example.ui.theme.AmberRing
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.DimTick
import com.example.ui.theme.GlassHudBorder
import com.example.ui.theme.GlassHudFill
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.PeakingCyan
import com.example.ui.theme.SlateSilver
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite
import kotlin.math.abs

@Composable
fun ProViewfinderOverlays(
    settings: ManualCameraSettings,
    telemetry: DeviceTelemetry,
    focusReticleNormalized: Pair<Float, Float>?,
    isPortraitHoldYoutube: Boolean,
    displayRotation: Int = Surface.ROTATION_0,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val showAspectMatte = isPortraitHoldYoutube || settings.aspectFrame != AspectRatioFrame.RATIO_FULL
            var frameLeft = 0f
            var frameTop = 0f
            var frameWidth = w
            var frameHeight = h

            if (showAspectMatte) {
                val targetAspect = if (isPortraitHoldYoutube && settings.aspectFrame == AspectRatioFrame.RATIO_FULL) {
                    16f / 9f
                } else {
                    settings.effectiveAspectRatioFloat()
                }
                val currentAspect = w / h.coerceAtLeast(1f)
                if (abs(currentAspect - targetAspect) > 0.05f) {
                    if (currentAspect < targetAspect) {
                        frameWidth = w
                        frameHeight = w / targetAspect
                        frameTop = (h - frameHeight) / 2f
                    } else {
                        frameHeight = h
                        frameWidth = h * targetAspect
                        frameLeft = (w - frameWidth) / 2f
                    }
                    val matteColor = Color.Black.copy(alpha = 0.42f)
                    if (frameTop > 0f) {
                        drawRect(matteColor, Offset.Zero, Size(w, frameTop))
                        drawRect(matteColor, Offset(0f, frameTop + frameHeight), Size(w, h - (frameTop + frameHeight)))
                    }
                    if (frameLeft > 0f) {
                        drawRect(matteColor, Offset.Zero, Size(frameLeft, h))
                        drawRect(matteColor, Offset(frameLeft + frameWidth, 0f), Size(w - (frameLeft + frameWidth), h))
                    }
                    drawRect(
                        color = if (isPortraitHoldYoutube) TallyOrange.copy(alpha = 0.72f) else TitaniumWhite.copy(alpha = 0.42f),
                        topLeft = Offset(frameLeft, frameTop),
                        size = Size(frameWidth, frameHeight),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                }
            }

            if (!settings.cleanHudMode) {
                // Rule-of-thirds grid
                if (settings.gridOverlayEnabled) {
                    val gridColor = TitaniumWhite.copy(alpha = 0.18f)
                    val strokeW = 0.7.dp.toPx()
                    for (i in 1..2) {
                        val x = frameLeft + frameWidth * (i / 3f)
                        drawLine(gridColor, Offset(x, frameTop), Offset(x, frameTop + frameHeight), strokeW)
                        val y = frameTop + frameHeight * (i / 3f)
                        drawLine(gridColor, Offset(frameLeft, y), Offset(frameLeft + frameWidth, y), strokeW)
                    }
                }

                // Artificial Horizon Spirit Level (Center, display-rotation compensated)
                val cx = frameLeft + frameWidth / 2f
                val cy = frameTop + frameHeight / 2f
                val rollOffset = when (displayRotation) {
                    Surface.ROTATION_90 -> -90f
                    Surface.ROTATION_270 -> 90f
                    Surface.ROTATION_180 -> 180f
                    else -> 0f
                }
                val adjustedRoll = ((telemetry.rollDegrees + rollOffset + 540f) % 360f) - 180f
                val isLevel = abs(adjustedRoll) < 1.5f
                val levelColor = if (isLevel) LevelGreen.copy(alpha = 0.8f) else TitaniumWhite.copy(alpha = 0.45f)
                val barHalf = 40.dp.toPx()

                rotate(degrees = adjustedRoll.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
                    drawLine(
                        color = levelColor,
                        start = Offset(cx - barHalf, cy),
                        end = Offset(cx - 10.dp.toPx(), cy),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = levelColor,
                        start = Offset(cx + 10.dp.toPx(), cy),
                        end = Offset(cx + barHalf, cy),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = levelColor,
                        radius = 9.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                }

                // AI Face Detection Corner Brackets
                if (settings.faceDetectionEnabled) {
                    val faceColor = PeakingCyan.copy(alpha = 0.9f)
                    val fStroke = 2.dp.toPx()
                    telemetry.detectedFaces.forEach { face ->
                        val fl = face.left * w
                        val ft = face.top * h
                        val fr = face.right * w
                        val fb = face.bottom * h
                        val corner = ((fr - fl) * 0.22f).coerceIn(10.dp.toPx(), 24.dp.toPx())
                        // Top-left
                        drawLine(faceColor, Offset(fl, ft), Offset(fl + corner, ft), fStroke)
                        drawLine(faceColor, Offset(fl, ft), Offset(fl, ft + corner), fStroke)
                        // Top-right
                        drawLine(faceColor, Offset(fr - corner, ft), Offset(fr, ft), fStroke)
                        drawLine(faceColor, Offset(fr, ft), Offset(fr, ft + corner), fStroke)
                        // Bottom-left
                        drawLine(faceColor, Offset(fl, fb), Offset(fl + corner, fb), fStroke)
                        drawLine(faceColor, Offset(fl, fb - corner), Offset(fl, fb), fStroke)
                        // Bottom-right
                        drawLine(faceColor, Offset(fr - corner, fb), Offset(fr, fb), fStroke)
                        drawLine(faceColor, Offset(fr, fb - corner), Offset(fr, fb), fStroke)
                    }
                }

                // Tap-to-Focus Reticle Brackets
                if (focusReticleNormalized != null) {
                    val rx = focusReticleNormalized.first * w
                    val ry = focusReticleNormalized.second * h
                    val boxHalf = 24.dp.toPx()
                    val corner = 8.dp.toPx()
                    val retColor = if (settings.focusMode.shortLabel == "MF") PeakingCyan else AmberRing
                    val retStroke = 1.8.dp.toPx()
                    drawLine(retColor, Offset(rx - boxHalf, ry - boxHalf), Offset(rx - boxHalf + corner, ry - boxHalf), retStroke)
                    drawLine(retColor, Offset(rx - boxHalf, ry - boxHalf), Offset(rx - boxHalf, ry - boxHalf + corner), retStroke)
                    drawLine(retColor, Offset(rx + boxHalf - corner, ry - boxHalf), Offset(rx + boxHalf, ry - boxHalf), retStroke)
                    drawLine(retColor, Offset(rx + boxHalf, ry - boxHalf), Offset(rx + boxHalf, ry - boxHalf + corner), retStroke)
                    drawLine(retColor, Offset(rx - boxHalf, ry + boxHalf), Offset(rx - boxHalf + corner, ry + boxHalf), retStroke)
                    drawLine(retColor, Offset(rx - boxHalf, ry + boxHalf - corner), Offset(rx - boxHalf, ry + boxHalf), retStroke)
                    drawLine(retColor, Offset(rx + boxHalf - corner, ry + boxHalf), Offset(rx + boxHalf, ry + boxHalf), retStroke)
                    drawLine(retColor, Offset(rx + boxHalf, ry + boxHalf - corner), Offset(rx + boxHalf, ry + boxHalf), retStroke)
                    drawCircle(retColor, radius = 2.5.dp.toPx(), center = Offset(rx, ry))
                }
            }
        }

        // Portrait-Hold 16:9 YouTube Guide Pill
        AnimatedVisibility(
            visible = isPortraitHoldYoutube && !settings.cleanHudMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(GlassHudFill)
                    .border(1.dp, TallyOrange.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(TallyOrange))
                Text(
                    text = "16:9 YOUTUBE HOLD",
                    style = MaterialTheme.typography.labelSmall,
                    color = TitaniumWhite,
                )
            }
        }

        // Active Scopes & AI Pills
        if (!settings.cleanHudMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (settings.aiBlurEnabled) {
                    val badgeText = telemetry.bokehMode.badge.ifBlank { "AI BOKEH..." }
                    val badgeAccent = when (telemetry.bokehMode) {
                        com.example.camera.BokehActiveMode.AI_PERSON -> PeakingCyan
                        com.example.camera.BokehActiveMode.OPTICAL_DOF -> AmberRing
                        else -> TallyOrange
                    }
                    ScopeChip(text = badgeText, accent = badgeAccent)
                }
                if (settings.faceDetectionEnabled && telemetry.detectedFaces.isNotEmpty()) {
                    ScopeChip(text = "FACE ${telemetry.detectedFaces.size}", accent = PeakingCyan)
                }
                if (settings.focusPeakingEnabled) {
                    ScopeChip(text = "PK ${(telemetry.sharpnessScore * 100).toInt()}%", accent = PeakingCyan)
                }
                if (settings.zebraEnabled && telemetry.clippedHighlightPercent > 2.5f) {
                    ScopeChip(text = "CLIP ${telemetry.clippedHighlightPercent.toInt()}%", accent = CinemaRed)
                }
                if (telemetry.lowLightBoostActive || settings.lowLightBoostEnabled) {
                    ScopeChip(text = "LLB DARK", accent = AmberRing)
                }
            }
        }
    }
}

@Composable
private fun ScopeChip(text: String, accent: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(GlassHudFill)
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun LiveHistogramWidget(
    bins: List<Float>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(96.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(GlassHudFill)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(8.dp))
            .padding(4.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (bins.isEmpty()) return@Canvas
            val w = size.width
            val h = size.height
            val step = w / bins.size.toFloat()

            val fillPath = Path().apply {
                moveTo(0f, h)
                bins.forEachIndexed { idx, value ->
                    val x = idx * step + step * 0.5f
                    val y = h - (value.coerceIn(0f, 1f) * h)
                    lineTo(x, y)
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                path = fillPath,
                color = TitaniumWhite.copy(alpha = 0.55f),
            )
            drawLine(
                color = TallyOrange.copy(alpha = 0.7f),
                start = Offset(w - 2.dp.toPx(), 0f),
                end = Offset(w - 2.dp.toPx(), h),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

@Composable
fun DualAudioVuMeters(
    ch1: Float,
    ch2: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        VuChannelRow(channelLabel = "1", level = ch1)
        VuChannelRow(channelLabel = "2", level = ch2)
    }
}

@Composable
private fun VuChannelRow(channelLabel: String, level: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val segments = 10
        val activeCount = (level.coerceIn(0f, 1f) * segments).toInt()
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0 until segments) {
                val active = i < activeCount
                val segColor = when {
                    !active -> DimTick.copy(alpha = 0.4f)
                    i >= 8 -> CinemaRed
                    i >= 6 -> AmberRing
                    else -> LevelGreen
                }
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(segColor),
                )
            }
        }
        Text(
            text = channelLabel,
            style = MaterialTheme.typography.labelSmall,
            color = SlateSilver,
            modifier = Modifier
                .border(0.8.dp, DimTick, RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp, vertical = 0.5.dp),
        )
    }
}
