package com.example.data

import android.content.Context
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
        val SELECTED_CHARACTER_ID = stringPreferencesKey("selected_character_id")
        val IMPORTED_GLB_CHARACTERS_JSON = stringPreferencesKey("imported_glb_characters_json")
        val ENABLE_LIVE_SEARCH = booleanPreferencesKey("enable_live_search")
        val ENABLE_AUTO_SPEAK = booleanPreferencesKey("enable_auto_speak")
        val IS_EARPIECE_MODE = booleanPreferencesKey("is_earpiece_mode")
        val AUTO_EARPIECE_PROXIMITY = booleanPreferencesKey("auto_earpiece_proximity")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val SWEET_VOICE = stringPreferencesKey("sweet_voice")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val RESOLVED_CHAT_MODEL = stringPreferencesKey("resolved_chat_model")
        val RESOLVED_LIVE_MODEL = stringPreferencesKey("resolved_live_model")
        val AVATAR_FRAMING = stringPreferencesKey("avatar_framing")
    }

    val glbDirectory: File
        get() = File(context.filesDir, "glb").apply { if (!exists()) mkdirs() }

    val configFlow: Flow<MiraConfig> = context.miraDataStore.data.map { prefs ->
        val imported = parseCharactersJson(prefs[Keys.IMPORTED_GLB_CHARACTERS_JSON])
        val savedId = prefs[Keys.SELECTED_CHARACTER_ID] ?: "orb_only"
        val validId = if (savedId == "orb_only" || imported.any { it.id == savedId }) {
            savedId
        } else {
            "orb_only"
        }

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
            customSystemPrompt = prefs[Keys.CUSTOM_SYSTEM_PROMPT] ?: SystemPrompts.DEFAULT_CUSTOM_SYSTEM_PROMPT,
            customUserName = prefs[Keys.CUSTOM_USER_NAME] ?: "",
            customRelationship = prefs[Keys.CUSTOM_RELATIONSHIP] ?: "",
            customDescription = prefs[Keys.CUSTOM_DESCRIPTION] ?: "",
            isAge18Confirmed = prefs[Keys.AGE_18_CONFIRMED] ?: false,
            selectedCharacterId = validId,
            importedCharacters = imported,
            enableLiveSearch = prefs[Keys.ENABLE_LIVE_SEARCH] ?: true,
            enableAutoSpeak = prefs[Keys.ENABLE_AUTO_SPEAK] ?: true,
            isEarpieceMode = prefs[Keys.IS_EARPIECE_MODE] ?: false,
            autoEarpieceOnProximity = prefs[Keys.AUTO_EARPIECE_PROXIMITY] ?: false,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.12f,
            voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 0.9f,
            sweetVoice = MiraSweetVoice.fromApiName(prefs[Keys.SWEET_VOICE]),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedModel = prefs[Keys.SELECTED_MODEL] ?: "auto",
            resolvedChatModel = prefs[Keys.RESOLVED_CHAT_MODEL] ?: "",
            resolvedLiveModel = prefs[Keys.RESOLVED_LIVE_MODEL] ?: "",
            avatarFraming = prefs[Keys.AVATAR_FRAMING] ?: "full"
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

    suspend fun selectCharacter(characterId: String) {
        context.miraDataStore.edit {
            it[Keys.SELECTED_CHARACTER_ID] = characterId
        }
    }

    suspend fun setAvatarFraming(framing: String) {
        val valid = if (framing == "half") "half" else "full"
        context.miraDataStore.edit {
            it[Keys.AVATAR_FRAMING] = valid
        }
    }

    suspend fun importGlbFromUri(uri: Uri): Result<CharacterModelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "character_${System.currentTimeMillis()}.glb"
            val displayName = originalName
                .removeSuffix(".glb")
                .removeSuffix(".GLB")
                .removeSuffix(".gltf")
                .removeSuffix(".GLTF")
            val id = "glb_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = "$id.glb"
            val destFile = File(glbDirectory, safeFileName)

            if (originalName.endsWith(".usdz", ignoreCase = true) ||
                originalName.endsWith(".fbx", ignoreCase = true) ||
                originalName.endsWith(".obj", ignoreCase = true)
            ) {
                error("শুধুমাত্র .glb ফাইল কাজ করবে (.usdz বা অন্য ফরম্যাট নয়)।")
            }

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("ফাইলটি ওপেন করা যায়নি।")

            if (destFile.length() < 1024) {
                destFile.delete()
                error("ফাইলটি অসম্পূর্ণ বা খালি।")
            }

            val header = ByteArray(4)
            val readHeader = destFile.inputStream().use { it.read(header) }
            val isGlbMagic = readHeader == 4 &&
                header[0] == 'g'.code.toByte() &&
                header[1] == 'l'.code.toByte() &&
                header[2] == 'T'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            val isGltfJson = readHeader >= 1 && header[0] == '{'.code.toByte()
            if (!isGlbMagic && !isGltfJson) {
                destFile.delete()
                error("এটি সঠিক .glb ৩ডি ফাইল নয়। অনুগ্রহ করে .glb ফরম্যাটের ফাইল দিন।")
            }

            // Clean old unused files in realistic/vrm folders if present
            File(context.filesDir, "realistic").deleteRecursively()
            File(context.filesDir, "vrm").deleteRecursively()

            val newChar = CharacterModelInfo(
                id = id,
                displayName = displayName.ifBlank { "Realistic 3D Mira" },
                fileName = safeFileName,
                isBuiltIn = false
            )

            context.miraDataStore.edit { prefs ->
                val current = parseCharactersJson(prefs[Keys.IMPORTED_GLB_CHARACTERS_JSON]).toMutableList()
                current.add(newChar)
                prefs[Keys.IMPORTED_GLB_CHARACTERS_JSON] = encodeCharactersJson(current)
                prefs[Keys.SELECTED_CHARACTER_ID] = newChar.id
            }
            newChar
        }
    }

    suspend fun deleteImportedCharacter(characterId: String) = withContext(Dispatchers.IO) {
        context.miraDataStore.edit { prefs ->
            val current = parseCharactersJson(prefs[Keys.IMPORTED_GLB_CHARACTERS_JSON]).toMutableList()
            val target = current.firstOrNull { it.id == characterId }
            if (target != null) {
                File(glbDirectory, target.fileName).delete()
                current.removeAll { it.id == characterId }
                prefs[Keys.IMPORTED_GLB_CHARACTERS_JSON] = encodeCharactersJson(current)
                if (prefs[Keys.SELECTED_CHARACTER_ID] == characterId) {
                    prefs[Keys.SELECTED_CHARACTER_ID] = "orb_only"
                }
            }
        }
    }

    fun getGlbFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(glbDirectory, fileName)
        return if (file.exists()) file else null
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    }

    private fun parseCharactersJson(jsonStr: String?): List<CharacterModelInfo> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        CharacterModelInfo(
                            id = obj.getString("id"),
                            displayName = obj.getString("displayName"),
                            fileName = obj.getString("fileName"),
                            isBuiltIn = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCharactersJson(list: List<CharacterModelInfo>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("displayName", item.displayName)
                    put("fileName", item.fileName)
                }
            )
        }
        return arr.toString()
    }
}
