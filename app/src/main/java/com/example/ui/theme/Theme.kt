package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.MiraThemeStyle

private fun darkSchemeFor(style: MiraThemeStyle) = when (style) {
    MiraThemeStyle.DARK -> darkColorScheme(
        primary = LiaViolet,
        onPrimary = Color.White,
        primaryContainer = ElevatedGlass,
        onPrimaryContainer = LiaGlowViolet,
        secondary = RoseQuartz,
        onSecondary = ObsidianNight,
        secondaryContainer = Color(0xFF331B32),
        onSecondaryContainer = RoseQuartz,
        tertiary = LuminousCyan,
        onTertiary = ObsidianNight,
        tertiaryContainer = Color(0xFF1A2942),
        onTertiaryContainer = LuminousCyan,
        background = ObsidianNight,
        onBackground = TextPrimary,
        surface = MidnightSurface,
        onSurface = TextPrimary,
        surfaceVariant = ElevatedGlass,
        onSurfaceVariant = TextSecondary,
        outline = SubtleBorder,
        error = ErrorCoral,
        onError = Color.White
    )

    MiraThemeStyle.MIDNIGHT_ROSE -> darkColorScheme(
        primary = RoseQuartz,
        onPrimary = ObsidianNight,
        primaryContainer = Color(0xFF33182E),
        onPrimaryContainer = RoseQuartz,
        secondary = LiaGlowViolet,
        onSecondary = ObsidianNight,
        secondaryContainer = Color(0xFF2B173D),
        onSecondaryContainer = LiaGlowViolet,
        tertiary = LuminousCyan,
        onTertiary = ObsidianNight,
        background = MidnightRoseBg,
        onBackground = TextPrimary,
        surface = MidnightRoseSurface,
        onSurface = TextPrimary,
        surfaceVariant = Color(0xFF2D1936),
        onSurfaceVariant = TextSecondary,
        outline = Color(0xFF47284F),
        error = ErrorCoral,
        onError = Color.White
    )

    MiraThemeStyle.DEEP_VIOLET -> darkColorScheme(
        primary = LiaGlowViolet,
        onPrimary = ObsidianNight,
        primaryContainer = Color(0xFF271B57),
        onPrimaryContainer = LiaGlowViolet,
        secondary = LuminousCyan,
        onSecondary = ObsidianNight,
        tertiary = RoseQuartz,
        onTertiary = ObsidianNight,
        background = DeepVioletBg,
        onBackground = TextPrimary,
        surface = DeepVioletSurface,
        onSurface = TextPrimary,
        surfaceVariant = Color(0xFF23194D),
        onSurfaceVariant = TextSecondary,
        outline = Color(0xFF3A2D70),
        error = ErrorCoral,
        onError = Color.White
    )
}

val MiraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun MiraTheme(
    themeStyle: MiraThemeStyle = MiraThemeStyle.DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = darkSchemeFor(themeStyle)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MiraTypography,
        shapes = MiraShapes,
        content = content
    )
}
