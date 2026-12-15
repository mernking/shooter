package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ShooterColorScheme = darkColorScheme(
    primary = TallyOrange,
    onPrimary = TitaniumWhite,
    primaryContainer = DialElevated,
    onPrimaryContainer = TallyOrange,
    secondary = AmberRing,
    onSecondary = ObsidianBlack,
    secondaryContainer = DialSurface,
    onSecondaryContainer = TitaniumWhite,
    tertiary = PeakingCyan,
    onTertiary = ObsidianBlack,
    error = CinemaRed,
    onError = TitaniumWhite,
    background = ObsidianBlack,
    onBackground = TitaniumWhite,
    surface = ChassisSurface,
    onSurface = TitaniumWhite,
    surfaceVariant = DialSurface,
    onSurfaceVariant = SlateSilver,
    outline = HairlineStroke,
    outlineVariant = DimTick,
)

private val ShooterShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ShooterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShooterColorScheme,
        typography = ShooterTypography,
        shapes = ShooterShapes,
        content = content,
    )
}
