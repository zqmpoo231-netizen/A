package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.MiraOrbStyle
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.WarmGold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun orbPalette(style: MiraOrbStyle): Triple<Color, Color, Color> = when (style) {
    MiraOrbStyle.CLASSIC -> Triple(LiaViolet, LiaGlowViolet, Color(0xFFE0B0FF))
    MiraOrbStyle.ROSE_GLOW -> Triple(RoseQuartz, LiaGlowViolet, WarmGold)
    MiraOrbStyle.CYBER_MINT -> Triple(LuminousCyan, LiaViolet, Color(0xFF7CFFE0))
}

/**
 * LIA-style glowing circular Call / Mic Orb with subtle animated ring & audio pulse.
 */
@Composable
fun GlowingMicOrb(
    orbStyle: MiraOrbStyle,
    isActive: Boolean,
    isSpeaking: Boolean,
    isMuted: Boolean,
    voiceLevel: Float,
    reduceMotion: Boolean,
    size: Dp = 84.dp,
    tag: String = "home_call_orb",
    onClick: () -> Unit
) {
    val (c1, c2, c3) = orbPalette(orbStyle)
    val transition = rememberInfiniteTransition(label = "micOrbTransition")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 1800 else 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbPhase"
    )
    val breath by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreath"
    )

    val dynamicScale = when {
        reduceMotion -> 1f
        isActive -> (1f + voiceLevel * 0.14f).coerceIn(0.98f, 1.16f)
        else -> breath
    }

    Box(
        modifier = Modifier
            .size(size + 30.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = (size.toPx() / 2f)

            // Outer soft glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isSpeaking) c2 else c1).copy(alpha = if (isActive) 0.42f else 0.24f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.48f
                ),
                center = center,
                radius = baseRadius * 1.48f
            )

            // Rotating glowing rim
            val angle = if (reduceMotion) 0f else phase
            val rimStart = Offset(
                center.x + cos(angle) * baseRadius,
                center.y + sin(angle) * baseRadius
            )
            val rimEnd = Offset(
                center.x - cos(angle) * baseRadius,
                center.y - sin(angle) * baseRadius
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(c1, c2, c3, c1),
                    start = rimStart,
                    end = rimEnd
                ),
                radius = baseRadius * dynamicScale,
                center = center,
                style = Stroke(width = if (isActive) 4.dp.toPx() else 2.5.dp.toPx())
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .scale(if (reduceMotion) 1f else if (isActive) 1f + voiceLevel * 0.06f else 1f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            if (isActive) c1.copy(alpha = 0.48f) else Color(0xFF1F1742),
                            MidnightSurface.copy(alpha = 0.96f)
                        )
                    )
                )
                .border(1.dp, c2.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    isMuted -> Icons.Rounded.MicOff
                    isActive -> Icons.Rounded.GraphicEq
                    else -> Icons.Rounded.Mic
                },
                contentDescription = if (isActive) "Live call active" else "Tap to start live call",
                tint = if (isMuted) Color(0xFFFFBE55) else Color.White,
                modifier = Modifier.size(size * 0.4f)
            )
        }
    }
}

/**
 * Center raised glowing sphere for the bottom navigation bar (LIA style).
 */
@Composable
fun NavCenterOrbButton(
    orbStyle: MiraOrbStyle,
    isActive: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (c1, c2, c3) = orbPalette(orbStyle)
    val transition = rememberInfiniteTransition(label = "navOrb")
    val pulse by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "navPulse"
    )

    Box(
        modifier = modifier
            .size(62.dp)
            .scale(if (reduceMotion) 1f else if (isActive) pulse else 1f)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(c3, c2, c1, Color(0xFF281859)),
                    center = Offset(24f, 24f),
                    radius = 95f
                )
            )
            .border(
                width = 2.dp,
                color = if (isActive) WarmGold else c2.copy(alpha = 0.85f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .testTag("nav_center_orb"),
        contentAlignment = Alignment.Center
    ) {
        // Inner specular highlight sphere like LIA's glowing purple orb
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.28f))
        )
    }
}
