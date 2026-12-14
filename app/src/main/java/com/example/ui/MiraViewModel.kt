package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.GeminiClient
import com.example.ai.GeminiLiveCallClient
import com.example.ai.LiveCallCallbacks
import com.example.ai.LiveCallStatus
import com.example.automation.AutomationState
import com.example.automation.MiraAccessibilityService
import com.example.automation.MiraAutomationRunner
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.ChatMessage
import com.example.data.LookIntentParser
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraMemoryManager
import com.example.data.MiraMode
import com.example.data.MiraOrbStyle
import com.example.data.MiraPreferencesRepository
import com.example.data.MiraResponseStyle
import com.example.data.MiraSweetVoice
import com.example.data.MiraThemeStyle
import com.example.data.PoseIntentParser
import com.example.data.SystemPrompts
import com.example.data.VrmCharacterInfo
import com.example.overlay.MiraOrbService
import com.example.voice.MiraVoiceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val memoryManager = MiraMemoryManager(application)
    private val gemini = GeminiClient()
    val voiceManager = MiraVoiceManager(application)

    private val _isPrefsLoaded = MutableStateFlow(false)
    val isPrefsLoaded: StateFlow<Boolean> = _isPrefsLoaded.asStateFlow()

    val config: StateFlow<MiraConfig> = repo.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MiraConfig()
    )

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _memoryFacts = MutableStateFlow<List<MemoryFact>>(emptyList())
    val memoryFacts: StateFlow<List<MemoryFact>> = _memoryFacts.asStateFlow()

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

    private val _previewingVoice = MutableStateFlow<MiraSweetVoice?>(null)
    val previewingVoice: StateFlow<MiraSweetVoice?> = _previewingVoice.asStateFlow()

    private val _isGeneratingLook = MutableStateFlow(false)
    val isGeneratingLook: StateFlow<Boolean> = _isGeneratingLook.asStateFlow()

    private var lastLookTriggerMs = 0L

    private val _isContinuousFallbackCall = MutableStateFlow(false)
    private var activeCameraProvider: (() -> Bitmap?)? = null

    private val liveCallClient = GeminiLiveCallClient(
        context = application,
        callbacks = object : LiveCallCallbacks {
            override fun onUserTranscript(text: String) {
                viewModelScope.launch {
                    appendAndSaveMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            isUser = true,
                            text = text
                        )
                    )
                }
            }

            override fun onMiraTranscript(text: String) {
                viewModelScope.launch {
                    appendAndSaveMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = text,
                            poseApplied = _currentPose.value
                        )
                    )
                }
            }

            override fun onPoseCommand(pose: AvatarPose, expression: AvatarExpression?) {
                _currentPose.value = pose
                expression?.let { _currentExpression.value = it }
            }

            override fun onChangeLookCommand(lookPrompt: String) {
                triggerLookChange(lookPrompt)
            }

            override fun onPhoneTaskCommand(goal: String) {
                viewModelScope.launch {
                    startAutomationTask(goal)
                }
            }

            override fun onSaveMemoryCommand(fact: String) {
                viewModelScope.launch {
                    _memoryFacts.value = memoryManager.addMemoryFact(fact)
                }
            }

            override fun onFallbackRequired(reason: String) {
                viewModelScope.launch {
                    _isContinuousFallbackCall.value = true
                    _statusBanner.value = null
                    val cfg = config.value
                    val greeting = when (cfg.selectedLanguage) {
                        MiraLanguage.BENGALI -> "হ্যালো জান! কেমন আছো? কথা বলো, আমি শুনছি।"
                        MiraLanguage.HINDI -> "हेलो जान! कैसे हो? बोलो, मैं सुन रही हूँ।"
                    }
                    speakWithSweetFallback(cfg, greeting) {
                        if (_isContinuousFallbackCall.value) {
                            startContinuousFallbackTurn()
                        }
                    }
                }
            }

            override fun onCallError(message: String) {
                viewModelScope.launch {
                    _isContinuousFallbackCall.value = false
                    _statusBanner.value = message
                }
            }
        }
    )

    val callStatus: StateFlow<LiveCallStatus> = liveCallClient.callStatus
    val isLiveCallActive: StateFlow<Boolean> = combine(
        liveCallClient.callStatus,
        _isContinuousFallbackCall
    ) { wsStatus, fallbackActive ->
        fallbackActive || wsStatus != LiveCallStatus.IDLE
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isMicMuted: StateFlow<Boolean> = liveCallClient.isMicMuted
    val liveCaption: StateFlow<String> = liveCallClient.liveCaption

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = combine(
        voiceManager.isSpeaking,
        liveCallClient.isAiSpeaking
    ) { ttsSpeak, liveSpeak ->
        ttsSpeak || liveSpeak
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val speechIntensity: StateFlow<Float> = combine(
        voiceManager.isSpeaking,
        liveCallClient.aiVoiceLevel
    ) { ttsSpeak, liveLevel ->
        when {
            liveLevel > 0.05f -> liveLevel
            ttsSpeak -> 0.85f
            else -> 0f
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0f)

    val partialTranscript: StateFlow<String> = voiceManager.partialText
    val micLevel: StateFlow<Float> = combine(
        voiceManager.micLevel,
        liveCallClient.userMicLevel
    ) { sttLevel, liveMic ->
        maxOf(sttLevel, liveMic)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0f)

    val isEarpieceActive: StateFlow<Boolean> = voiceManager.isEarpieceActive
    val automationState: StateFlow<AutomationState> = MiraAutomationRunner.state
    val isAccessibilityConnected: StateFlow<Boolean> = MiraAccessibilityService.isConnected
    val isOrbRunning: StateFlow<Boolean> = MiraOrbService.isOrbRunning

    init {
        viewModelScope.launch {
            _messages.value = memoryManager.loadChatHistory()
            _memoryFacts.value = memoryManager.loadMemoryFacts()
            repo.configFlow.collect { cfg ->
                if (!_isPrefsLoaded.value) _isPrefsLoaded.value = true
                voiceManager.setEarpieceMode(cfg.isEarpieceMode)
                voiceManager.setProximityAutoSwitch(cfg.autoEarpieceOnProximity)
                liveCallClient.updateEarpieceRouting(cfg.isEarpieceMode)
            }
        }
    }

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
            res.onSuccess { discovered ->
                repo.saveApiKey(trimmed)
                repo.saveResolvedModels(
                    chatModel = discovered.chatModels.firstOrNull().orEmpty(),
                    liveModel = discovered.liveModels.firstOrNull().orEmpty()
                )
                _apiValidationState.value = ApiKeyValidationState.Valid
                onSaved()
            }.onFailure { err ->
                _apiValidationState.value = ApiKeyValidationState.Error(
                    err.localizedMessage ?: "API Key যাচাই করা যায়নি।"
                )
            }
        }
    }

    fun refreshAvailableModels() {
        val key = config.value.apiKey
        if (key.isBlank()) return
        viewModelScope.launch {
            val res = gemini.discoverModels(key, forceRefresh = true)
            res.onSuccess { discovered ->
                val chat = discovered.chatModels.firstOrNull().orEmpty()
                val live = discovered.liveModels.firstOrNull().orEmpty()
                repo.saveResolvedModels(chat, live)
                _statusBanner.value = "মডেল আপডেট হয়েছে: ${chat.ifBlank { "Auto" }} / ${live.ifBlank { "Continuous" }}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "মডেল লোড করা যায়নি।"
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { repo.completeOnboarding() }
    }

    fun setCameraVision(enabled: Boolean) {
        _cameraVisionEnabled.value = enabled
        if (!enabled) activeCameraProvider = null
    }

    fun registerCameraSnapshotProvider(provider: (() -> Bitmap?)?) {
        activeCameraProvider = provider
    }

    fun setPose(pose: AvatarPose) {
        _currentPose.value = pose
    }

    fun setExpression(expression: AvatarExpression) {
        _currentExpression.value = expression
    }

    fun onVrmStatusChanged(status: String, message: String) {
        if (status == "pose_reset") {
            _currentPose.value = AvatarPose.IDLE
            return
        }
        _vrmStatus.value = when (status) {
            "vrm_ready" -> "3D VRM Active"
            "fallback_ready" -> "3D Mira Ready"
            "loading" -> "Loading VRM..."
            "error" -> "VRM Error: $message"
            else -> message
        }
    }

    fun toggleLiveCall(cameraProvider: (() -> Bitmap?)? = null) {
        if (cameraProvider != null) activeCameraProvider = cameraProvider
        if (isLiveCallActive.value) {
            endLiveCall()
        } else {
            startLiveCall()
        }
    }

    fun startLiveCall() {
        val cfg = config.value
        if (cfg.apiKey.isBlank()) {
            _statusBanner.value = "প্রথমে Settings থেকে Gemini API Key দিন।"
            return
        }
        _statusBanner.value = null
        voiceManager.stopSpeaking()
        voiceManager.stopListening()
        _isContinuousFallbackCall.value = false

        viewModelScope.launch {
            val discovered = gemini.discoverModels(cfg.apiKey).getOrNull()
            if (discovered != null) {
                repo.saveResolvedModels(
                    chatModel = discovered.chatModels.firstOrNull().orEmpty(),
                    liveModel = discovered.liveModels.firstOrNull().orEmpty()
                )
            }

            val preferredLive = buildList {
                if (cfg.resolvedLiveModel.isNotBlank()) add(cfg.resolvedLiveModel)
                discovered?.liveModels?.let { addAll(it) }
            }.distinct()

            val systemPrompt = SystemPrompts.buildConversationSystemPrompt(
                config = cfg,
                longTermMemories = _memoryFacts.value,
                recentMessages = _messages.value,
                isLiveVoiceCall = true
            )

            liveCallClient.startLiveSession(
                apiKey = cfg.apiKey,
                preferredLiveModels = preferredLive,
                systemPrompt = systemPrompt,
                voiceName = cfg.sweetVoice.apiVoiceName,
                language = cfg.selectedLanguage,
                enableSearch = cfg.enableLiveSearch,
                earpieceMode = cfg.isEarpieceMode,
                voiceVolume = cfg.voiceVolume
            )
        }
    }

    fun endLiveCall() {
        _isContinuousFallbackCall.value = false
        liveCallClient.stopSession()
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _currentPose.value = AvatarPose.IDLE
        _currentExpression.value = AvatarExpression.NEUTRAL
    }

    fun toggleCallMute() {
        liveCallClient.setMicMuted(!isMicMuted.value)
    }

    fun pushLiveCameraFrameIfReady() {
        if (!cameraVisionEnabled.value) return
        if (callStatus.value != LiveCallStatus.CONNECTED_LIVE) return
        val bmp = activeCameraProvider?.invoke() ?: return
        liveCallClient.sendVideoFrame(bmp)
    }

    private fun startContinuousFallbackTurn() {
        if (!_isContinuousFallbackCall.value) return
        if (liveCallClient.isMicMuted.value) {
            viewModelScope.launch {
                delay(600)
                if (_isContinuousFallbackCall.value) startContinuousFallbackTurn()
            }
            return
        }
        val langTag = config.value.selectedLanguage.bcp47
        voiceManager.startListening(
            languageTag = langTag,
            onResult = { spoken ->
                if (_isContinuousFallbackCall.value) {
                    sendMessageInternal(
                        text = spoken,
                        cameraSnapshot = activeCameraProvider?.invoke(),
                        continueLoopAfterSpeak = true
                    )
                }
            },
            onError = { _ ->
                if (_isContinuousFallbackCall.value) {
                    viewModelScope.launch {
                        delay(500)
                        if (_isContinuousFallbackCall.value) startContinuousFallbackTurn()
                    }
                }
            }
        )
    }

    fun sendMessage(text: String, cameraSnapshot: Bitmap? = null) {
        val clean = text.trim()
        if (clean.isBlank()) return
        PoseIntentParser.detectPoseFromText(clean)?.let { (pose, expr) ->
            _currentPose.value = pose
            expr?.let { _currentExpression.value = it }
        }
        if (LookIntentParser.isResetLook(clean)) {
            resetRealisticLook()
        } else {
            LookIntentParser.detectLookChangeRequest(clean)?.let { lookReq ->
                triggerLookChange(lookReq)
            }
        }
        if (isLiveCallActive.value && callStatus.value == LiveCallStatus.CONNECTED_LIVE) {
            viewModelScope.launch {
                appendAndSaveMessage(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = true,
                        text = clean
                    )
                )
            }
            liveCallClient.sendTextDuringCall(clean)
            return
        }
        sendMessageInternal(clean, cameraSnapshot, continueLoopAfterSpeak = false)
    }

    private fun sendMessageInternal(
        text: String,
        cameraSnapshot: Bitmap?,
        continueLoopAfterSpeak: Boolean
    ) {
        val clean = text.trim()
        if (clean.isBlank() || _isThinking.value) return

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = clean
        )
        viewModelScope.launch {
            appendAndSaveMessage(userMsg)
            _statusBanner.value = null
            _isThinking.value = true
            _currentPose.value = AvatarPose.THINK

            val cfg = config.value
            val result = gemini.chatWithMira(
                config = cfg,
                history = _messages.value.dropLast(1),
                memories = _memoryFacts.value,
                userMessage = clean,
                cameraSnapshot = cameraSnapshot,
                onModelsResolved = { chat, live ->
                    viewModelScope.launch { repo.saveResolvedModels(chat, live) }
                }
            )

            _isThinking.value = false
            result.onSuccess { res ->
                res.pose?.let { _currentPose.value = it }
                res.expression?.let { _currentExpression.value = it }
                res.lookPrompt?.let { triggerLookChange(it) }

                if (res.rememberFacts.isNotEmpty()) {
                    var updated = _memoryFacts.value
                    res.rememberFacts.forEach { fact ->
                        updated = memoryManager.addMemoryFact(fact)
                    }
                    _memoryFacts.value = updated
                }

                val aiMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = res.cleanReply,
                    poseApplied = res.pose,
                    searchSources = res.searchSources,
                    automationTask = res.automationGoal
                )
                appendAndSaveMessage(aiMsg)

                val shouldSpeak = cfg.enableAutoSpeak || continueLoopAfterSpeak
                if (shouldSpeak) {
                    val spokenText = sanitizeForSpeech(res.cleanReply)
                    if (spokenText.isNotBlank()) {
                        speakWithSweetFallback(cfg, spokenText) {
                            if (continueLoopAfterSpeak && _isContinuousFallbackCall.value) {
                                viewModelScope.launch {
                                    delay(220)
                                    startContinuousFallbackTurn()
                                }
                            }
                        }
                    } else if (continueLoopAfterSpeak && _isContinuousFallbackCall.value) {
                        startContinuousFallbackTurn()
                    }
                } else if (continueLoopAfterSpeak && _isContinuousFallbackCall.value) {
                    startContinuousFallbackTurn()
                }

                if (!res.automationGoal.isNullOrBlank()) {
                    startAutomationTask(res.automationGoal)
                }
            }.onFailure { err ->
                _currentPose.value = AvatarPose.IDLE
                _currentExpression.value = AvatarExpression.SAD
                _statusBanner.value = err.localizedMessage ?: "Gemini থেকে উত্তর পাওয়া যায়নি।"
                if (continueLoopAfterSpeak && _isContinuousFallbackCall.value) {
                    delay(1200)
                    startContinuousFallbackTurn()
                }
            }
        }
    }

    private suspend fun appendAndSaveMessage(msg: ChatMessage) {
        val updated = (_messages.value + msg).takeLast(120)
        _messages.value = updated
        memoryManager.saveChatHistory(updated)
    }

    fun addManualMemory(fact: String) {
        if (fact.isBlank()) return
        viewModelScope.launch {
            _memoryFacts.value = memoryManager.addMemoryFact(fact)
            _statusBanner.value = "মেমোরি সেভ হয়েছে।"
        }
    }

    fun deleteMemoryFact(id: String) {
        viewModelScope.launch {
            _memoryFacts.value = memoryManager.deleteMemoryFact(id)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryManager.clearAllMemories()
            _memoryFacts.value = emptyList()
            _statusBanner.value = "সব লং-টার্ম মেমোরি মুছে ফেলা হয়েছে।"
        }
    }

    fun startAutomationTask(goal: String) {
        val cfg = config.value
        val preferred = cfg.resolvedChatModel.ifBlank { cfg.selectedModel }
        MiraAutomationRunner.startTask(
            goal = goal,
            apiKey = cfg.apiKey,
            model = preferred
        ) { summary ->
            if (cfg.enableAutoSpeak && !isLiveCallActive.value) {
                voiceManager.speak(
                    text = summary,
                    pitch = cfg.voicePitch,
                    speed = cfg.voiceSpeed,
                    languageTag = cfg.selectedLanguage.bcp47
                )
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
            _statusBanner.value = "${mode.title} সিস্টম প্রম্পট আপডেট হয়েছে।"
        }
    }

    fun setSweetVoice(voice: MiraSweetVoice) {
        viewModelScope.launch {
            repo.setSweetVoice(voice)
        }
    }

    fun previewSweetVoice(voice: MiraSweetVoice) {
        if (_previewingVoice.value == voice) {
            voiceManager.stopSpeaking()
            _previewingVoice.value = null
            return
        }
        val cfg = config.value
        val name = cfg.assistantName.ifBlank { "Mira" }
        val sampleLine = when (cfg.selectedLanguage) {
            MiraLanguage.BENGALI -> "হ্যালো! আমি $name। আমার কণ্ঠ কি তোমার ভালো লাগছে?"
            MiraLanguage.HINDI -> "हेलो! मैं $name हूँ। मेरी आवाज़ तुम्हें कैसी लगी?"
        }
        voiceManager.stopSpeaking()
        _previewingVoice.value = voice
        viewModelScope.launch {
            val pcm = if (cfg.apiKey.isNotBlank()) {
                gemini.synthesizeSweetSpeech(
                    apiKey = cfg.apiKey,
                    text = sampleLine,
                    voiceName = voice.apiVoiceName
                ).getOrNull()
            } else null

            if (pcm != null && pcm.isNotEmpty()) {
                voiceManager.playPcm24k(
                    pcmBytes = pcm,
                    volume = cfg.voiceVolume,
                    onDone = {
                        if (_previewingVoice.value == voice) _previewingVoice.value = null
                    }
                )
            } else {
                voiceManager.speak(
                    text = sampleLine,
                    pitch = cfg.voicePitch,
                    speed = cfg.voiceSpeed,
                    languageTag = cfg.selectedLanguage.bcp47,
                    onDone = {
                        if (_previewingVoice.value == voice) _previewingVoice.value = null
                    }
                )
            }
        }
    }

    fun setAssistantName(name: String) {
        viewModelScope.launch { repo.setAssistantName(name) }
    }

    fun setSelectedLanguage(language: MiraLanguage) {
        viewModelScope.launch { repo.setSelectedLanguage(language) }
    }

    fun setResponseStyle(style: MiraResponseStyle) {
        viewModelScope.launch { repo.setResponseStyle(style) }
    }

    fun setOrbStyle(style: MiraOrbStyle) {
        viewModelScope.launch { repo.setOrbStyle(style) }
    }

    fun setThemeStyle(style: MiraThemeStyle) {
        viewModelScope.launch { repo.setThemeStyle(style) }
    }

    fun setReduceMotion(reduce: Boolean) {
        viewModelScope.launch { repo.setReduceMotion(reduce) }
    }

    fun setListenOnOpen(listen: Boolean) {
        viewModelScope.launch { repo.setListenOnOpen(listen) }
    }

    fun setVoiceVolume(volume: Float) {
        val clamped = volume.coerceIn(0.2f, 1.0f)
        liveCallClient.updateVoiceVolume(clamped)
        viewModelScope.launch { repo.setVoiceVolume(clamped) }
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

    fun importCustomPhotoUri(uri: Uri) {
        viewModelScope.launch {
            val res = repo.saveCustomPhotoFromUri(uri)
            res.onSuccess {
                _statusBanner.value = "আপনার রিয়ালিস্টিক ছবি সেট হয়েছে!"
            }.onFailure { err ->
                _statusBanner.value = "ছবি সেট করা যায়নি: ${err.localizedMessage}"
            }
        }
    }

    fun resetRealisticLook() {
        viewModelScope.launch {
            repo.setActiveRealisticImagePath("")
        }
    }

    fun triggerLookChange(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank()) return
        if (LookIntentParser.isResetLook(prompt) || prompt.equals("reset", ignoreCase = true)) {
            resetRealisticLook()
            return
        }
        val cfg = config.value
        if (cfg.apiKey.isBlank()) return
        val now = System.currentTimeMillis()
        if (_isGeneratingLook.value || (now - lastLookTriggerMs < 9000L)) return
        lastLookTriggerMs = now

        viewModelScope.launch {
            _isGeneratingLook.value = true
            try {
                if (!cfg.isRealisticMode) {
                    repo.selectCharacter("realistic_lia")
                }
                val baseBitmap = withContext(Dispatchers.IO) {
                    decodeBaseRealisticBitmap(cfg)
                } ?: return@launch

                val res = gemini.generateRealisticLook(
                    apiKey = cfg.apiKey,
                    baseBitmap = baseBitmap,
                    lookInstruction = prompt
                )
                res.onSuccess { bytes ->
                    repo.saveGeneratedLookBytes(bytes)
                }.onFailure { err ->
                    _statusBanner.value = "লুক পরিবর্তন ব্যর্থ: ${err.localizedMessage ?: "মডেল পাওয়া যায়নি"}"
                }
            } finally {
                _isGeneratingLook.value = false
            }
        }
    }

    private fun decodeBaseRealisticBitmap(cfg: MiraConfig): Bitmap? {
        if (cfg.selectedCharacterId == "realistic_custom" && cfg.customPhotoPath.isNotBlank()) {
            val customFile = File(cfg.customPhotoPath)
            if (customFile.exists()) {
                BitmapFactory.decodeFile(customFile.absolutePath)?.let { return it }
            }
        }
        val resId = if (cfg.selectedCharacterId == "realistic_saree") {
            R.drawable.img_mira_realistic_saree_1797266923090
        } else {
            R.drawable.img_mira_realistic_default_1797266921415
        }
        return BitmapFactory.decodeResource(getApplication<Application>().resources, resId)
    }

    fun selectCharacter(character: VrmCharacterInfo) {
        viewModelScope.launch { repo.selectCharacter(character.id) }
    }

    fun deleteCharacter(characterId: String) {
        viewModelScope.launch { repo.deleteImportedCharacter(characterId) }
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
        }
    }

    fun toggleEarpieceMode() {
        val next = !config.value.isEarpieceMode
        voiceManager.setEarpieceMode(next)
        liveCallClient.updateEarpieceRouting(next)
        viewModelScope.launch {
            repo.setEarpieceMode(next)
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
        viewModelScope.launch {
            memoryManager.clearChatHistory()
            _messages.value = emptyList()
            _statusBanner.value = "চ্যাট হিস্ট্রি মুছে ফেলা হয়েছে।"
        }
    }

    private fun speakWithSweetFallback(
        cfg: MiraConfig,
        spokenText: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val ttsPcm = if (cfg.apiKey.isNotBlank()) {
                gemini.synthesizeSweetSpeech(
                    apiKey = cfg.apiKey,
                    text = spokenText,
                    voiceName = cfg.sweetVoice.apiVoiceName
                ).getOrNull()
            } else null

            if (ttsPcm != null && ttsPcm.isNotEmpty()) {
                voiceManager.playPcm24k(
                    pcmBytes = ttsPcm,
                    volume = cfg.voiceVolume,
                    onDone = onDone
                )
            } else {
                voiceManager.speak(
                    text = spokenText,
                    pitch = cfg.voicePitch,
                    speed = cfg.voiceSpeed,
                    languageTag = cfg.selectedLanguage.bcp47,
                    onDone = onDone
                )
            }
        }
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
        liveCallClient.release()
        voiceManager.release()
    }
}
