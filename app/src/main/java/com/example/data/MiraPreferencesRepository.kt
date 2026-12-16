package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private val Context.miraDataStore: DataStore<Preferences> by preferencesDataStore(name = "mira_preferences")

class MiraPreferencesRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val SELECTED_MODE = stringPreferencesKey("selected_mode")
        val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val ORB_STYLE = stringPreferencesKey("orb_style")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val LISTEN_ON_OPEN = booleanPreferencesKey("listen_on_open")
        val GF_PROMPT = stringPreferencesKey("gf_prompt")
        val PRIVATE_18_PROMPT = stringPreferencesKey("private_18_prompt")
        val CUSTOM_SYSTEM_PROMPT = stringPreferencesKey("custom_system_prompt")
        val CUSTOM_USER_NAME = stringPreferencesKey("custom_user_name")
        val CUSTOM_RELATIONSHIP = stringPreferencesKey("custom_relationship")
        val CUSTOM_DESCRIPTION = stringPreferencesKey("custom_description")
        val AGE_18_CONFIRMED = booleanPreferencesKey("age_18_confirmed")
        val USE_ORB_ONLY = booleanPreferencesKey("use_orb_only")
        val IMPORTED_PHOTOS_JSON = stringPreferencesKey("imported_photos_json")
        val ACTIVE_PHOTO_ID = stringPreferencesKey("active_photo_id")
        val ENABLE_LIVE_SEARCH = booleanPreferencesKey("enable_live_search")
        val ENABLE_AUTO_SPEAK = booleanPreferencesKey("enable_auto_speak")
        val IS_EARPIECE_MODE = booleanPreferencesKey("is_earpiece_mode")
        val AUTO_EARPIECE_PROXIMITY = booleanPreferencesKey("auto_earpiece_proximity")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val SWEET_VOICE = stringPreferencesKey("sweet_voice")
        val VOICE_FILTER = stringPreferencesKey("voice_filter")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val RESOLVED_CHAT_MODEL = stringPreferencesKey("resolved_chat_model")
        val RESOLVED_LIVE_MODEL = stringPreferencesKey("resolved_live_model")
    }

    val photosDirectory: File
        get() = File(context.filesDir, "photos").apply { if (!exists()) mkdirs() }

    init {
        // Clean up legacy video/3D folders on upgrade so user storage stays light
        runCatching {
            File(context.filesDir, "glb").deleteRecursively()
            File(context.filesDir, "realistic").deleteRecursively()
            File(context.filesDir, "vrm").deleteRecursively()
            File(context.filesDir, "videos").deleteRecursively()
        }
    }

    val configFlow: Flow<MiraConfig> = context.miraDataStore.data.map { prefs ->
        val importedPhotos = parsePhotosJson(prefs[Keys.IMPORTED_PHOTOS_JSON])
            .filter { asset -> File(photosDirectory, asset.fileName).exists() }

        MiraConfig(
            apiKey = prefs[Keys.API_KEY] ?: "",
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "Mira",
            selectedMode = MiraMode.fromId(prefs[Keys.SELECTED_MODE]),
            selectedLanguage = MiraLanguage.fromId(prefs[Keys.SELECTED_LANGUAGE]),
            responseStyle = MiraResponseStyle.fromId(prefs[Keys.RESPONSE_STYLE]),
            orbStyle = MiraOrbStyle.fromId(prefs[Keys.ORB_STYLE]),
            themeStyle = MiraThemeStyle.fromId(prefs[Keys.THEME_STYLE]),
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            listenOnOpen = prefs[Keys.LISTEN_ON_OPEN] ?: false,
            gfSystemPrompt = prefs[Keys.GF_PROMPT] ?: SystemPrompts.DEFAULT_GF_PROMPT,
            private18SystemPrompt = prefs[Keys.PRIVATE_18_PROMPT] ?: SystemPrompts.DEFAULT_PRIVATE_18_PROMPT,
            customSystemPrompt = prefs[Keys.CUSTOM_SYSTEM_PROMPT]
                ?.takeIf { it.isNotBlank() && it.trim() != SystemPrompts.LEGACY_DEFAULT_CUSTOM_SYSTEM_PROMPT.trim() }
                ?: SystemPrompts.DEFAULT_CUSTOM_SYSTEM_PROMPT,
            customUserName = prefs[Keys.CUSTOM_USER_NAME] ?: "",
            customRelationship = prefs[Keys.CUSTOM_RELATIONSHIP] ?: "",
            customDescription = prefs[Keys.CUSTOM_DESCRIPTION] ?: "",
            isAge18Confirmed = prefs[Keys.AGE_18_CONFIRMED] ?: false,
            useOrbOnly = prefs[Keys.USE_ORB_ONLY] ?: false,
            importedPhotos = importedPhotos,
            activePhotoId = prefs[Keys.ACTIVE_PHOTO_ID] ?: "",
            enableLiveSearch = prefs[Keys.ENABLE_LIVE_SEARCH] ?: true,
            enableAutoSpeak = prefs[Keys.ENABLE_AUTO_SPEAK] ?: true,
            isEarpieceMode = prefs[Keys.IS_EARPIECE_MODE] ?: false,
            autoEarpieceOnProximity = prefs[Keys.AUTO_EARPIECE_PROXIMITY] ?: false,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.12f,
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.9f,
            sweetVoice = MiraSweetVoice.fromApiName(prefs[Keys.SWEET_VOICE]),
            voiceFilter = MiraVoiceFilter.fromId(prefs[Keys.VOICE_FILTER]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedModel = (prefs[Keys.SELECTED_MODEL] ?: "auto")
                .let { if (it.contains("2.0-flash", ignoreCase = true)) "auto" else it },
            resolvedChatModel = (prefs[Keys.RESOLVED_CHAT_MODEL] ?: "")
                .let { if (it.contains("2.0-flash", ignoreCase = true)) "" else it },
            resolvedLiveModel = (prefs[Keys.RESOLVED_LIVE_MODEL] ?: "")
                .let { if (it.contains("2.0-flash", ignoreCase = true)) "" else it }
        )
    }

    suspend fun saveApiKey(apiKey: String) {
        context.miraDataStore.edit { it[Keys.API_KEY] = apiKey.trim() }
    }

    suspend fun completeOnboarding() {
        context.miraDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun setSelectedMode(mode: MiraMode) {
        context.miraDataStore.edit { it[Keys.SELECTED_MODE] = mode.id }
    }

    suspend fun setAssistantName(name: String) {
        val clean = name.trim().ifBlank { "Mira" }
        context.miraDataStore.edit { it[Keys.ASSISTANT_NAME] = clean }
    }

    suspend fun setSelectedLanguage(language: MiraLanguage) {
        context.miraDataStore.edit { it[Keys.SELECTED_LANGUAGE] = language.id }
    }

    suspend fun setResponseStyle(style: MiraResponseStyle) {
        context.miraDataStore.edit { it[Keys.RESPONSE_STYLE] = style.id }
    }

    suspend fun setOrbStyle(style: MiraOrbStyle) {
        context.miraDataStore.edit { it[Keys.ORB_STYLE] = style.id }
    }

    suspend fun setThemeStyle(style: MiraThemeStyle) {
        context.miraDataStore.edit { it[Keys.THEME_STYLE] = style.id }
    }

    suspend fun setReduceMotion(reduce: Boolean) {
        context.miraDataStore.edit { it[Keys.REDUCE_MOTION] = reduce }
    }

    suspend fun setListenOnOpen(listen: Boolean) {
        context.miraDataStore.edit { it[Keys.LISTEN_ON_OPEN] = listen }
    }

    suspend fun setVoiceVolume(volume: Float) {
        context.miraDataStore.edit { it[Keys.VOICE_VOLUME] = volume.coerceIn(0.2f, 1.0f) }
    }

    suspend fun confirmAge18(confirmed: Boolean) {
        context.miraDataStore.edit { it[Keys.AGE_18_CONFIRMED] = confirmed }
    }

    suspend fun updateCustomModeFields(userName: String, relationship: String, description: String) {
        context.miraDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_USER_NAME] = userName
            prefs[Keys.CUSTOM_RELATIONSHIP] = relationship
            prefs[Keys.CUSTOM_DESCRIPTION] = description
        }
    }

    suspend fun updateSystemPrompt(mode: MiraMode, prompt: String) {
        context.miraDataStore.edit { prefs ->
            when (mode) {
                MiraMode.GF_MODE -> prefs[Keys.GF_PROMPT] = prompt
                MiraMode.PRIVATE_18_MODE -> prefs[Keys.PRIVATE_18_PROMPT] = prompt
                MiraMode.CUSTOM_MODE -> prefs[Keys.CUSTOM_SYSTEM_PROMPT] = prompt
            }
        }
    }

    suspend fun setEarpieceMode(enabled: Boolean) {
        context.miraDataStore.edit { it[Keys.IS_EARPIECE_MODE] = enabled }
    }

    suspend fun setAutoEarpieceOnProximity(enabled: Boolean) {
        context.miraDataStore.edit { it[Keys.AUTO_EARPIECE_PROXIMITY] = enabled }
    }

    suspend fun setSweetVoice(voice: MiraSweetVoice) {
        context.miraDataStore.edit { it[Keys.SWEET_VOICE] = voice.apiVoiceName }
    }

    suspend fun setVoiceFilter(filter: MiraVoiceFilter) {
        context.miraDataStore.edit { it[Keys.VOICE_FILTER] = filter.id }
    }

    suspend fun saveResolvedModels(chatModel: String, liveModel: String) {
        context.miraDataStore.edit { prefs ->
            if (chatModel.isNotBlank() && !chatModel.contains("2.0-flash", ignoreCase = true)) {
                prefs[Keys.RESOLVED_CHAT_MODEL] = chatModel
            }
            if (liveModel.isNotBlank() && !liveModel.contains("2.0-flash", ignoreCase = true)) {
                prefs[Keys.RESOLVED_LIVE_MODEL] = liveModel
            }
        }
    }

    suspend fun updateVoiceAndSearchSettings(
        enableLiveSearch: Boolean,
        enableAutoSpeak: Boolean,
        voicePitch: Float,
        voiceSpeed: Float,
        selectedModel: String
    ) {
        context.miraDataStore.edit { prefs ->
            prefs[Keys.ENABLE_LIVE_SEARCH] = enableLiveSearch
            prefs[Keys.ENABLE_AUTO_SPEAK] = enableAutoSpeak
            prefs[Keys.VOICE_PITCH] = voicePitch
            prefs[Keys.VOICE_SPEED] = voiceSpeed
            prefs[Keys.SELECTED_MODEL] = selectedModel
        }
    }

    suspend fun setUseOrbOnly(orbOnly: Boolean) {
        context.miraDataStore.edit { it[Keys.USE_ORB_ONLY] = orbOnly }
    }

    suspend fun setActivePhotoId(photoId: String) {
        context.miraDataStore.edit {
            it[Keys.ACTIVE_PHOTO_ID] = photoId
            if (photoId.isNotBlank()) {
                it[Keys.USE_ORB_ONLY] = false
            }
        }
    }

    /**
     * Imports a photo from Android's zero-permission Photo Picker, applies exact EXIF orientation
     * normalization so pixels are 100% upright, scales cleanly to max 1600px, and stores a
     * permanent private JPEG inside filesDir/photos/ so the app continues working even if deleted from gallery.
     */
    suspend fun importPhotoFromUri(uri: Uri): Result<ImportedPhotoAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "mira_look_${System.currentTimeMillis()}.jpg"
            val cleanTitle = originalName.substringBeforeLast('.').ifBlank { "Mira Look" }
            val photoId = "pic_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = "$photoId.jpg"
            val destFile = File(photosDirectory, safeFileName)

            val orientation = context.contentResolver.openInputStream(uri)?.use { exifStream ->
                runCatching {
                    ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                error("ছবিটি পড়া যায়নি বা সঠিক ইমেজ ফাইল নয়।")
            }

            val maxAllowed = 1600
            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxAllowed || (bounds.outHeight / sampleSize) > maxAllowed) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("ছবিটি ডিকোড করা যায়নি।")

            val upright = applyExifOrientationAndScale(decoded, orientation, maxAllowed)
            if (upright !== decoded) {
                decoded.recycle()
            }

            FileOutputStream(destFile).use { out ->
                upright.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            val finalW = upright.width
            val finalH = upright.height
            upright.recycle()

            val asset = ImportedPhotoAsset(
                id = photoId,
                displayName = cleanTitle,
                fileName = safeFileName,
                width = finalW,
                height = finalH,
                title = cleanTitle,
                outfitSummary = "Uploaded companion look ($cleanTitle)",
                mood = "neutral",
                triggerKeywords = cleanTitle.split(Regex("[\\s_\\-]+")).filter { it.length >= 2 },
                rig = PhotoRigData(),
                analyzedByAi = false
            )

            context.miraDataStore.edit { prefs ->
                val current = parsePhotosJson(prefs[Keys.IMPORTED_PHOTOS_JSON]).toMutableList()
                current.add(asset)
                prefs[Keys.IMPORTED_PHOTOS_JSON] = encodePhotosJson(current)
                prefs[Keys.ACTIVE_PHOTO_ID] = photoId
                prefs[Keys.USE_ORB_ONLY] = false
            }
            asset
        }
    }

    suspend fun updateAnalyzedPhoto(updatedAsset: ImportedPhotoAsset) = withContext(Dispatchers.IO) {
        context.miraDataStore.edit { prefs ->
            val current = parsePhotosJson(prefs[Keys.IMPORTED_PHOTOS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == updatedAsset.id }
            if (idx >= 0) {
                current[idx] = updatedAsset
                prefs[Keys.IMPORTED_PHOTOS_JSON] = encodePhotosJson(current)
            }
        }
    }

    suspend fun deleteImportedPhoto(photoId: String) = withContext(Dispatchers.IO) {
        context.miraDataStore.edit { prefs ->
            val current = parsePhotosJson(prefs[Keys.IMPORTED_PHOTOS_JSON]).toMutableList()
            val target = current.firstOrNull { it.id == photoId }
            if (target != null) {
                File(photosDirectory, target.fileName).delete()
                current.removeAll { it.id == photoId }
                prefs[Keys.IMPORTED_PHOTOS_JSON] = encodePhotosJson(current)
                if (prefs[Keys.ACTIVE_PHOTO_ID] == photoId) {
                    prefs[Keys.ACTIVE_PHOTO_ID] = current.firstOrNull()?.id.orEmpty()
                }
            }
        }
    }

    fun getPhotoFile(photoId: String, photos: List<ImportedPhotoAsset>): File? {
        val asset = photos.firstOrNull { it.id == photoId } ?: return null
        val file = File(photosDirectory, asset.fileName)
        return if (file.exists()) file else null
    }

    fun getPhotoFileById(photoId: String): File? {
        val file = File(photosDirectory, "$photoId.jpg")
        return if (file.exists()) file else null
    }

    private fun applyExifOrientationAndScale(
        bitmap: Bitmap,
        orientation: Int,
        maxDim: Int
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> Unit
        }
        val transformed = if (!matrix.isIdentity) {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
        val largest = maxOf(transformed.width, transformed.height)
        if (largest <= maxDim) return transformed
        val scale = maxDim.toFloat() / largest.toFloat()
        val w = (transformed.width * scale).toInt().coerceAtLeast(1)
        val h = (transformed.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(transformed, w, h, true)
        if (transformed !== bitmap && scaled !== transformed) {
            transformed.recycle()
        }
        return scaled
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    }

    private fun parsePhotosJson(jsonStr: String?): List<ImportedPhotoAsset> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kwArr = obj.optJSONArray("triggerKeywords") ?: JSONArray()
                    val kws = buildList {
                        for (k in 0 until kwArr.length()) {
                            add(kwArr.getString(k))
                        }
                    }
                    val rObj = obj.optJSONObject("rig") ?: JSONObject()
                    val rig = PhotoRigData(
                        hasFace = rObj.optBoolean("hasFace", false),
                        faceCenterX = rObj.optDouble("faceCenterX", 0.5).toFloat(),
                        faceCenterY = rObj.optDouble("faceCenterY", 0.30).toFloat(),
                        faceWidth = rObj.optDouble("faceWidth", 0.24).toFloat(),
                        faceHeight = rObj.optDouble("faceHeight", 0.28).toFloat(),
                        leftEyeX = rObj.optDouble("leftEyeX", 0.0).toFloat(),
                        leftEyeY = rObj.optDouble("leftEyeY", 0.0).toFloat(),
                        leftEyeRx = rObj.optDouble("leftEyeRx", 0.0).toFloat(),
                        leftEyeRy = rObj.optDouble("leftEyeRy", 0.0).toFloat(),
                        rightEyeX = rObj.optDouble("rightEyeX", 0.0).toFloat(),
                        rightEyeY = rObj.optDouble("rightEyeY", 0.0).toFloat(),
                        rightEyeRx = rObj.optDouble("rightEyeRx", 0.0).toFloat(),
                        rightEyeRy = rObj.optDouble("rightEyeRy", 0.0).toFloat(),
                        noseBottomY = rObj.optDouble("noseBottomY", 0.0).toFloat(),
                        mouthCenterX = rObj.optDouble("mouthCenterX", 0.0).toFloat(),
                        mouthCenterY = rObj.optDouble("mouthCenterY", 0.0).toFloat(),
                        upperLipY = rObj.optDouble("upperLipY", 0.0).toFloat(),
                        lowerLipY = rObj.optDouble("lowerLipY", 0.0).toFloat(),
                        mouthHalfWidth = rObj.optDouble("mouthHalfWidth", 0.0).toFloat(),
                        chinY = rObj.optDouble("chinY", 0.0).toFloat(),
                        shoulderY = rObj.optDouble("shoulderY", 0.54).toFloat(),
                        torsoBottomY = rObj.optDouble("torsoBottomY", 0.88).toFloat(),
                        hasLeftHand = rObj.optBoolean("hasLeftHand", false),
                        leftHandX = rObj.optDouble("leftHandX", 0.28).toFloat(),
                        leftHandY = rObj.optDouble("leftHandY", 0.72).toFloat(),
                        hasRightHand = rObj.optBoolean("hasRightHand", false),
                        rightHandX = rObj.optDouble("rightHandX", 0.72).toFloat(),
                        rightHandY = rObj.optDouble("rightHandY", 0.72).toFloat(),
                        headRollDeg = rObj.optDouble("headRollDeg", 0.0).toFloat(),
                        isMlKitVerified = rObj.optBoolean("isMlKitVerified", false)
                    )
                    add(
                        ImportedPhotoAsset(
                            id = obj.getString("id"),
                            displayName = obj.getString("displayName"),
                            fileName = obj.getString("fileName"),
                            width = obj.optInt("width", 1080),
                            height = obj.optInt("height", 1920),
                            title = obj.optString("title", obj.getString("displayName")),
                            outfitSummary = obj.optString("outfitSummary", ""),
                            mood = obj.optString("mood", "neutral"),
                            triggerKeywords = kws,
                            rig = rig,
                            analyzedByAi = obj.optBoolean("analyzedByAi", false),
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePhotosJson(list: List<ImportedPhotoAsset>): String {
        val arr = JSONArray()
        list.forEach { photo ->
            val r = photo.rig
            val rigObj = JSONObject().apply {
                put("hasFace", r.hasFace)
                put("faceCenterX", r.faceCenterX.toDouble())
                put("faceCenterY", r.faceCenterY.toDouble())
                put("faceWidth", r.faceWidth.toDouble())
                put("faceHeight", r.faceHeight.toDouble())
                put("leftEyeX", r.leftEyeX.toDouble())
                put("leftEyeY", r.leftEyeY.toDouble())
                put("leftEyeRx", r.leftEyeRx.toDouble())
                put("leftEyeRy", r.leftEyeRy.toDouble())
                put("rightEyeX", r.rightEyeX.toDouble())
                put("rightEyeY", r.rightEyeY.toDouble())
                put("rightEyeRx", r.rightEyeRx.toDouble())
                put("rightEyeRy", r.rightEyeRy.toDouble())
                put("noseBottomY", r.noseBottomY.toDouble())
                put("mouthCenterX", r.mouthCenterX.toDouble())
                put("mouthCenterY", r.mouthCenterY.toDouble())
                put("upperLipY", r.upperLipY.toDouble())
                put("lowerLipY", r.lowerLipY.toDouble())
                put("mouthHalfWidth", r.mouthHalfWidth.toDouble())
                put("chinY", r.chinY.toDouble())
                put("shoulderY", r.shoulderY.toDouble())
                put("torsoBottomY", r.torsoBottomY.toDouble())
                put("hasLeftHand", r.hasLeftHand)
                put("leftHandX", r.leftHandX.toDouble())
                put("leftHandY", r.leftHandY.toDouble())
                put("hasRightHand", r.hasRightHand)
                put("rightHandX", r.rightHandX.toDouble())
                put("rightHandY", r.rightHandY.toDouble())
                put("headRollDeg", r.headRollDeg.toDouble())
                put("isMlKitVerified", r.isMlKitVerified)
            }
            arr.put(
                JSONObject().apply {
                    put("id", photo.id)
                    put("displayName", photo.displayName)
                    put("fileName", photo.fileName)
                    put("width", photo.width)
                    put("height", photo.height)
                    put("title", photo.title)
                    put("outfitSummary", photo.outfitSummary)
                    put("mood", photo.mood)
                    put("triggerKeywords", JSONArray(photo.triggerKeywords))
                    put("rig", rigObj)
                    put("analyzedByAi", photo.analyzedByAi)
                    put("addedAt", photo.addedAt)
                }
            )
        }
        return arr.toString()
    }
}
