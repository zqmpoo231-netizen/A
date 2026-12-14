package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiClient
import com.example.automation.AutomationState
import com.example.automation.MiraAccessibilityService
import com.example.automation.MiraAutomationRunner
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.ChatMessage
import com.example.data.MiraConfig
import com.example.data.MiraMode
import com.example.data.MiraPreferencesRepository
import com.example.data.VrmCharacterInfo
import com.example.overlay.MiraOrbService
import com.example.voice.MiraVoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed class ApiKeyValidationState {
    data object Idle : ApiKeyValidationState()
    data object Validating : ApiKeyValidationState()
    data object Valid : ApiKeyValidationState()
    data class Error(val message: String) : ApiKeyValidationState()
}

class MiraViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MiraPreferencesRepository(application)
    private val gemini = GeminiClient()
    val voiceManager = MiraVoiceManager(application)

    private val _isPrefsLoaded = MutableStateFlow(false)
    val isPrefsLoaded: StateFlow<Boolean> = _isPrefsLoaded.asStateFlow()

    val config: StateFlow<MiraConfig> = repo.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MiraConfig()
    )

    init {
        viewModelScope.launch {
            repo.configFlow.collect { cfg ->
                if (!_isPrefsLoaded.value) _isPrefsLoaded.value = true
                voiceManager.setEarpieceMode(cfg.isEarpieceMode)
                voiceManager.setProximityAutoSwitch(cfg.autoEarpieceOnProximity)
            }
        }
    }

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val partialTranscript: StateFlow<String> = voiceManager.partialText
    val micLevel: StateFlow<Float> = voiceManager.micLevel
    val isEarpieceActive: StateFlow<Boolean> = voiceManager.isEarpieceActive
    val automationState: StateFlow<AutomationState> = MiraAutomationRunner.state
    val isAccessibilityConnected: StateFlow<Boolean> = MiraAccessibilityService.isConnected
    val isOrbRunning: StateFlow<Boolean> = MiraOrbService.isOrbRunning

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _currentPose = MutableStateFlow(AvatarPose.IDLE)
    val currentPose: StateFlow<AvatarPose> = _currentPose.asStateFlow()

    private val _currentExpression = MutableStateFlow(AvatarExpression.NEUTRAL)
    val currentExpression: StateFlow<AvatarExpression> = _currentExpression.asStateFlow()

    private val _vrmStatus = MutableStateFlow("Ready")
    val vrmStatus: StateFlow<String> = _vrmStatus.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _apiValidationState = MutableStateFlow<ApiKeyValidationState>(ApiKeyValidationState.Idle)
    val apiValidationState: StateFlow<ApiKeyValidationState> = _apiValidationState.asStateFlow()

    private val _cameraVisionEnabled = MutableStateFlow(false)
    val cameraVisionEnabled: StateFlow<Boolean> = _cameraVisionEnabled.asStateFlow()

    fun getSelectedVrmFile(): File? {
        val cfg = config.value
        val char = cfg.allCharacters.firstOrNull { it.id == cfg.selectedCharacterId } ?: return null
        return if (char.isBuiltIn) null else repo.getVrmFile(char.fileName)
    }

    fun validateAndSaveApiKey(rawKey: String, onSaved: () -> Unit) {
        val trimmed = rawKey.trim()
        if (trimmed.isBlank()) {
            _apiValidationState.value = ApiKeyValidationState.Error("অনুগ্রহ করে Gemini API Key পেস্ট করুন।")
            return
        }
        viewModelScope.launch {
            _apiValidationState.value = ApiKeyValidationState.Validating
            val res = gemini.validateApiKey(trimmed)
            res.onSuccess {
                repo.saveApiKey(trimmed)
                _apiValidationState.value = ApiKeyValidationState.Valid
                onSaved()
            }.onFailure { err ->
                _apiValidationState.value = ApiKeyValidationState.Error(
                    err.localizedMessage ?: "API Key যাচাই করা যায়নি।"
                )
            }
        }
    }

    fun saveApiKeyDirectly(rawKey: String) {
        viewModelScope.launch {
            repo.saveApiKey(rawKey.trim())
            _statusBanner.value = "API Key সেভ হয়েছে।"
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repo.completeOnboarding()
        }
    }

    fun toggleCameraVision() {
        _cameraVisionEnabled.value = !_cameraVisionEnabled.value
    }

    fun setCameraVision(enabled: Boolean) {
        _cameraVisionEnabled.value = enabled
    }

    fun setPose(pose: AvatarPose) {
        _currentPose.value = pose
    }

    fun setExpression(expression: AvatarExpression) {
        _currentExpression.value = expression
    }

    fun onVrmStatusChanged(status: String, message: String) {
        _vrmStatus.value = when (status) {
            "vrm_ready" -> "3D VRM Active"
            "fallback_ready" -> "3D Mira Ready"
            "loading" -> "Loading VRM..."
            "error" -> "VRM Error: $message"
            else -> message
        }
    }

    fun startVoiceInput(cameraBitmapProvider: (() -> Bitmap?)? = null) {
        if (isListening.value) {
            voiceManager.stopListening()
            return
        }
        _statusBanner.value = null
        voiceManager.startListening(
            languageTag = "bn-BD",
            onResult = { spoken ->
                sendMessage(spoken, cameraBitmapProvider?.invoke())
            },
            onError = { errMsg ->
                _statusBanner.value = errMsg
            }
        )
    }

    fun sendMessage(text: String, cameraSnapshot: Bitmap? = null) {
        val clean = text.trim()
        if (clean.isBlank() || _isThinking.value) return

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = clean
        )
        _messages.value = _messages.value + userMsg
        _statusBanner.value = null

        viewModelScope.launch {
            _isThinking.value = true
            _currentPose.value = AvatarPose.THINK

            val cfg = config.value
            val result = gemini.chatWithMira(
                config = cfg,
                history = _messages.value.dropLast(1),
                userMessage = clean,
                cameraSnapshot = cameraSnapshot
            )

            _isThinking.value = false
            result.onSuccess { res ->
                res.pose?.let { _currentPose.value = it } ?: run {
                    _currentPose.value = AvatarPose.IDLE
                }
                res.expression?.let { _currentExpression.value = it }

                val aiMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = res.cleanReply,
                    poseApplied = res.pose,
                    searchSources = res.searchSources,
                    automationTask = res.automationGoal
                )
                _messages.value = _messages.value + aiMsg

                if (cfg.enableAutoSpeak) {
                    val spokenText = sanitizeForSpeech(res.cleanReply)
                    if (spokenText.isNotBlank()) {
                        voiceManager.speak(
                            text = spokenText,
                            pitch = cfg.voicePitch,
                            speed = cfg.voiceSpeed
                        )
                    }
                }

                if (!res.automationGoal.isNullOrBlank()) {
                    startAutomationTask(res.automationGoal)
                }
            }.onFailure { err ->
                _currentPose.value = AvatarPose.IDLE
                _currentExpression.value = AvatarExpression.SAD
                _statusBanner.value = err.localizedMessage ?: "Gemini থেকে উত্তর পাওয়া যায়নি।"
            }
        }
    }

    fun startAutomationTask(goal: String) {
        val cfg = config.value
        MiraAutomationRunner.startTask(
            goal = goal,
            apiKey = cfg.apiKey,
            model = cfg.selectedModel
        ) { summary ->
            if (cfg.enableAutoSpeak) {
                voiceManager.speak(summary, cfg.voicePitch, cfg.voiceSpeed)
            }
        }
    }

    fun stopAutomationTask() {
        MiraAutomationRunner.stopTask()
    }

    fun selectMode(mode: MiraMode) {
        viewModelScope.launch {
            repo.setSelectedMode(mode)
            _statusBanner.value = "${mode.title} চালু হয়েছে।"
        }
    }

    fun confirmAge18(confirmed: Boolean) {
        viewModelScope.launch {
            repo.confirmAge18(confirmed)
            if (confirmed) {
                repo.setSelectedMode(MiraMode.PRIVATE_18_MODE)
                _statusBanner.value = "Private Mode (18+) চালু হয়েছে।"
            }
        }
    }

    fun saveCustomModeFields(userName: String, relationship: String, description: String) {
        viewModelScope.launch {
            repo.updateCustomModeFields(userName, relationship, description)
            repo.setSelectedMode(MiraMode.CUSTOM_MODE)
            _statusBanner.value = "Custom Mode প্রোফাইল সেভ হয়েছে।"
        }
    }

    fun saveSystemPrompt(mode: MiraMode, prompt: String) {
        viewModelScope.launch {
            repo.updateSystemPrompt(mode, prompt)
            _statusBanner.value = "${mode.title} সিস্টেম প্রম্পট আপডেট হয়েছে।"
        }
    }

    fun importVrmUri(uri: Uri) {
        viewModelScope.launch {
            _vrmStatus.value = "Importing VRM..."
            val res = repo.importVrmFromUri(uri)
            res.onSuccess { char ->
                _statusBanner.value = "${char.displayName} লোড হয়েছে!"
            }.onFailure { err ->
                _statusBanner.value = "VRM ইমপোর্ট ব্যর্থ: ${err.localizedMessage}"
                _vrmStatus.value = "Import Failed"
            }
        }
    }

    fun selectCharacter(character: VrmCharacterInfo) {
        viewModelScope.launch {
            repo.selectCharacter(character.id)
        }
    }

    fun deleteCharacter(characterId: String) {
        viewModelScope.launch {
            repo.deleteImportedCharacter(characterId)
        }
    }

    fun updateVoiceAndSearchSettings(
        enableLiveSearch: Boolean,
        enableAutoSpeak: Boolean,
        voicePitch: Float,
        voiceSpeed: Float,
        selectedModel: String
    ) {
        viewModelScope.launch {
            repo.updateVoiceAndSearchSettings(
                enableLiveSearch = enableLiveSearch,
                enableAutoSpeak = enableAutoSpeak,
                voicePitch = voicePitch,
                voiceSpeed = voiceSpeed,
                selectedModel = selectedModel
            )
            _statusBanner.value = "সেটিংস সেভ হয়েছে।"
        }
    }

    fun toggleEarpieceMode() {
        val next = !config.value.isEarpieceMode
        voiceManager.setEarpieceMode(next)
        viewModelScope.launch {
            repo.setEarpieceMode(next)
            _statusBanner.value = if (next) {
                "কানের স্পিকার (Earpiece) চালু হয়েছে — ফোন কানে ধরে কথা বলুন"
            } else {
                "লাউডস্পিকার (Loudspeaker) চালু হয়েছে"
            }
        }
    }

    fun setAutoEarpieceOnProximity(enabled: Boolean) {
        voiceManager.setProximityAutoSwitch(enabled)
        viewModelScope.launch {
            repo.setAutoEarpieceOnProximity(enabled)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun clearChat() {
        _messages.value = emptyList()
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("\\*[^*]+\\*"), " ")
            .replace("~", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }
}
