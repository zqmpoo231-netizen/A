package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sin

@Composable
fun RealisticStageView(
    config: MiraConfig,
    currentPose: AvatarPose,
    currentExpression: AvatarExpression,
    isSpeaking: Boolean,
    speechIntensity: Float,
    isGeneratingLook: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = config.selectedLanguage == MiraLanguage.HINDI

    val imageKey = "${config.selectedCharacterId}|${config.activeRealisticImagePath}|${config.customPhotoPath}"
    var portraitBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(imageKey) {
        val loaded = withContext(Dispatchers.IO) {
            val activePath = config.activeRealisticImagePath
            val customPath = config.customPhotoPath
            val fromFile = when {
                activePath.isNotBlank() && File(activePath).exists() ->
                    BitmapFactory.decodeFile(activePath)
                config.selectedCharacterId == "realistic_custom" && customPath.isNotBlank() && File(customPath).exists() ->
                    BitmapFactory.decodeFile(customPath)
                else -> null
            }
            val bmp = fromFile ?: run {
                val resId = if (config.selectedCharacterId == "realistic_saree") {
                    R.drawable.img_mira_realistic_saree_1797266923090
                } else {
                    R.drawable.img_mira_realistic_default_1797266921415
                }
                BitmapFactory.decodeResource(context.resources, resId)
            }
            bmp?.asImageBitmap()
        }
        if (loaded != null) {
            portraitBitmap = loaded
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "realistic_life")
    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath_phase"
    )
    val motionPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "motion_phase"
    )
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    val haloStrength by animateFloatAsState(
        targetValue = if (isSpeaking) (0.45f + speechIntensity * 0.55f).coerceIn(0.4f, 1f) else 0.16f,
        animationSpec = tween(220),
        label = "halo_strength"
    )

    val motionFactor = if (reduceMotion) 0.25f else 1f
    val breathVal = sin(breathPhase.toDouble()).toFloat()
    val fastVal = sin(motionPhase.toDouble()).toFloat()

    val baseScale = when (currentPose) {
        AvatarPose.SIT -> 1.03f
        AvatarPose.LIE -> 0.96f
        AvatarPose.SHY -> 1.015f
        else -> 1.0f
    } + (breathVal * 0.012f * motionFactor) + (if (isSpeaking) speechIntensity * 0.018f else 0f)

    val offsetY = when (currentPose) {
        AvatarPose.DANCE -> kotlin.math.abs(fastVal) * -14f * motionFactor
        AvatarPose.RUN -> kotlin.math.abs(fastVal) * -22f * motionFactor
        AvatarPose.JUMP -> kotlin.math.abs(fastVal) * -42f * motionFactor
        AvatarPose.WALK -> kotlin.math.abs(fastVal) * -9f * motionFactor
        AvatarPose.CLAP -> kotlin.math.abs(fastVal) * -8f * motionFactor
        AvatarPose.SIT -> 32f
        AvatarPose.LIE -> 46f
        else -> breathVal * -4f * motionFactor
    }

    val offsetX = when (currentPose) {
        AvatarPose.DANCE -> fastVal * 14f * motionFactor
        AvatarPose.WALK -> fastVal * 8f * motionFactor
        AvatarPose.RUN -> fastVal * 16f * motionFactor
        else -> sin((breathPhase * 0.5f).toDouble()).toFloat() * 3f * motionFactor
    }

    val tiltZ = when (currentPose) {
        AvatarPose.DANCE -> fastVal * 3.2f * motionFactor
        AvatarPose.WAVE -> -3.5f + fastVal * 2.2f * motionFactor
        AvatarPose.SHY -> 4.2f
        AvatarPose.THINK -> -3.2f
        AvatarPose.LIE -> -14f
        else -> (if (isSpeaking) fastVal * 1.1f * speechIntensity else breathVal * 0.6f) * motionFactor
    }

    val rotY = if (currentPose == AvatarPose.SPIN && !reduceMotion) spinAngle else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        // Voice-reactive aura halo behind portrait (matches LIA glowing depth)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.40f)
            val radius = size.minDimension * (0.62f + if (isSpeaking) speechIntensity * 0.14f else 0f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LiaViolet.copy(alpha = 0.42f * haloStrength),
                        RoseQuartz.copy(alpha = 0.22f * haloStrength),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
        }

        // Photorealistic Portrait Layer with living micro-motion & crossfade on outfit changes
        AnimatedContent(
            targetState = portraitBitmap,
            transitionSpec = { fadeIn(tween(550)) togetherWith fadeOut(tween(450)) },
            label = "portrait_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "${config.assistantName} portrait",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = baseScale
                            scaleY = baseScale
                            translationX = offsetX
                            translationY = offsetY
                            rotationZ = tiltZ
                            rotationY = rotY
                            cameraDistance = 12f * density
                        }
                )
            }
        }

        // Subtle emotion tint wash when happy/shy/moody
        if (currentExpression == AvatarExpression.SHY || currentPose == AvatarPose.SHY) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RoseQuartz.copy(alpha = 0.08f))
            )
        }

        // Seamless edge & bottom fade into ObsidianNight (#0B091A) like LIA AI
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ObsidianNight.copy(alpha = 0.55f),
                        0.16f to Color.Transparent,
                        0.56f to Color.Transparent,
                        0.76f to ObsidianNight.copy(alpha = 0.72f),
                        0.92f to ObsidianNight.copy(alpha = 0.96f),
                        1.0f to ObsidianNight
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to ObsidianNight.copy(alpha = 0.65f),
                        0.12f to Color.Transparent,
                        0.88f to Color.Transparent,
                        1.0f to ObsidianNight.copy(alpha = 0.65f)
                    )
                )
        )

        // Generating new outfit/look indicator pill
        AnimatedVisibility(
            visible = isGeneratingLook,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 96.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MidnightSurface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, LiaGlowViolet.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = LiaGlowViolet,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = if (isHindi) "नया लुक तैयार हो रहा है..." else "নতুন লুক তৈরি হচ্ছে...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}
