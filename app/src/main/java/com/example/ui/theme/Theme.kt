package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MiraDarkColorScheme = darkColorScheme(
    primary = LuminousCyan,
    onPrimary = ObsidianNight,
    primaryContainer = ElevatedGlass,
    onPrimaryContainer = LuminousCyan,
    secondary = RoseQuartz,
    onSecondary = ObsidianNight,
    secondaryContainer = Color(0xFF331B32),
    onSecondaryContainer = RoseQuartz,
    tertiary = VelvetViolet,
    onTertiary = ObsidianNight,
    tertiaryContainer = Color(0xFF281F47),
    onTertiaryContainer = VelvetViolet,
    background = ObsidianNight,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedGlass,
    onSurfaceVariant = TextSecondary,
    outline = SubtleBorder,
    error = ErrorCoral,
    onError = ObsidianNight
)

private val MiraLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    primaryContainer = SoftLavenderSurface,
    onPrimaryContainer = InkDeep,
    secondary = Color(0xFFD84284),
    onSecondary = Color.White,
    tertiary = Color(0xFF6B42D8),
    onTertiary = Color.White,
    background = CloudPorcelain,
    onBackground = InkDeep,
    surface = Color.White,
    onSurface = InkDeep,
    surfaceVariant = SoftLavenderSurface,
    onSurfaceVariant = Color(0xFF4F486E),
    outline = Color(0xFFD4CEF0),
    error = Color(0xFFD13452),
    onError = Color.White
)

val MiraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun MiraTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MiraDarkColorScheme else MiraLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MiraTypography,
        shapes = MiraShapes,
        content = content
    )
}
