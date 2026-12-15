package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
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
        val IMPORTED_VIDEOS_JSON = stringPreferencesKey("imported_videos_json")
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

    val videosDirectory: File
        get() = File(context.filesDir, "videos").apply { if (!exists()) mkdirs() }

    init {
        // Remove any legacy 3D folders if upgrading
        runCatching {
            File(context.filesDir, "glb").deleteRecursively()
            File(context.filesDir, "realistic").deleteRecursively()
            File(context.filesDir, "vrm").deleteRecursively()
        }
    }

    val configFlow: Flow<MiraConfig> = context.miraDataStore.data.map { prefs ->
        val importedVideos = parseVideosJson(prefs[Keys.IMPORTED_VIDEOS_JSON])
            .filter { asset -> File(videosDirectory, asset.fileName).exists() }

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
            importedVideos = importedVideos,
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
            selectedModel = prefs[Keys.SELECTED_MODEL] ?: "auto",
            resolvedChatModel = prefs[Keys.RESOLVED_CHAT_MODEL] ?: "",
            resolvedLiveModel = prefs[Keys.RESOLVED_LIVE_MODEL] ?: ""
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
            if (chatModel.isNotBlank()) prefs[Keys.RESOLVED_CHAT_MODEL] = chatModel
            if (liveModel.isNotBlank()) prefs[Keys.RESOLVED_LIVE_MODEL] = liveModel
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

    /**
     * Copies an MP4/video Uri safely into app-private storage, validates playable video duration,
     * and returns the created ImportedVideoAsset with a safe initial segment until AI analysis completes.
     */
    suspend fun copyVideoFromUri(uri: Uri): Result<ImportedVideoAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "mira_clip_${System.currentTimeMillis()}.mp4"
            val cleanTitle = originalName.substringBeforeLast('.').ifBlank { "Mira Clip" }
            val videoId = "vid_${UUID.randomUUID().toString().take(8)}"
            val ext = originalName.substringAfterLast('.', "mp4").lowercase().let {
                if (it in setOf("mp4", "mov", "webm", "mkv", "m4v")) it else "mp4"
            }
            val safeFileName = "$videoId.$ext"
            val destFile = File(videosDirectory, safeFileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("ভিডিও ফাইলটি ওপেন করা যায়নি।")

            if (destFile.length() < 4096) {
                destFile.delete()
                error("ফাইলটি খালি বা অসম্পূর্ণ।")
            }

            val retriever = MediaMetadataRetriever()
            val durationMs = try {
                retriever.setDataSource(destFile.absolutePath)
                val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                if (hasVideo == null) {
                    error("এটি সঠিক MP4 ভিডিও ফাইল নয়।")
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (e: Throwable) {
                destFile.delete()
                throw e
            } finally {
                runCatching { retriever.release() }
            }

            if (durationMs < 300L) {
                destFile.delete()
                error("ভিডিওটির সময় খুব ছোট বা পাঠযোগ্য নয়।")
            }

            val fallbackSeg = VideoActionSegment(
                id = "${videoId}_s1",
                videoId = videoId,
                role = VideoClipRole.IDLE,
                title = cleanTitle,
                description = "Uploaded companion clip ($cleanTitle)",
                mood = "neutral",
                startMs = 0L,
                endMs = durationMs,
                isLoop = true,
                triggerKeywords = cleanTitle.split(Regex("[\\s_\\-]+")).filter { it.length >= 2 }
            )

            val asset = ImportedVideoAsset(
                id = videoId,
                displayName = cleanTitle,
                fileName = safeFileName,
                durationMs = durationMs,
                segments = listOf(fallbackSeg),
                analyzedByAi = false
            )

            context.miraDataStore.edit { prefs ->
                val current = parseVideosJson(prefs[Keys.IMPORTED_VIDEOS_JSON]).toMutableList()
                current.add(asset)
                prefs[Keys.IMPORTED_VIDEOS_JSON] = encodeVideosJson(current)
                prefs[Keys.USE_ORB_ONLY] = false
            }
            asset
        }
    }

    suspend fun updateVideoAnalysis(
        videoId: String,
        segments: List<VideoActionSegment>,
        analyzedByAi: Boolean
    ) = withContext(Dispatchers.IO) {
        if (segments.isEmpty()) return@withContext
        context.miraDataStore.edit { prefs ->
            val current = parseVideosJson(prefs[Keys.IMPORTED_VIDEOS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == videoId }
            if (idx >= 0) {
                val old = current[idx]
                current[idx] = old.copy(
                    segments = segments,
                    analyzedByAi = analyzedByAi
                )
                prefs[Keys.IMPORTED_VIDEOS_JSON] = encodeVideosJson(current)
            }
        }
    }

    suspend fun deleteImportedVideo(videoId: String) = withContext(Dispatchers.IO) {
        context.miraDataStore.edit { prefs ->
            val current = parseVideosJson(prefs[Keys.IMPORTED_VIDEOS_JSON]).toMutableList()
            val target = current.firstOrNull { it.id == videoId }
            if (target != null) {
                File(videosDirectory, target.fileName).delete()
                current.removeAll { it.id == videoId }
                prefs[Keys.IMPORTED_VIDEOS_JSON] = encodeVideosJson(current)
            }
        }
    }

    fun getVideoFile(videoId: String, videos: List<ImportedVideoAsset>): File? {
        val asset = videos.firstOrNull { it.id == videoId } ?: return null
        val file = File(videosDirectory, asset.fileName)
        return if (file.exists()) file else null
    }

    fun getVideoFileById(videoId: String): File? {
        val matching = videosDirectory.listFiles()?.firstOrNull { it.nameWithoutExtension == videoId }
        return if (matching != null && matching.exists()) matching else null
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    }

    private fun parseVideosJson(jsonStr: String?): List<ImportedVideoAsset> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val videoId = obj.getString("id")
                    val segArr = obj.optJSONArray("segments") ?: JSONArray()
                    val segs = buildList {
                        for (j in 0 until segArr.length()) {
                            val s = segArr.getJSONObject(j)
                            val kwArr = s.optJSONArray("triggerKeywords") ?: JSONArray()
                            val kws = buildList {
                                for (k in 0 until kwArr.length()) {
                                    add(kwArr.getString(k))
                                }
                            }
                            add(
                                VideoActionSegment(
                                    id = s.getString("id"),
                                    videoId = videoId,
                                    role = VideoClipRole.fromWire(s.optString("role", "action")),
                                    title = s.optString("title", "Action"),
                                    description = s.optString("description", ""),
                                    mood = s.optString("mood", "neutral"),
                                    startMs = s.optLong("startMs", 0L),
                                    endMs = s.optLong("endMs", obj.optLong("durationMs", 0L)),
                                    isLoop = s.optBoolean("isLoop", true),
                                    triggerKeywords = kws
                                )
                            )
                        }
                    }
                    add(
                        ImportedVideoAsset(
                            id = videoId,
                            displayName = obj.getString("displayName"),
                            fileName = obj.getString("fileName"),
                            durationMs = obj.optLong("durationMs", 0L),
                            segments = segs,
                            analyzedByAi = obj.optBoolean("analyzedByAi", false),
                            addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeVideosJson(list: List<ImportedVideoAsset>): String {
        val arr = JSONArray()
        list.forEach { video ->
            val segArr = JSONArray()
            video.segments.forEach { seg ->
                segArr.put(
                    JSONObject().apply {
                        put("id", seg.id)
                        put("role", seg.role.wireName)
                        put("title", seg.title)
                        put("description", seg.description)
                        put("mood", seg.mood)
                        put("startMs", seg.startMs)
                        put("endMs", seg.endMs)
                        put("isLoop", seg.isLoop)
                        put("triggerKeywords", JSONArray(seg.triggerKeywords))
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", video.id)
                    put("displayName", video.displayName)
                    put("fileName", video.fileName)
                    put("durationMs", video.durationMs)
                    put("analyzedByAi", video.analyzedByAi)
                    put("addedAt", video.addedAt)
                    put("segments", segArr)
                }
            )
        }
        return arr.toString()
    }
}
