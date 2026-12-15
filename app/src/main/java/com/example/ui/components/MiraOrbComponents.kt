package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
 * Large, ultra-smooth multi-color LIA-style Hero Aurora Orb shown center-stage when no MP4 video is active.
 * Blooms, shifts colors, and pulses fluidly as Mira speaks and listens.
 */
@Composable
fun HeroAuroraOrb(
    orbStyle: MiraOrbStyle,
    isActive: Boolean,
    isSpeaking: Boolean,
    isMuted: Boolean,
    voiceLevel: Float,
    reduceMotion: Boolean,
    size: Dp = 246.dp,
    tag: String = "hero_aurora_orb",
    onClick: () -> Unit
) {
    val (c1, c2, c3) = orbPalette(orbStyle)
    val transition = rememberInfiniteTransition(label = "heroAuroraTransition")

    val spinDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isSpeaking) 4200 else if (isActive) 6500 else 11000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraSpin"
    )
    val counterSpinDeg by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraCounterSpin"
    )
    val breath by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auroraBreath"
    )
    val colorShift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraColorShift"
    )

    val reactiveLevel by animateFloatAsState(
        targetValue = when {
            isMuted -> 0f
            isSpeaking -> voiceLevel.coerceIn(0.32f, 1.0f)
            isActive -> voiceLevel.coerceIn(0.08f, 0.75f)
            else -> 0.05f
        },
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "reactiveLevel"
    )

    val scaleFactor = if (reduceMotion) {
        1f
    } else if (isActive) {
        1f + reactiveLevel * 0.16f + (breath - 1f) * 0.35f
    } else {
        breath
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(size + 76.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseR = size.toPx() / 2f
            val activeR = baseR * scaleFactor

            val shiftSin = if (reduceMotion) 0.5f else (sin(colorShift) + 1f) * 0.5f
            val shiftCos = if (reduceMotion) 0.5f else (cos(colorShift) + 1f) * 0.5f

            val auroraPink = RoseQuartz
            val auroraCyan = LuminousCyan
            val auroraViolet = c1
            val auroraGold = WarmGold

            // 1. Deep multi-color ambient bloom behind the sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auroraViolet.copy(alpha = 0.42f + reactiveLevel * 0.32f),
                        auroraPink.copy(alpha = 0.24f + reactiveLevel * 0.20f),
                        auroraCyan.copy(alpha = 0.12f + reactiveLevel * 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = activeR * 1.55f
                ),
                center = center,
                radius = activeR * 1.55f
            )

            // 2. Fluid orbiting aurora rings (voice-reactive)
            val angle1 = if (reduceMotion) 0f else spinDeg
            val angle2 = if (reduceMotion) 45f else counterSpinDeg

            rotate(degrees = angle1, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            auroraCyan.copy(alpha = 0.85f),
                            auroraViolet.copy(alpha = 0.90f),
                            auroraPink.copy(alpha = 0.92f),
                            auroraGold.copy(alpha = 0.78f),
                            auroraCyan.copy(alpha = 0.85f)
                        ),
                        center = center
                    ),
                    radius = activeR * 1.07f,
                    center = center,
                    style = Stroke(width = (3.5f + reactiveLevel * 5f).dp.toPx())
                )
            }

            rotate(degrees = angle2, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            auroraPink.copy(alpha = 0.55f),
                            Color.Transparent,
                            auroraCyan.copy(alpha = 0.65f),
                            Color.Transparent,
                            auroraPink.copy(alpha = 0.55f)
                        ),
                        center = center
                    ),
                    radius = activeR * (1.16f + reactiveLevel * 0.08f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // 3. Glowing core plasma sphere with shifting multi-color lobes
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF28194E),
                        Color(0xFF170F33),
                        MidnightSurface
                    ),
                    center = center,
                    radius = activeR
                ),
                center = center,
                radius = activeR
            )

            // Shifting luminous plasma blob 1 (Rose / Gold)
            val blob1Center = Offset(
                center.x + (shiftSin - 0.5f) * activeR * 0.55f,
                center.y - (shiftCos - 0.5f) * activeR * 0.48f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auroraPink.copy(alpha = if (isSpeaking) 0.78f else 0.48f),
                        auroraGold.copy(alpha = if (isSpeaking) 0.36f else 0.16f),
                        Color.Transparent
                    ),
                    center = blob1Center,
                    radius = activeR * 0.88f
                ),
                center = center,
                radius = activeR * 0.96f
            )

            // Shifting luminous plasma blob 2 (Cyan / Violet)
            val blob2Center = Offset(
                center.x - (shiftCos - 0.5f) * activeR * 0.58f,
                center.y + (shiftSin - 0.5f) * activeR * 0.52f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auroraCyan.copy(alpha = if (isSpeaking) 0.74f else 0.44f),
                        c2.copy(alpha = 0.42f),
                        Color.Transparent
                    ),
                    center = blob2Center,
                    radius = activeR * 0.90f
                ),
                center = center,
                radius = activeR * 0.96f
            )

            // Soft center highlight pearl
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c3.copy(alpha = if (isSpeaking) 0.65f else 0.32f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - activeR * 0.22f, center.y - activeR * 0.24f),
                    radius = activeR * 0.65f
                ),
                center = center,
                radius = activeR * 0.94f
            )
        }

        // Subtle center icon indicator (mic / waveform / muted)
        if (isMuted || isActive) {
            Icon(
                imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.GraphicEq,
                contentDescription = if (isMuted) "Mic muted" else "Mira live voice",
                tint = if (isMuted) WarmGold else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(48.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Tap orb to talk to Mira",
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

/**
 * Compact LIA-style glowing circular Call / Mic Orb used beneath the MP4 companion video.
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
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.28f))
        )
    }
}
