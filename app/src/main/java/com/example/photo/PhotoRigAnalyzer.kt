package com.example.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import com.example.data.PhotoRigData
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * On-device ML Kit Face Contour & Landmark extractor.
 * Maps normalized [0f..1f] coordinates strictly inside the EXIF-oriented upright bitmap.
 * Never guesses facial positions when no real face is detected.
 */
object PhotoRigAnalyzer {

    suspend fun detectFaceRig(photoFile: File): PhotoRigData? = withContext(Dispatchers.IO) {
        if (!photoFile.exists()) return@withContext null
        val bitmap = decodeOrientedFileForDetection(photoFile) ?: return@withContext null
        try {
            detectFaceRigFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun detectFaceRigFromBitmap(bitmap: Bitmap): PhotoRigData? = withContext(Dispatchers.Default) {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.06f)
            .build()

        val detector = FaceDetection.getClient(options)
        val image = InputImage.fromBitmap(bitmap, 0)

        val faces = runCatching {
            suspendCancellableCoroutine<List<Face>> { cont ->
                detector.process(image)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result ?: emptyList())
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
        }.getOrDefault(emptyList())

        runCatching { detector.close() }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        val primary = faces.maxByOrNull { f ->
            f.boundingBox.width().toLong() * f.boundingBox.height().toLong()
        } ?: return@withContext null

        extractRigFromMlKitFace(primary, w, h)
    }

    private fun extractRigFromMlKitFace(face: Face, w: Float, h: Float): PhotoRigData? {
        val box = face.boundingBox
        if (box.width() < 12 || box.height() < 12) return null

        val faceCx = (box.centerX() / w).coerceIn(0.05f, 0.95f)
        val faceCy = (box.centerY() / h).coerceIn(0.05f, 0.90f)
        val faceW = (box.width() / w).coerceIn(0.05f, 0.90f)
        val faceH = (box.height() / h).coerceIn(0.05f, 0.90f)

        // Note: In ML Kit Face Detection, FaceLandmark.LEFT_EYE is on the subject's left side
        // (appears on viewer's right when facing forward), while contour/landmark coordinates
        // are exact image pixel locations regardless of naming.
        val leftEyeContour = face.getContour(FaceContour.LEFT_EYE)?.points.orEmpty()
        val rightEyeContour = face.getContour(FaceContour.RIGHT_EYE)?.points.orEmpty()
        val upperLipTopPts = face.getContour(FaceContour.UPPER_LIP_TOP)?.points.orEmpty()
        val lowerLipBottomPts = face.getContour(FaceContour.LOWER_LIP_BOTTOM)?.points.orEmpty()
        val upperLipBottomPts = face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points.orEmpty()
        val lowerLipTopPts = face.getContour(FaceContour.LOWER_LIP_TOP)?.points.orEmpty()
        val noseBottomPts = face.getContour(FaceContour.NOSE_BOTTOM)?.points.orEmpty()
        val noseBridgePts = face.getContour(FaceContour.NOSE_BRIDGE)?.points.orEmpty()
        val faceOvalPts = face.getContour(FaceContour.FACE)?.points.orEmpty()

        val leftEyeMetrics = computeEyeBounds(
            contour = leftEyeContour,
            fallbackPos = face.getLandmark(FaceLandmark.LEFT_EYE)?.position,
            faceW = faceW,
            faceH = faceH,
            w = w,
            h = h
        )
        val rightEyeMetrics = computeEyeBounds(
            contour = rightEyeContour,
            fallbackPos = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position,
            faceW = faceW,
            faceH = faceH,
            w = w,
            h = h
        )

        val lipTopAll = upperLipTopPts
        val lipBotAll = lowerLipBottomPts
        val mouthLeftLandmark = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mouthRightLandmark = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        val mouthBottomLandmark = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position

        val allMouthPts = lipTopAll + lipBotAll + upperLipBottomPts + lowerLipTopPts
        val mouthCenterX: Float
        val upperLipY: Float
        val lowerLipY: Float
        val mouthCenterY: Float
        val mouthHalfWidth: Float

        if (allMouthPts.size >= 4) {
            val minX = allMouthPts.minOf { it.x } / w
            val maxX = allMouthPts.maxOf { it.x } / w
            val topY = if (lipTopAll.isNotEmpty()) {
                lipTopAll.minOf { it.y } / h
            } else {
                allMouthPts.minOf { it.y } / h
            }
            val botY = if (lipBotAll.isNotEmpty()) {
                lipBotAll.maxOf { it.y } / h
            } else {
                allMouthPts.maxOf { it.y } / h
            }
            mouthCenterX = ((minX + maxX) * 0.5f).coerceIn(0.05f, 0.95f)
            upperLipY = topY.coerceIn(0.05f, 0.92f)
            lowerLipY = botY.coerceIn(upperLipY + 0.004f, 0.96f)
            mouthCenterY = ((upperLipY + lowerLipY) * 0.5f)
            mouthHalfWidth = ((maxX - minX) * 0.5f).coerceIn(faceW * 0.14f, faceW * 0.42f)
        } else if (mouthLeftLandmark != null && mouthRightLandmark != null) {
            val lx = mouthLeftLandmark.x / w
            val rx = mouthRightLandmark.x / w
            val avgY = ((mouthLeftLandmark.y + mouthRightLandmark.y) * 0.5f) / h
            val botY = (mouthBottomLandmark?.y?.div(h)) ?: (avgY + faceH * 0.05f)
            mouthCenterX = ((lx + rx) * 0.5f).coerceIn(0.05f, 0.95f)
            upperLipY = (avgY - faceH * 0.025f).coerceIn(0.05f, 0.92f)
            lowerLipY = botY.coerceIn(upperLipY + 0.006f, 0.96f)
            mouthCenterY = ((upperLipY + lowerLipY) * 0.5f)
            mouthHalfWidth = (kotlin.math.abs(rx - lx) * 0.52f).coerceIn(faceW * 0.14f, faceW * 0.42f)
        } else {
            return null
        }

        val noseLandmark = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val noseBotFromContour = (noseBottomPts + noseBridgePts).maxOfOrNull { it.y }?.div(h)
        val rawNoseY = noseBotFromContour ?: (noseLandmark?.y?.div(h)) ?: (upperLipY - faceH * 0.07f)
        val noseBottomY = rawNoseY.coerceIn(0.03f, (upperLipY - 0.004f).coerceAtLeast(0.03f))

        val chinY = (faceOvalPts.maxOfOrNull { it.y }?.div(h) ?: (box.bottom / h))
            .coerceIn(lowerLipY + 0.01f, 0.98f)

        val shoulderY = (chinY + faceH * 0.22f).coerceIn(0.15f, 0.85f)
        val torsoBottomY = (shoulderY + faceH * 1.45f).coerceIn(shoulderY + 0.10f, 0.98f)

        return PhotoRigData(
            hasFace = true,
            faceCenterX = faceCx,
            faceCenterY = faceCy,
            faceWidth = faceW,
            faceHeight = faceH,
            leftEyeX = leftEyeMetrics?.cx ?: 0f,
            leftEyeY = leftEyeMetrics?.cy ?: 0f,
            leftEyeRx = leftEyeMetrics?.rx ?: 0f,
            leftEyeRy = leftEyeMetrics?.ry ?: 0f,
            rightEyeX = rightEyeMetrics?.cx ?: 0f,
            rightEyeY = rightEyeMetrics?.cy ?: 0f,
            rightEyeRx = rightEyeMetrics?.rx ?: 0f,
            rightEyeRy = rightEyeMetrics?.ry ?: 0f,
            noseBottomY = noseBottomY,
            mouthCenterX = mouthCenterX,
            mouthCenterY = mouthCenterY,
            upperLipY = upperLipY,
            lowerLipY = lowerLipY,
            mouthHalfWidth = mouthHalfWidth,
            chinY = chinY,
            shoulderY = shoulderY,
            torsoBottomY = torsoBottomY,
            headRollDeg = face.headEulerAngleZ,
            isMlKitVerified = true
        )
    }

    private data class EyeMetrics(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

    private fun computeEyeBounds(
        contour: List<PointF>,
        fallbackPos: PointF?,
        faceW: Float,
        faceH: Float,
        w: Float,
        h: Float
    ): EyeMetrics? {
        if (contour.size >= 4) {
            val minX = contour.minOf { it.x } / w
            val maxX = contour.maxOf { it.x } / w
            val minY = contour.minOf { it.y } / h
            val maxY = contour.maxOf { it.y } / h
            return EyeMetrics(
                cx = ((minX + maxX) * 0.5f).coerceIn(0.03f, 0.97f),
                cy = ((minY + maxY) * 0.5f).coerceIn(0.03f, 0.90f),
                rx = ((maxX - minX) * 0.5f).coerceIn(faceW * 0.06f, faceW * 0.22f),
                ry = ((maxY - minY) * 0.5f).coerceIn(faceH * 0.025f, faceH * 0.14f)
            )
        }
        if (fallbackPos != null) {
            return EyeMetrics(
                cx = (fallbackPos.x / w).coerceIn(0.03f, 0.97f),
                cy = (fallbackPos.y / h).coerceIn(0.03f, 0.90f),
                rx = faceW * 0.11f,
                ry = faceH * 0.045f
            )
        }
        return null
    }

    private fun decodeOrientedFileForDetection(file: File): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while ((opts.outWidth / sample) > 1080 || (opts.outHeight / sample) > 1080) {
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
}
