package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import com.example.data.AutomationIntentParser
import com.example.data.ImportedPhotoAsset
import com.example.data.MiraLanguage
import com.example.data.MiraVoiceFilter
import com.example.data.PhotoBodySelector
import com.example.voice.VoiceFilterProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

enum class LiveCallStatus {
    IDLE,
    CONNECTING,
    CONNECTED_LIVE,
    CONNECTED_FALLBACK,
    RECONNECTING,
    ERROR
}

interface LiveCallCallbacks {
    fun onUserTranscript(text: String)
    fun onMiraTranscript(text: String)
    fun onSwitchPhotoLook(photoId: String)
    fun onPhoneTaskCommand(goal: String)
    fun onSaveMemoryCommand(fact: String)
    fun onFallbackRequired(reason: String)
    fun onCallError(message: String)
}

class GeminiLiveCallClient(
    private val context: Context,
    private val callbacks: LiveCallCallbacks
) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null

    private var micCaptureJob: Job? = null
    private var playbackJob: Job? = null
    private var speakingDecayJob: Job? = null
    private var watchdogJob: Job? = null
    private var pcmChannel = Channel<ByteArray>(Channel.UNLIMITED)

    @Volatile
    private var setupCompleted = false

    @Volatile
    private var receivedAnyAudioFromModel = false

    @Volatile
    private var receivedAnyResponseFromModel = false

    @Volatile
    private var userSpokeSinceSetup = false

    @Volatile
    private var currentEarpieceMode = false

    @Volatile
    private var isEndedByUser = false

    @Volatile
    private var activeVolume = 0.9f

    @Volatile
    private var activeVoiceFilter: MiraVoiceFilter = MiraVoiceFilter.CUTE_BUBBLY

    private val voiceFilterProcessor = VoiceFilterProcessor(24000, activeVoiceFilter)

    @Volatile
    private var availablePhotos: List<ImportedPhotoAsset> = emptyList()

    @Volatile
    private var currentPhotoId: String? = null

    private val userTranscriptBuffer = StringBuilder()
    private val miraTranscriptBuffer = StringBuilder()

    private val _callStatus = MutableStateFlow(LiveCallStatus.IDLE)
    val callStatus: StateFlow<LiveCallStatus> = _callStatus.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isAiSpeaking = MutableStateFlow(false)
    val isAiSpeaking: StateFlow<Boolean> = _isAiSpeaking.asStateFlow()

    private val _aiVoiceLevel = MutableStateFlow(0f)
    val aiVoiceLevel: StateFlow<Float> = _aiVoiceLevel.asStateFlow()

    private val _userMicLevel = MutableStateFlow(0f)
    val userMicLevel: StateFlow<Float> = _userMicLevel.asStateFlow()

    private val _liveCaption = MutableStateFlow("")
    val liveCaption: StateFlow<String> = _liveCaption.asStateFlow()

    private var candidateModels: List<String> = emptyList()
    private var candidateIndex = 0
    private var activeApiKey: String = ""
    private var activeSystemPrompt: String = ""
    private var activeVoiceName: String = "Leda"
    private var activeLanguage: MiraLanguage = MiraLanguage.BENGALI
    private var activeEnableSearch: Boolean = true
    // 0 = transcription + tools + googleSearch
    // 1 = transcription + tools (no search)
    // 2 = tools only (guarantees run_phone_task & switch_photo_look even if transcription isn't supported)
    // 3 = minimal audio-only
    private var setupFallbackLevel = 0
    private var useLegacyMediaChunks = false
    private var useLiveThinkingZero = true
    private var useAlphaEndpoint = false
    private var reconnectCount = 0
    private var sessionGeneration = 0
    private val deadLiveModels = HashSet<String>()

    fun updateAvailablePhotos(photos: List<ImportedPhotoAsset>, activePhotoId: String?) {
        availablePhotos = photos
        currentPhotoId = activePhotoId
    }

    fun startLiveSession(
        apiKey: String,
        preferredLiveModels: List<String>,
        systemPrompt: String,
        voiceName: String,
        language: MiraLanguage,
        enableSearch: Boolean,
        earpieceMode: Boolean,
        voiceVolume: Float,
        voiceFilter: MiraVoiceFilter,
        photos: List<ImportedPhotoAsset>,
        activePhotoId: String?
    ) {
        stopSession()
        isEndedByUser = false
        activeApiKey = apiKey.trim()
        activeSystemPrompt = systemPrompt
        activeVoiceName = voiceName
        activeLanguage = language
        activeEnableSearch = enableSearch
        currentEarpieceMode = earpieceMode
        activeVolume = voiceVolume.coerceIn(0.2f, 1.0f)
        activeVoiceFilter = voiceFilter
        voiceFilterProcessor.setFilter(voiceFilter)
        voiceFilterProcessor.resetState()
        availablePhotos = photos
        currentPhotoId = activePhotoId
        setupFallbackLevel = 0
        useLegacyMediaChunks = false
        useLiveThinkingZero = true
        useAlphaEndpoint = false
        reconnectCount = 0

        candidateModels = (preferredLiveModels + listOf(
            "gemini-2.5-flash-native-audio-preview-12-2025",
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-live-2.5-flash-native-audio"
        ))
            .map { it.removePrefix("models/").trim() }
            .filter { it.isNotBlank() && !it.contains("2.0-flash", ignoreCase = true) && it !in deadLiveModels }
            .distinct()
        candidateIndex = 0

        _callStatus.value = LiveCallStatus.CONNECTING
        _liveCaption.value = ""
        connectNextCandidate()
    }

    private fun connectNextCandidate() {
        if (isEndedByUser) return
        stopAudioWorkersOnly()

        if (candidateIndex >= candidateModels.size) {
            _callStatus.value = LiveCallStatus.CONNECTED_FALLBACK
            _liveCaption.value = ""
            callbacks.onFallbackRequired("Switching to hands-free continuous voice call.")
            return
        }

        val modelId = candidateModels[candidateIndex]
        setupCompleted = false
        receivedAnyAudioFromModel = false
        receivedAnyResponseFromModel = false
        userSpokeSinceSetup = false

        val apiVersion = if (useAlphaEndpoint) "v1alpha" else "v1beta"
        val wsUrl =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.$apiVersion.GenerativeService.BidiGenerateContent?key=$activeApiKey"
        val request = Request.Builder().url(wsUrl).build()

        val oldWs = webSocket
        webSocket = null
        runCatching { oldWs?.close(1000, "Switching") }

        val activeGen = ++sessionGeneration
        val newSocket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                sendSetupMessage(webSocket, modelId)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                handleServerJson(webSocket, text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                handleServerJson(webSocket, bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                handleUnexpectedDisconnect(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                handleUnexpectedDisconnect(-1, t.localizedMessage ?: "Network error")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (activeGen != sessionGeneration || isEndedByUser) return
                handleUnexpectedDisconnect(code, reason)
            }
        })
        webSocket = newSocket
    }

    private fun handleUnexpectedDisconnect(code: Int, reason: String) {
        if (isEndedByUser) return
        watchdogJob?.cancel()
        webSocket = null

        val lowerReason = reason.lowercase()
        val isModelUnavailable = lowerReason.contains("not found") ||
            lowerReason.contains("no longer available") ||
            lowerReason.contains("not supported") ||
            lowerReason.contains("does not exist")

        if (!receivedAnyAudioFromModel) {
            val looksLikeMediaChunkFormatErr = lowerReason.contains("mediachunks") ||
                lowerReason.contains("realtimeinput") ||
                lowerReason.contains("invalid json") ||
                lowerReason.contains("unknown name")
            val looksLikeThinkingErr = lowerReason.contains("thinking") ||
                lowerReason.contains("budget") ||
                lowerReason.contains("thinkinglevel")
            if (isModelUnavailable) {
                candidateModels.getOrNull(candidateIndex)?.let { deadLiveModels.add(it) }
                setupFallbackLevel = 0
                useLegacyMediaChunks = false
                useLiveThinkingZero = true
                useAlphaEndpoint = false
                candidateIndex++
            } else {
                when {
                    useLiveThinkingZero && !useAlphaEndpoint && !setupCompleted && looksLikeThinkingErr -> {
                        // Try v1alpha first so thinkingBudget=0 stays active instead of falling back to slow thinking.
                        useAlphaEndpoint = true
                    }
                    useLiveThinkingZero && !setupCompleted && looksLikeThinkingErr -> {
                        useLiveThinkingZero = false
                        useAlphaEndpoint = false
                    }
                    !useLegacyMediaChunks && setupCompleted && looksLikeMediaChunkFormatErr -> {
                        useLegacyMediaChunks = true
                    }
                    setupFallbackLevel < 3 -> {
                        setupFallbackLevel++
                        useLegacyMediaChunks = false
                    }
                    else -> {
                        setupFallbackLevel = 0
                        useLegacyMediaChunks = false
                        useLiveThinkingZero = true
                        useAlphaEndpoint = false
                        candidateIndex++
                    }
                }
            }
            scope.launch {
                delay(120)
                connectNextCandidate()
            }
        } else if (code != 1000 && reconnectCount < 3) {
            reconnectCount++
            _callStatus.value = LiveCallStatus.RECONNECTING
            scope.launch {
                delay(350)
                connectNextCandidate()
            }
        } else {
            _callStatus.value = LiveCallStatus.CONNECTED_FALLBACK
            callbacks.onFallbackRequired("Live socket closed ($code: $reason)")
        }
    }

    internal fun buildSetupPayload(modelId: String): JSONObject = buildSetupPayload(
        modelId = modelId,
        voiceName = activeVoiceName,
        systemPrompt = activeSystemPrompt,
        useLiveThinkingZero = useLiveThinkingZero,
        setupFallbackLevel = setupFallbackLevel
    )

    private fun sendSetupMessage(ws: WebSocket, modelId: String) {
        ws.send(buildSetupPayload(modelId).toString())
    }

    private fun buildToolsJson(includeGoogleSearch: Boolean): JSONArray =
        companionBuildToolsJson(activeEnableSearch && includeGoogleSearch)

    private fun unusedLegacyMarker() = Unit

    private fun handleServerJson(ws: WebSocket, raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return

        val errObj = root.optJSONObject("error")
        if (errObj != null) {
            val msg = errObj.optString("message", "Live server error")
            handleUnexpectedDisconnect(-2, msg)
            return
        }

        if (root.has("setupComplete")) {
            setupCompleted = true
            _callStatus.value = LiveCallStatus.CONNECTED_LIVE
            initAudioOutput()
            startAudioPlaybackWorker()
            sendGreetingTrigger(ws)
            startMicStreaming()
            startFirstAudioWatchdog()
            return
        }

        val serverContent = root.optJSONObject("serverContent")
        if (serverContent != null) {
            receivedAnyResponseFromModel = true
            if (serverContent.optBoolean("interrupted", false)) {
                flushAudioOutput()
                _isAiSpeaking.value = false
                _aiVoiceLevel.value = 0f
            }

            val inputTrans = serverContent.optJSONObject("inputTranscription")
            val inText = inputTrans?.optString("text").orEmpty()
            if (inText.isNotBlank()) {
                userTranscriptBuffer.append(inText)
                val currentUserText = userTranscriptBuffer.toString()
                PhotoBodySelector.findMatchingPhoto(currentUserText, availablePhotos, currentPhotoId)?.let { photo ->
                    currentPhotoId = photo.id
                    callbacks.onSwitchPhotoLook(photo.id)
                }
            }

            val outputTrans = serverContent.optJSONObject("outputTranscription")
            val outText = outputTrans?.optString("text").orEmpty()
            if (outText.isNotBlank()) {
                miraTranscriptBuffer.append(outText)
                val fullOut = miraTranscriptBuffer.toString()
                extractTagPhoto(fullOut)?.let { photoId ->
                    currentPhotoId = photoId
                    callbacks.onSwitchPhotoLook(photoId)
                }
                _liveCaption.value = stripTags(fullOut)
            }

            val modelTurn = serverContent.optJSONObject("modelTurn")
            val parts = modelTurn?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inlineData = part.optJSONObject("inlineData")
                    if (inlineData != null) {
                        val mime = inlineData.optString("mimeType", "")
                        val dataB64 = inlineData.optString("data", "")
                        if (mime.startsWith("audio/pcm") && dataB64.isNotBlank()) {
                            receivedAnyAudioFromModel = true
                            watchdogJob?.cancel()
                            flushUserTranscript()
                            enqueuePcmChunk(Base64.decode(dataB64, Base64.DEFAULT))
                        }
                    }
                    val textPart = part.optString("text", "")
                    if (textPart.isNotBlank() && miraTranscriptBuffer.isEmpty()) {
                        _liveCaption.value = stripTags(textPart)
                    }
                }
            }

            if (serverContent.optBoolean("turnComplete", false)) {
                flushUserTranscript()
                flushMiraTranscript()
            }
        }

        val toolCall = root.optJSONObject("toolCall")
        if (toolCall != null) {
            receivedAnyResponseFromModel = true
            watchdogJob?.cancel()
            handleToolCalls(ws, toolCall)
        }
    }

    private fun sendGreetingTrigger(ws: WebSocket) {
        val greetInstruction = when (activeLanguage) {
            MiraLanguage.BENGALI -> "(কল কানেক্ট হয়েছে। মাত্র ৩-৫ শব্দে মিষ্টি করে বাংলায় হ্যালো বলো।)"
            MiraLanguage.HINDI -> "(कॉल कनेक्ट हुई है। बस 3-5 शब्दों में प्यार से हिन्दी में हेलो बोलो।)"
        }
        val greeting = JSONObject().put(
            "clientContent",
            JSONObject().apply {
                put(
                    "turns",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", greetInstruction))
                            )
                        }
                    )
                )
                put("turnComplete", true)
            }
        )
        ws.send(greeting.toString())
    }

    private fun startFirstAudioWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            delay(6000)
            if (isActive &&
                !isEndedByUser &&
                setupCompleted &&
                !receivedAnyAudioFromModel &&
                !receivedAnyResponseFromModel &&
                !userSpokeSinceSetup
            ) {
                handleUnexpectedDisconnect(-3, "No audio response from live model")
            }
        }
    }

    fun sendTextDuringCall(text: String) {
        val clean = text.trim()
        PhotoBodySelector.findMatchingPhoto(clean, availablePhotos, currentPhotoId)?.let { photo ->
            currentPhotoId = photo.id
            callbacks.onSwitchPhotoLook(photo.id)
        }
        AutomationIntentParser.detectAutomationGoal(clean)?.let { goal ->
            callbacks.onPhoneTaskCommand(goal)
        }
        val ws = webSocket ?: return
        if (clean.isBlank() || !setupCompleted || isEndedByUser) return
        val msg = JSONObject().put(
            "clientContent",
            JSONObject().apply {
                put(
                    "turns",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", clean)))
                        }
                    )
                )
                put("turnComplete", true)
            }
        )
        ws.send(msg.toString())
    }

    private fun extractTagPhoto(text: String): String? {
        return Regex("\\[PHOTO:([^\\]]+)]", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractTagAutomate(text: String): String? {
        return Regex("\\[AUTOMATE:([^\\]]+)]", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun stripTags(text: String): String {
        return text
            .replace(Regex("\\[[A-Z_]+:[^\\]]+]", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun handleToolCalls(ws: WebSocket, toolCall: JSONObject) {
        val calls = toolCall.optJSONArray("functionCalls") ?: return
        val responses = JSONArray()

        for (i in 0 until calls.length()) {
            val call = calls.optJSONObject(i) ?: continue
            val id = call.optString("id", "")
            val name = call.optString("name", "")
            val args = call.optJSONObject("args") ?: JSONObject()

            val resultMsg = when (name) {
                "switch_photo_look" -> {
                    val photoId = args.optString("photo_id", "").trim()
                    if (photoId.isNotBlank() && availablePhotos.any { it.id == photoId }) {
                        currentPhotoId = photoId
                        callbacks.onSwitchPhotoLook(photoId)
                        "Switched to look $photoId"
                    } else {
                        "Photo ID not found in registry; ignoring to avoid guessing."
                    }
                }

                "run_phone_task" -> {
                    val goal = args.optString("goal", "")
                    if (goal.isNotBlank()) callbacks.onPhoneTaskCommand(goal)
                    "Phone automation started for: $goal"
                }

                "save_memory" -> {
                    val fact = args.optString("fact", "")
                    if (fact.isNotBlank()) callbacks.onSaveMemoryCommand(fact)
                    "Memory saved: $fact"
                }

                else -> "Unknown tool"
            }

            responses.put(JSONObject().apply {
                put("id", id)
                put("name", name)
                put("response", JSONObject().put("result", resultMsg))
            })
        }

        val replyFrame = JSONObject().put(
            "toolResponse",
            JSONObject().put("functionResponses", responses)
        )
        ws.send(replyFrame.toString())
    }

    private fun flushUserTranscript() {
        val text = userTranscriptBuffer.toString().trim()
        if (text.isNotBlank()) {
            userTranscriptBuffer.clear()
            PhotoBodySelector.findMatchingPhoto(text, availablePhotos, currentPhotoId)?.let { photo ->
                currentPhotoId = photo.id
                callbacks.onSwitchPhotoLook(photo.id)
            }
            AutomationIntentParser.detectAutomationGoal(text)?.let { goal ->
                callbacks.onPhoneTaskCommand(goal)
            }
            callbacks.onUserTranscript(text)
        }
    }

    private fun flushMiraTranscript() {
        val raw = miraTranscriptBuffer.toString().trim()
        if (raw.isNotBlank()) {
            miraTranscriptBuffer.clear()
            extractTagPhoto(raw)?.let { photoId ->
                currentPhotoId = photoId
                callbacks.onSwitchPhotoLook(photoId)
            }
            extractTagAutomate(raw)?.let { goal ->
                callbacks.onPhoneTaskCommand(goal)
            }
            val clean = stripTags(raw)
            if (clean.isNotBlank()) {
                callbacks.onMiraTranscript(clean)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicStreaming() {
        micCaptureJob?.cancel()
        micCaptureJob = scope.launch {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf * 2, 6400)

            val preferredSources = listOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )

            var recorder: AudioRecord? = null
            for (src in preferredSources) {
                val candidate = runCatching {
                    AudioRecord(
                        src,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSize
                    )
                }.getOrNull()
                if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = candidate
                    break
                } else {
                    runCatching { candidate?.release() }
                }
            }

            if (recorder == null) {
                handleUnexpectedDisconnect(-4, "Microphone unavailable")
                return@launch
            }
            audioRecord = recorder

            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                }
            }

            delay(100)
            recorder.startRecording()
            // 40ms PCM frames (16000Hz * 2 bytes * 0.04s = 1280 bytes) cut VAD turn-end latency vs 100ms chunks.
            val chunk = ByteArray(1280)
            val silenceChunk = ByteArray(1280)

            while (isActive && !isEndedByUser && setupCompleted) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    if (_isMicMuted.value) {
                        _userMicLevel.value = 0f
                        continue
                    }

                    val level = computePcmRms(chunk, read)
                    if (level > 0.045f) {
                        userSpokeSinceSetup = true
                    }
                    // Minimal echo gate only when hardware AEC isn't present so quiet speech ends never get clipped.
                    val hasHwAec = aec != null
                    val echoThreshold = if (hasHwAec) 0.018f else 0.055f
                    val suppressEcho = _isAiSpeaking.value && !currentEarpieceMode && level < echoThreshold
                    val payloadBytes = if (suppressEcho) silenceChunk else chunk
                    _userMicLevel.value = if (suppressEcho) 0f else level

                    val b64 = Base64.encodeToString(payloadBytes, 0, read, Base64.NO_WRAP)
                    val realtimeObj = if (useLegacyMediaChunks) {
                        JSONObject().put(
                            "mediaChunks",
                            JSONArray().put(
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=16000")
                                    .put("data", b64)
                            )
                        )
                    } else {
                        JSONObject().put(
                            "audio",
                            JSONObject()
                                .put("mimeType", "audio/pcm;rate=16000")
                                .put("data", b64)
                        )
                    }
                    val msg = JSONObject().put("realtimeInput", realtimeObj)
                    webSocket?.send(msg.toString())
                }
            }
        }
    }

    private fun applyCallAudioRouting(earpiece: Boolean) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (earpiece) {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                val dev = audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == targetType }
                if (dev != null) {
                    audioManager.setCommunicationDevice(dev)
                } else if (!earpiece) {
                    audioManager.clearCommunicationDevice()
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = !earpiece
        }
    }

    private fun initAudioOutput() {
        releaseAudioTrack()
        applyCallAudioRouting(currentEarpieceMode)
        val sampleRate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setLegacyStreamType(AudioManager.STREAM_VOICE_CALL)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minBuf * 2, 16384))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build().apply {
                setVolume(activeVolume)
                runCatching {
                    val pp = PlaybackParams()
                        .setPitch(activeVoiceFilter.pitch.coerceIn(0.85f, 1.30f))
                        .setSpeed(1.0f)
                    playbackParams = pp
                }
                play()
            }
    }

    private fun startAudioPlaybackWorker() {
        playbackJob?.cancel()
        pcmChannel.close()
        pcmChannel = Channel(Channel.UNLIMITED)
        playbackJob = scope.launch {
            val jitterBuffer = ByteArrayOutputStream()
            var isPrebuffering = true

            for (pcm in pcmChannel) {
                if (!isActive || isEndedByUser) break
                val rms = computePcmRms(pcm, pcm.size)
                _isAiSpeaking.value = true
                _aiVoiceLevel.value = rms.coerceIn(0.28f, 1.0f)

                speakingDecayJob?.cancel()
                speakingDecayJob = scope.launch {
                    delay(220)
                    _isAiSpeaking.value = false
                    _aiVoiceLevel.value = 0f
                    isPrebuffering = true
                }

                if (isPrebuffering) {
                    jitterBuffer.write(pcm)
                    if (jitterBuffer.size() >= 960) {
                        val buffered = jitterBuffer.toByteArray()
                        jitterBuffer.reset()
                        isPrebuffering = false
                        writePcmSafely(buffered)
                    }
                } else {
                    if (jitterBuffer.size() > 0) {
                        val buffered = jitterBuffer.toByteArray()
                        jitterBuffer.reset()
                        writePcmSafely(buffered)
                    }
                    writePcmSafely(pcm)
                }
            }
        }
    }

    private fun writePcmSafely(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        runCatching {
            voiceFilterProcessor.processPcm16InPlace(bytes, bytes.size)
            var written = 0
            while (written < bytes.size && !isEndedByUser) {
                val res = audioTrack?.write(bytes, written, bytes.size - written) ?: break
                if (res <= 0) break
                written += res
            }
        }
    }

    private fun enqueuePcmChunk(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        pcmChannel.trySend(pcm)
    }

    private fun flushAudioOutput() {
        while (pcmChannel.tryReceive().isSuccess) {
            // Drain queued chunks on barge-in interruption
        }
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    fun updateEarpieceRouting(earpiece: Boolean) {
        if (currentEarpieceMode == earpiece) return
        currentEarpieceMode = earpiece
        if (setupCompleted) {
            applyCallAudioRouting(earpiece)
        }
    }

    fun updateVoiceVolume(volume: Float) {
        activeVolume = volume.coerceIn(0.2f, 1.0f)
        runCatching { audioTrack?.setVolume(activeVolume) }
    }

    fun updateVoiceFilter(filter: MiraVoiceFilter) {
        activeVoiceFilter = filter
        voiceFilterProcessor.setFilter(filter)
        runCatching {
            audioTrack?.let { track ->
                val pp = track.playbackParams
                pp.pitch = filter.pitch.coerceIn(0.85f, 1.30f)
                track.playbackParams = pp
            }
        }
    }

    fun setMicMuted(muted: Boolean) {
        _isMicMuted.value = muted
        if (muted) _userMicLevel.value = 0f
    }

    fun sendVideoFrame(bitmap: Bitmap) {
        if (!setupCompleted || isEndedByUser) return
        scope.launch {
            runCatching {
                val scale = minOf(1f, 512f / maxOf(bitmap.width, bitmap.height))
                val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
                val baos = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, 62, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                val realtimeObj = if (useLegacyMediaChunks) {
                    JSONObject().put(
                        "mediaChunks",
                        JSONArray().put(
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                } else {
                    JSONObject().put(
                        "video",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", b64)
                    )
                }
                val msg = JSONObject().put("realtimeInput", realtimeObj)
                webSocket?.send(msg.toString())
            }
        }
    }

    private fun stopAudioWorkersOnly() {
        watchdogJob?.cancel()
        watchdogJob = null
        micCaptureJob?.cancel()
        micCaptureJob = null
        playbackJob?.cancel()
        playbackJob = null
        speakingDecayJob?.cancel()
        speakingDecayJob = null

        runCatching {
            aec?.release()
            ns?.release()
            audioRecord?.stop()
            audioRecord?.release()
        }
        aec = null
        ns = null
        audioRecord = null
        releaseAudioTrack()
    }

    fun stopSession() {
        isEndedByUser = true
        sessionGeneration++
        setupCompleted = false
        receivedAnyAudioFromModel = false
        stopAudioWorkersOnly()

        val ws = webSocket
        webSocket = null
        runCatching { ws?.close(1000, "Call ended") }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }

        _callStatus.value = LiveCallStatus.IDLE
        _isAiSpeaking.value = false
        _aiVoiceLevel.value = 0f
        _userMicLevel.value = 0f
        _isMicMuted.value = false
        _liveCaption.value = ""
    }

    private fun releaseAudioTrack() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    private fun computePcmRms(bytes: ByteArray, length: Int): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sum += norm * norm
            count++
            i += 2
        }
        if (count == 0) return 0f
        val rms = sqrt(sum / count).toFloat()
        return (rms * 5.0f).coerceIn(0f, 1f)
    }

    fun release() {
        stopSession()
        scope.cancel()
    }

    companion object {
        internal fun buildSetupPayload(
            modelId: String,
            voiceName: String,
            systemPrompt: String,
            useLiveThinkingZero: Boolean = true,
            setupFallbackLevel: Int = 0
        ): JSONObject {
            val setup = JSONObject().apply {
                put("model", "models/$modelId")
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put("temperature", 0.85)
                    put("speechConfig", JSONObject().apply {
                        put("voiceConfig", JSONObject().apply {
                            put("prebuiltVoiceConfig", JSONObject().apply {
                                put("voiceName", voiceName)
                            })
                        })
                    })
                    if (useLiveThinkingZero) {
                        val thinkingObj = if (modelId.contains("3.", ignoreCase = true) || modelId.startsWith("gemini-3", ignoreCase = true)) {
                            JSONObject().put("thinkingLevel", "MINIMAL")
                        } else {
                            JSONObject().put("thinkingBudget", 0)
                        }
                        put("thinkingConfig", thinkingObj)
                    }
                })
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                })
                if (setupFallbackLevel <= 2) {
                    put("realtimeInputConfig", JSONObject().apply {
                        put("automaticActivityDetection", JSONObject().apply {
                            put("disabled", false)
                            put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                            put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                            put("prefixPaddingMs", 100)
                            put("silenceDurationMs", 280)
                        })
                    })
                }
                if (setupFallbackLevel == 0) {
                    put("inputAudioTranscription", JSONObject())
                    put("outputAudioTranscription", JSONObject())
                }
                if (setupFallbackLevel <= 1) {
                    put("tools", companionBuildToolsJson(includeGoogleSearch = false))
                }
            }
            return JSONObject().put("setup", setup)
        }

        private fun companionBuildToolsJson(includeGoogleSearch: Boolean): JSONArray {
            val declarations = JSONArray().apply {
                put(JSONObject().apply {
                    put("name", "switch_photo_look")
                    put(
                        "description",
                        "Switch Mira's active body/outfit look to another uploaded photo by exact photo_id listed in [DYNAMIC PHOTO BODY & OUTFIT REGISTRY]. Never guess IDs."
                    )
                    put("parameters", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("photo_id", JSONObject().apply {
                                put("type", "STRING")
                                put("description", "Exact photo_id from [DYNAMIC PHOTO BODY & OUTFIT REGISTRY]")
                            })
                        })
                        put("required", JSONArray().put("photo_id"))
                    })
                })
                put(JSONObject().apply {
                    put("name", "run_phone_task")
                    put(
                        "description",
                        "Perform an Android phone automation task requested by the user (opening apps, scrolling up/down, swiping, tapping, going back/home, searching, clearing cache, toggling flashlight/wifi)."
                    )
                    put("parameters", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("goal", JSONObject().apply {
                                put("type", "STRING")
                                put("description", "Clear description of the Android task to execute")
                            })
                        })
                        put("required", JSONArray().put("goal"))
                    })
                })
                put(JSONObject().apply {
                    put("name", "save_memory")
                    put("description", "Save an important personal fact, preference, nickname, or promise about the user.")
                    put("parameters", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("fact", JSONObject().apply {
                                put("type", "STRING")
                                put("description", "Concise fact to remember about the user")
                            })
                        })
                        put("required", JSONArray().put("fact"))
                    })
                })
            }

            val tools = JSONArray()
            tools.put(JSONObject().put("functionDeclarations", declarations))
            if (includeGoogleSearch) {
                tools.put(JSONObject().put("googleSearch", JSONObject()))
            }
            return tools
        }
    }
}
