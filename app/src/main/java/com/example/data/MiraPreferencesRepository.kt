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
        val ACTIVE_REALISTIC_IMAGE_PATH = stringPreferencesKey("active_realistic_image_path")
        val CUSTOM_PHOTO_PATH = stringPreferencesKey("custom_photo_path")
        val IMPORTED_CHARACTERS_JSON = stringPreferencesKey("imported_characters_json")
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
    }

    val vrmDirectory: File
        get() = File(context.filesDir, "vrm").apply { if (!exists()) mkdirs() }

    val realisticDirectory: File
        get() = File(context.filesDir, "realistic").apply { if (!exists()) mkdirs() }

    val configFlow: Flow<MiraConfig> = context.miraDataStore.data.map { prefs ->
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
            selectedCharacterId = prefs[Keys.SELECTED_CHARACTER_ID] ?: "realistic_lia",
            activeRealisticImagePath = prefs[Keys.ACTIVE_REALISTIC_IMAGE_PATH] ?: "",
            customPhotoPath = prefs[Keys.CUSTOM_PHOTO_PATH] ?: "",
            importedCharacters = parseCharactersJson(prefs[Keys.IMPORTED_CHARACTERS_JSON]),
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
            it[Keys.ACTIVE_REALISTIC_IMAGE_PATH] = ""
        }
    }

    suspend fun setActiveRealisticImagePath(path: String) {
        context.miraDataStore.edit {
            it[Keys.ACTIVE_REALISTIC_IMAGE_PATH] = path
        }
    }

    suspend fun saveCustomPhotoFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val destFile = File(realisticDirectory, "custom_portrait_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Could not read selected photo.")
            if (destFile.length() < 512) {
                destFile.delete()
                error("Selected image file is empty.")
            }
            context.miraDataStore.edit { prefs ->
                prefs[Keys.CUSTOM_PHOTO_PATH] = destFile.absolutePath
                prefs[Keys.ACTIVE_REALISTIC_IMAGE_PATH] = ""
                prefs[Keys.SELECTED_CHARACTER_ID] = "realistic_custom"
            }
            destFile.absolutePath
        }
    }

    suspend fun saveGeneratedLookBytes(bytes: ByteArray): File = withContext(Dispatchers.IO) {
        // Keep last 3 generated looks only to stay storage-clean
        realisticDirectory.listFiles()?.filter { it.name.startsWith("gen_") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(2)
            ?.forEach { it.delete() }
        val file = File(realisticDirectory, "gen_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { it.write(bytes) }
        context.miraDataStore.edit {
            it[Keys.ACTIVE_REALISTIC_IMAGE_PATH] = file.absolutePath
        }
        file
    }

    suspend fun importVrmFromUri(uri: Uri): Result<VrmCharacterInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "character_${System.currentTimeMillis()}.vrm"
            val displayName = originalName.removeSuffix(".vrm").removeSuffix(".VRM")
            val id = "vrm_${UUID.randomUUID().toString().take(8)}"
            val safeFileName = "$id.vrm"
            val destFile = File(vrmDirectory, safeFileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Could not open selected VRM file.")

            if (destFile.length() < 1024) {
                destFile.delete()
                error("Selected file is empty or invalid.")
            }

            val newChar = VrmCharacterInfo(
                id = id,
                displayName = displayName,
                fileName = safeFileName,
                isBuiltIn = false
            )

            context.miraDataStore.edit { prefs ->
                val current = parseCharactersJson(prefs[Keys.IMPORTED_CHARACTERS_JSON]).toMutableList()
                current.add(newChar)
                prefs[Keys.IMPORTED_CHARACTERS_JSON] = encodeCharactersJson(current)
                prefs[Keys.SELECTED_CHARACTER_ID] = newChar.id
            }
            newChar
        }
    }

    suspend fun deleteImportedCharacter(characterId: String) = withContext(Dispatchers.IO) {
        context.miraDataStore.edit { prefs ->
            val current = parseCharactersJson(prefs[Keys.IMPORTED_CHARACTERS_JSON]).toMutableList()
            val target = current.firstOrNull { it.id == characterId }
            if (target != null) {
                File(vrmDirectory, target.fileName).delete()
                current.removeAll { it.id == characterId }
                prefs[Keys.IMPORTED_CHARACTERS_JSON] = encodeCharactersJson(current)
                if (prefs[Keys.SELECTED_CHARACTER_ID] == characterId) {
                    prefs[Keys.SELECTED_CHARACTER_ID] = "realistic_lia"
                }
            }
        }
    }

    fun getVrmFile(fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(vrmDirectory, fileName)
        return if (file.exists()) file else null
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    }

    private fun parseCharactersJson(jsonStr: String?): List<VrmCharacterInfo> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        VrmCharacterInfo(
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

    private fun encodeCharactersJson(list: List<VrmCharacterInfo>): String {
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
