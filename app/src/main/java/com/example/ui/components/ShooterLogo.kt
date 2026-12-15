package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassHudBorder
import com.example.ui.theme.GlassHudFill
import com.example.ui.theme.TallyOrange
import com.example.ui.theme.TitaniumWhite

@Composable
fun ShooterLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    isRecording: Boolean = false,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, GlassHudBorder, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.shooter_official_icon),
            contentDescription = "Shooter camera emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        if (isRecording) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = CinemaRed,
                    radius = this.size.minDimension * 0.12f,
                    center = Offset(this.size.width * 0.18f, this.size.height * 0.45f),
                )
            }
        }
    }
}

@Composable
fun ShooterBrandBadge(
    modifier: Modifier = Modifier,
    isRecording: Boolean = false,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .clip(RoundedCornerShape(999.dp))
            .background(GlassHudFill)
            .border(1.dp, GlassHudBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShooterLogoMark(
            size = if (compact) 20.dp else 24.dp,
            isRecording = isRecording,
        )
        Text(
            text = "SHOOTER",
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            color = TitaniumWhite,
        )
        if (!compact) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (isRecording) CinemaRed else TallyOrange),
            )
        }
    }
}
