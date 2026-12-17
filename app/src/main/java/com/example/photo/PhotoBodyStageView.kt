package com.example.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.ImportedPhotoAsset
import com.example.data.PhotoRigData
import com.example.ui.theme.ObsidianNight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val MESH_COLS = 40
private const val MESH_ROWS = 56
private const val VERTEX_COUNT = (MESH_COLS + 1) * (MESH_ROWS + 1)

/**
 * Pure Pixel-Deformation Photo Companion Stage.
 *
 * CRITICAL GUARANTEE:
 * - Never paints separate eyes, mouths, or cartoon overlays on top of the photo.
 * - Uses hardware-accelerated Canvas.drawBitmapMesh to deform ONLY the photo's real pixels
 *   anchored strictly to verified photo coordinates (`PhotoRigData`):
 *     1) Lip-sync moves ONLY the photo's real lips & chin (upper clamp below nose).
 *     2) Eye blinking gently lowers ONLY the photo's own upper eyelids & eyelashes.
 *     3) Breathing, subtle head tilt, body sway, and gentle limb drift bring the whole photo alive.
 *     4) If `hasFace == false`, never guesses facial points—animates only gentle breathing & sway.
 */
@Composable
fun PhotoBodyStageView(
    photoAsset: ImportedPhotoAsset?,
    photoFile: File?,
    isSpeaking: Boolean,
    isListening: Boolean,
    speechIntensity: Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    var displayedAsset by remember { mutableStateOf<ImportedPhotoAsset?>(null) }
    var displayedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var outgoingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var outgoingAsset by remember { mutableStateOf<ImportedPhotoAsset?>(null) }
    var transitionTrigger by remember { mutableStateOf(0) }

    LaunchedEffect(photoAsset?.id, photoFile?.absolutePath, photoAsset?.rig) {
        if (photoAsset == null || photoFile == null || !photoFile.exists()) {
            displayedBitmap = null
            displayedAsset = null
            return@LaunchedEffect
        }
        if (displayedAsset?.id == photoAsset.id && displayedBitmap != null) {
            displayedAsset = photoAsset
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) { decodeStageBitmap(photoFile) }
        if (decoded != null) {
            outgoingBitmap = displayedBitmap
            outgoingAsset = displayedAsset
            displayedBitmap = decoded
            displayedAsset = photoAsset
            transitionTrigger++
        }
    }

    var fadeInTarget by remember(transitionTrigger) { mutableFloatStateOf(if (outgoingBitmap != null) 0f else 1f) }
    LaunchedEffect(transitionTrigger) {
        fadeInTarget = 1f
    }
    val crossfadeAlpha by animateFloatAsState(
        targetValue = fadeInTarget,
        animationSpec = tween(durationMillis = 520),
        label = "photo_crossfade"
    )

    // Real-time organic animation clock (~60fps) without restarting coroutine on every audio RMS tick
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val latestIsSpeaking by rememberUpdatedState(isSpeaking)
    val latestSpeechIntensity by rememberUpdatedState(speechIntensity)
    var animTimeSec by remember { mutableFloatStateOf(0f) }
    var smoothedSpeechOpen by remember { mutableFloatStateOf(0f) }
    var blinkAmount by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNs = 0L
        var nextBlinkAt = 2.6f
        while (isActive) {
            withFrameNanos { frameNs ->
                if (lastNs == 0L) lastNs = frameNs
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = frameNs
                animTimeSec += dt

                // Natural syllabic speech modulation on top of live audio intensity
                val targetSpeech = if (latestIsSpeaking) {
                    val syllable = 0.56f +
                        0.26f * sin(animTimeSec * 13.8f) +
                        0.18f * sin(animTimeSec * 22.4f + 0.9f)
                    val base = latestSpeechIntensity.coerceIn(0.28f, 1.0f)
                    (base * syllable).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val lerpRate = if (targetSpeech > smoothedSpeechOpen) 18f else 12f
                smoothedSpeechOpen += (targetSpeech - smoothedSpeechOpen) * (dt * lerpRate).coerceIn(0f, 1f)

                // Realistic natural eye blink cycle (crisp close + gentle open)
                if (!latestReduceMotion && animTimeSec >= nextBlinkAt) {
                    val elapsed = animTimeSec - nextBlinkAt
                    val blinkDur = 0.24f
                    if (elapsed <= blinkDur) {
                        val p = elapsed / blinkDur
                        blinkAmount = sin(p * PI.toFloat()).coerceIn(0f, 1f)
                    } else {
                        blinkAmount = 0f
                        val isDouble = ((nextBlinkAt * 10f).toInt() % 5 == 0)
                        nextBlinkAt = animTimeSec + if (isDouble) 0.35f else (2.9f + (sin(animTimeSec * 3.1f) + 1f) * 1.1f)
                    }
                } else if (latestReduceMotion) {
                    blinkAmount = 0f
                }
            }
        }
    }

    val meshVerts = remember { FloatArray(VERTEX_COUNT * 2) }
    val outgoingMeshVerts = remember { FloatArray(VERTEX_COUNT * 2) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val bgPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val dimPaint = remember {
        Paint().apply {
            color = android.graphics.Color.argb(135, 10, 8, 22)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        val currentBmp = displayedBitmap
        val currentAsset = displayedAsset
        if (currentBmp != null && currentAsset != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasW = size.width
                val canvasH = size.height
                if (canvasW <= 1f || canvasH <= 1f) return@Canvas

                // Crossfade outgoing look if transitioning
                val outBmp = outgoingBitmap
                val outAsset = outgoingAsset
                if (outBmp != null && outAsset != null && crossfadeAlpha < 0.99f) {
                    drawPhotoMeshLayer(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        bitmap = outBmp,
                        rig = outAsset.rig,
                        canvasW = canvasW,
                        canvasH = canvasH,
                        timeSec = animTimeSec,
                        speechOpen = smoothedSpeechOpen,
                        blinkAmount = blinkAmount,
                        isListening = isListening,
                        reduceMotion = reduceMotion,
                        alpha = 1f - crossfadeAlpha,
                        verts = outgoingMeshVerts,
                        paint = paint,
                        bgPaint = bgPaint,
                        dimPaint = dimPaint
                    )
                }

                drawPhotoMeshLayer(
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    bitmap = currentBmp,
                    rig = currentAsset.rig,
                    canvasW = canvasW,
                    canvasH = canvasH,
                    timeSec = animTimeSec,
                    speechOpen = smoothedSpeechOpen,
                    blinkAmount = blinkAmount,
                    isListening = isListening,
                    reduceMotion = reduceMotion,
                    alpha = crossfadeAlpha,
                    verts = meshVerts,
                    paint = paint,
                    bgPaint = bgPaint,
                    dimPaint = dimPaint
                )
            }
        }
    }
}

private fun drawPhotoMeshLayer(
    nativeCanvas: android.graphics.Canvas,
    bitmap: Bitmap,
    rig: PhotoRigData,
    canvasW: Float,
    canvasH: Float,
    timeSec: Float,
    speechOpen: Float,
    blinkAmount: Float,
    isListening: Boolean,
    reduceMotion: Boolean,
    alpha: Float,
    verts: FloatArray,
    paint: Paint,
    bgPaint: Paint,
    dimPaint: Paint
) {
    if (alpha <= 0.01f || bitmap.isRecycled) return

    val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
    val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
    val imgAspect = imgW / imgH
    val viewAspect = canvasW / canvasH

    // Very wide landscape images use full-fit framing over a soft darkened ambient fill
    // so arms/hands/head aren't cropped away; portrait & square photos fill edge-to-edge cleanly.
    val isVeryWide = imgAspect > viewAspect * 1.48f

    if (isVeryWide) {
        val bgScale = maxOf(canvasW / imgW, canvasH / imgH) * 1.12f
        val bgW = imgW * bgScale
        val bgH = imgH * bgScale
        val bgLeft = (canvasW - bgW) * 0.5f
        val bgTop = (canvasH - bgH) * 0.45f
        bgPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        nativeCanvas.drawBitmap(bitmap, null, RectF(bgLeft, bgTop, bgLeft + bgW, bgTop + bgH), bgPaint)
        nativeCanvas.drawRect(0f, 0f, canvasW, canvasH, dimPaint)
    }

    val scale = if (isVeryWide) {
        (canvasW * 1.03f) / imgW
    } else {
        maxOf(canvasW / imgW, canvasH / imgH) * 1.045f
    }

    val dstW = imgW * scale
    val dstH = imgH * scale

    // Frame face cleanly below top HUD bar while keeping edge-to-edge coverage
    val dstLeft = if (rig.hasFace && dstW > canvasW) {
        val desiredFaceScreenX = canvasW * 0.5f
        (desiredFaceScreenX - rig.faceCenterX * dstW).coerceIn(canvasW - dstW, 0f)
    } else {
        (canvasW - dstW) * 0.5f
    }

    val headerClearanceY = canvasH * 0.145f
    val maxDownShift = canvasH * 0.125f

    val dstTop = if (isVeryWide) {
        (canvasH * 0.44f - dstH * 0.5f).coerceIn(canvasH * 0.10f, canvasH - dstH)
    } else if (rig.hasFace) {
        val desiredFaceScreenY = maxOf(
            canvasH * 0.33f,
            headerClearanceY + rig.faceHeight * 0.58f * dstH
        )
        val idealTop = desiredFaceScreenY - rig.faceCenterY * dstH
        val minTop = (canvasH - dstH).coerceAtMost(0f)
        idealTop.coerceIn(minTop, maxDownShift)
    } else {
        // Slightly bias unanalyzed portraits down a touch so heads aren't buried behind status bar
        val centered = (canvasH - dstH) * 0.5f
        centered.coerceIn((canvasH - dstH).coerceAtMost(0f), canvasH * 0.06f)
    }

    // Draw soft ambient backdrop behind any exposed edge when top/bottom shifts for face clearance
    if (!isVeryWide && (dstTop > 0.5f || dstTop + dstH < canvasH - 0.5f)) {
        val bgScale = maxOf(canvasW / imgW, canvasH / imgH) * 1.12f
        val bgW = imgW * bgScale
        val bgH = imgH * bgScale
        val bgLeft = (canvasW - bgW) * 0.5f
        val bgTop = (canvasH - bgH) * 0.45f
        bgPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        nativeCanvas.drawBitmap(bitmap, null, RectF(bgLeft, bgTop, bgLeft + bgW, bgTop + bgH), bgPaint)
        nativeCanvas.drawRect(0f, 0f, canvasW, canvasH, dimPaint)
    }

    populateDeformedMesh(
        verts = verts,
        dstLeft = dstLeft,
        dstTop = dstTop,
        dstW = dstW,
        dstH = dstH,
        rig = rig,
        timeSec = timeSec,
        speechOpen = speechOpen,
        blinkAmount = blinkAmount,
        isListening = isListening,
        reduceMotion = reduceMotion
    )

    paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
    nativeCanvas.drawBitmapMesh(
        bitmap,
        MESH_COLS,
        MESH_ROWS,
        verts,
        0,
        null,
        0,
        paint
    )
}

private fun populateDeformedMesh(
    verts: FloatArray,
    dstLeft: Float,
    dstTop: Float,
    dstW: Float,
    dstH: Float,
    rig: PhotoRigData,
    timeSec: Float,
    speechOpen: Float,
    blinkAmount: Float,
    isListening: Boolean,
    reduceMotion: Boolean
) {
    val motionAmp = if (reduceMotion) 0.25f else 1.0f

    // Breathing rhythm (~3.6s cycle)
    val breath = sin(timeSec * 1.75f) * 0.5f + 0.5f
    // Gentle upper body & head sway
    val swayPhaseX = sin(timeSec * 0.92f)
    val swayPhaseY = sin(timeSec * 1.38f + 0.6f)
    val listenTilt = if (isListening && !reduceMotion) (0.0045f * sin(timeSec * 1.2f) + 0.003f) else 0f
    val talkBobY = if (speechOpen > 0.05f && !reduceMotion) (speechOpen * 0.0042f * sin(timeSec * 5.2f)) else 0f

    val bodyAnchorX = if (rig.hasFace) rig.faceCenterX else 0.50f
    val chestCy = ((rig.shoulderY + rig.torsoBottomY) * 0.52f).coerceIn(0.35f, 0.85f)
    val chestRy = ((rig.torsoBottomY - rig.shoulderY) * 0.70f).coerceIn(0.14f, 0.34f)
    val chestRx = (if (rig.hasFace) rig.faceWidth * 1.65f else 0.36f).coerceIn(0.20f, 0.48f)

    // Precompute lip-sync parameters strictly below noseBottomY
    val hasValidMouth = rig.hasFace &&
        rig.mouthHalfWidth > 0.005f &&
        rig.lowerLipY > rig.upperLipY &&
        rig.chinY > rig.lowerLipY

    val noseGuardY = if (hasValidMouth) {
        if (rig.noseBottomY > 0.01f && rig.noseBottomY < rig.upperLipY) {
            (rig.noseBottomY * 0.62f + rig.upperLipY * 0.38f)
        } else {
            (rig.upperLipY - rig.faceHeight * 0.045f).coerceAtLeast(0.02f)
        }
    } else 1f

    val mouthMidY = (rig.upperLipY + rig.lowerLipY) * 0.5f
    val chinEndY = if (hasValidMouth) {
        (rig.chinY + rig.faceHeight * 0.14f).coerceIn(rig.lowerLipY + 0.02f, 0.99f)
    } else 1f
    val mouthScale = (rig.faceHeight / 0.26f).coerceIn(0.50f, 1.45f)
    val maxJawDrop = 0.0145f * mouthScale
    val maxUpperLift = 0.0024f * mouthScale
    val cornerPulse = 0.0026f * mouthScale * sin(timeSec * 9.5f)

    val hasLeftEye = rig.hasFace && rig.leftEyeRx > 0.004f && rig.leftEyeRy > 0.002f
    val hasRightEye = rig.hasFace && rig.rightEyeRx > 0.004f && rig.rightEyeRy > 0.002f

    var ptr = 0
    for (row in 0..MESH_ROWS) {
        val v = row.toFloat() / MESH_ROWS.toFloat()

        // Vertical factor for grounded body sway (bottom anchored, upper body gently alive)
        val groundFade = ((0.96f - v) / 0.72f).coerceIn(0f, 1f)
        val upperWeight = smoothStep(groundFade)

        for (col in 0..MESH_COLS) {
            val u = col.toFloat() / MESH_COLS.toFloat()

            var du = 0f
            var dv = 0f

            // 1. Subtle breathing & organic body sway (keeps background framing smooth)
            val centerMask = smoothCosine((abs(u - bodyAnchorX) / 0.48f))
            du += swayPhaseX * 0.0048f * upperWeight * centerMask * motionAmp
            dv += swayPhaseY * 0.0024f * upperWeight * centerMask * motionAmp

            // 2. Chest breathing expansion & lift
            val dxChest = (u - bodyAnchorX) / chestRx
            val dyChest = (v - chestCy) / chestRy
            val chestDist = kotlin.math.sqrt(dxChest * dxChest + dyChest * dyChest)
            val wChest = smoothCosine(chestDist)
            if (wChest > 0f) {
                dv -= breath * 0.0052f * wChest * motionAmp
                du += (u - bodyAnchorX) * breath * 0.015f * wChest * motionAmp
            }

            // 3. Gentle head tilt / speaking nod confined cleanly to the face & hair area
            if (rig.hasFace) {
                val headHx = (u - rig.faceCenterX) / (rig.faceWidth * 1.35f).coerceIn(0.10f, 0.45f)
                val headHy = (v - rig.faceCenterY) / (rig.faceHeight * 1.15f).coerceIn(0.10f, 0.45f)
                val wHead = smoothCosine(kotlin.math.sqrt(headHx * headHx + headHy * headHy))
                if (wHead > 0f) {
                    dv += talkBobY * wHead
                    du += (v - rig.chinY) * listenTilt * wHead
                    dv += (u - rig.faceCenterX) * (-listenTilt * 0.7f) * wHead
                }
            }

            // 4. Soft subtle arm/hand drift if hands detected
            if (rig.hasLeftHand) {
                val wLh = smoothCosine(
                    kotlin.math.hypot(u - rig.leftHandX, v - rig.leftHandY) / 0.16f
                )
                if (wLh > 0f) {
                    du += sin(timeSec * 1.15f + 1.2f) * 0.0042f * wLh * motionAmp
                    dv += cos(timeSec * 1.45f) * 0.0036f * wLh * motionAmp
                }
            }
            if (rig.hasRightHand) {
                val wRh = smoothCosine(
                    kotlin.math.hypot(u - rig.rightHandX, v - rig.rightHandY) / 0.16f
                )
                if (wRh > 0f) {
                    du += sin(timeSec * 1.08f + 2.7f) * 0.0042f * wRh * motionAmp
                    dv += cos(timeSec * 1.36f + 0.5f) * 0.0036f * wRh * motionAmp
                }
            }

            // 5. Real Eye Blinking: lowers ONLY the photo's own upper eyelid & eyelashes
            if (blinkAmount > 0.01f) {
                if (hasLeftEye) {
                    dv += computeEyeBlinkDelta(
                        u = u,
                        v = v,
                        ex = rig.leftEyeX,
                        ey = rig.leftEyeY,
                        rx = rig.leftEyeRx,
                        ry = rig.leftEyeRy,
                        blinkAmount = blinkAmount
                    )
                }
                if (hasRightEye) {
                    dv += computeEyeBlinkDelta(
                        u = u,
                        v = v,
                        ex = rig.rightEyeX,
                        ey = rig.rightEyeY,
                        rx = rig.rightEyeRx,
                        ry = rig.rightEyeRy,
                        blinkAmount = blinkAmount
                    )
                }
            }

            // 6. Real Pixel Lip-Sync: STRICTLY clamped below noseGuardY so nose NEVER moves!
            if (hasValidMouth && speechOpen > 0.01f && v > noseGuardY && v < chinEndY) {
                val hx = abs(u - rig.mouthCenterX) / (rig.mouthHalfWidth * 1.55f)
                if (hx < 1f) {
                    val wx = smoothCosine(hx)
                    if (v <= mouthMidY) {
                        // Upper lip subtle lift between noseGuardY and mouthMidY
                        val normUp = (v - noseGuardY) / (mouthMidY - noseGuardY).coerceAtLeast(0.002f)
                        val upWeight = smoothCosine(abs(normUp - 0.85f) / 0.85f)
                        dv -= speechOpen * maxUpperLift * wx * upWeight
                    } else {
                        // Lower lip + chin natural opening down to chinEndY
                        val normDown = (v - mouthMidY) / (chinEndY - mouthMidY).coerceAtLeast(0.005f)
                        // Peak right on the lower lip line (~0.18 of mouthMid->chinEnd), smoothly tapering to chin
                        val downBell = if (normDown < 0.20f) {
                            smoothStep(normDown / 0.20f)
                        } else {
                            smoothCosine((normDown - 0.20f) / 0.80f)
                        }
                        dv += speechOpen * maxJawDrop * wx * downBell
                        // Subtle mouth-corner articulation during speech
                        du += (u - rig.mouthCenterX).coerceIn(-0.05f, 0.05f) *
                            (cornerPulse * 6f) * speechOpen * wx * downBell
                    }
                }
            }

            verts[ptr++] = dstLeft + (u + du) * dstW
            verts[ptr++] = dstTop + (v + dv) * dstH
        }
    }
}

private fun computeEyeBlinkDelta(
    u: Float,
    v: Float,
    ex: Float,
    ey: Float,
    rx: Float,
    ry: Float,
    blinkAmount: Float
): Float {
    val hx = abs(u - ex) / (rx * 1.45f)
    if (hx >= 1f) return 0f

    val topLimit = ey - ry * 2.15f
    val botLimit = ey + ry * 0.55f
    if (v <= topLimit || v >= botLimit) return 0f

    val wx = smoothCosine(hx)
    // Peak deformation centered on upper eyelid margin (ey - 0.35 * ry)
    val lidAnchor = ey - ry * 0.35f
    val wy = if (v <= lidAnchor) {
        smoothCosine((lidAnchor - v) / (lidAnchor - topLimit).coerceAtLeast(0.002f))
    } else {
        smoothCosine((v - lidAnchor) / (botLimit - lidAnchor).coerceAtLeast(0.002f))
    }
    return blinkAmount * (ry * 1.45f) * wx * wy
}

private fun smoothCosine(distNorm: Float): Float {
    if (distNorm >= 1f || distNorm < 0f && abs(distNorm) >= 1f) return 0f
    val d = abs(distNorm).coerceIn(0f, 1f)
    return 0.5f * (1f + cos(PI.toFloat() * d))
}

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun decodeStageBitmap(file: File): Bitmap? {
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while ((opts.outWidth / sample) > 1440 || (opts.outHeight / sample) > 1440) {
            sample *= 2
        }
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        )
    }.getOrNull()
}
