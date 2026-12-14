package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    fun onPoseCommand(pose: AvatarPose, expression: AvatarExpression?)
    fun onPhoneTaskCommand(goal: String)
    fun onSaveMemoryCommand(fact: String)
    fun onFallbackRequired(reason: String)
    fun onCallError(message: String)
}

class GeminiLiveCallClient(
    private val context: Context,
    private val callbacks: LiveCallCallbacks
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null
    private var micCaptureJob: Job? = null
    private var speakingDecayJob: Job? = null

    private var setupCompleted = false
    private var currentEarpieceMode = false
    private var isEndedByUser = false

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
    private var activeEnableSearch: Boolean = true
    private var useMinimalSetup = false

    fun startLiveSession(
        apiKey: String,
        preferredLiveModels: List<String>,
        systemPrompt: String,
        voiceName: String,
        enableSearch: Boolean,
        earpieceMode: Boolean
    ) {
        stopSession()
        isEndedByUser = false
        activeApiKey = apiKey.trim()
        activeSystemPrompt = systemPrompt
        activeVoiceName = voiceName
        activeEnableSearch = enableSearch
        currentEarpieceMode = earpieceMode
        useMinimalSetup = false

        candidateModels = (preferredLiveModels + listOf(
            "gemini-4-live",
            "gemini-3.8-live",
            "gemini-2.5-flash-native-audio-preview-12-2025",
            "gemini-live-2.5-flash-native-audio",
            "gemini-2.0-flash-live-001",
            "gemini-2.0-flash-exp"
        )).distinct()
        candidateIndex = 0

        _callStatus.value = LiveCallStatus.CONNECTING
        _liveCaption.value = "লাইভ কল কানেক্ট হচ্ছে..."
        connectNextCandidate()
    }

    private fun connectNextCandidate() {
        if (isEndedByUser) return
        if (candidateIndex >= candidateModels.size) {
            _callStatus.value = LiveCallStatus.CONNECTED_FALLBACK
            _liveCaption.value = "হ্যান্ডস-ফ্রি কন্টিনিউয়াস কল চালু হয়েছে"
            callbacks.onFallbackRequired("Live WebSocket unavailable; using continuous voice call.")
            return
        }

        val modelId = candidateModels[candidateIndex]
        setupCompleted = false

        val wsUrl =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$activeApiKey"
        val request = Request.Builder().url(wsUrl).build()

        webSocket?.close(1000, "Switching")
        webSocket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                sendSetupMessage(ws, modelId)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerJson(ws, text)
            }

            override fun onMessage(ws: WebSocket, bytes: ByteString) {
                handleServerJson(ws, bytes.utf8())
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (isEndedByUser) return
                if (!setupCompleted) {
                    if (!useMinimalSetup) {
                        useMinimalSetup = true
                    } else {
                        useMinimalSetup = false
                        candidateIndex++
                    }
                    connectNextCandidate()
                } else {
                    _callStatus.value = LiveCallStatus.ERROR
                    callbacks.onCallError(t.localizedMessage ?: "লাইভ কলের সংযোগ বিচ্ছিন্ন হয়েছে।")
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (isEndedByUser) return
                if (!setupCompleted) {
                    if (!useMinimalSetup) {
                        useMinimalSetup = true
                    } else {
                        useMinimalSetup = false
                        candidateIndex++
                    }
                    connectNextCandidate()
                }
            }
        })
    }

    private fun sendSetupMessage(ws: WebSocket, modelId: String) {
        val setup = JSONObject().apply {
            put("model", "models/$modelId")
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", activeVoiceName)
                        })
                    })
                })
            })
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", activeSystemPrompt)))
            })
            if (!useMinimalSetup) {
                put("inputAudioTranscription", JSONObject())
                put("outputAudioTranscription", JSONObject())
                put("tools", buildToolsJson())
            }
        }
        val frame = JSONObject().put("setup", setup)
        ws.send(frame.toString())
    }

    private fun buildToolsJson(): JSONArray {
        val declarations = JSONArray().apply {
            put(JSONObject().apply {
                put("name", "set_avatar_pose")
                put("description", "Move Mira's 3D body pose and facial expression during the call.")
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("pose", JSONObject().apply {
                            put("type", "STRING")
                            put("description", "One of: idle, stand, sit, walk, dance, wave, spin, shy, think")
                        })
                        put("expression", JSONObject().apply {
                            put("type", "STRING")
                            put("description", "One of: neutral, happy, relaxed, surprised, angry, sad")
                        })
                    })
                    put("required", JSONArray().put("pose"))
                })
            })
            put(JSONObject().apply {
                put("name", "run_phone_task")
                put("description", "Perform an Android phone automation task requested by the user (e.g., open app, clear cache, adjust settings).")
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
                put("description", "Save an important personal fact, preference, nickname, or promise about the user to long-term memory.")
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
        if (activeEnableSearch) {
            tools.put(JSONObject().put("googleSearch", JSONObject()))
        }
        return tools
    }

    private fun handleServerJson(ws: WebSocket, raw: String) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return

        if (root.has("setupComplete")) {
            setupCompleted = true
            _callStatus.value = LiveCallStatus.CONNECTED_LIVE
            _liveCaption.value = "লাইভ কল চালু — কথা বলো..."
            initAudioOutput()
            startMicStreaming()
            return
        }

        val serverContent = root.optJSONObject("serverContent")
        if (serverContent != null) {
            if (serverContent.optBoolean("interrupted", false)) {
                flushAudioOutput()
                _isAiSpeaking.value = false
                _aiVoiceLevel.value = 0f
            }

            // Input transcription (what user said)
            val inputTrans = serverContent.optJSONObject("inputTranscription")
            val inText = inputTrans?.optString("text").orEmpty()
            if (inText.isNotBlank()) {
                userTranscriptBuffer.append(inText)
            }

            // Output transcription (what Mira said)
            val outputTrans = serverContent.optJSONObject("outputTranscription")
            val outText = outputTrans?.optString("text").orEmpty()
            if (outText.isNotBlank()) {
                miraTranscriptBuffer.append(outText)
                _liveCaption.value = miraTranscriptBuffer.toString().trim()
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
                            // Flush any buffered user speech before Mira responds
                            flushUserTranscript()
                            playPcmChunk(Base64.decode(dataB64, Base64.DEFAULT))
                        }
                    }
                    val textPart = part.optString("text", "")
                    if (textPart.isNotBlank() && miraTranscriptBuffer.isEmpty()) {
                        _liveCaption.value = textPart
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
            handleToolCalls(ws, toolCall)
        }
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
                "set_avatar_pose" -> {
                    val poseName = args.optString("pose", "idle").lowercase()
                    val exprName = args.optString("expression", "neutral").lowercase()
                    val pose = AvatarPose.entries.firstOrNull { it.jsName == poseName } ?: AvatarPose.IDLE
                    val expr = AvatarExpression.entries.firstOrNull {
                        it.name.lowercase() == exprName || it.jsName == exprName
                    }
                    callbacks.onPoseCommand(pose, expr)
                    "Pose set to ${pose.jsName}"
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
            callbacks.onUserTranscript(text)
        }
    }

    private fun flushMiraTranscript() {
        val text = miraTranscriptBuffer.toString().trim()
        if (text.isNotBlank()) {
            miraTranscriptBuffer.clear()
            callbacks.onMiraTranscript(text)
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
            val bufferSize = maxOf(minBuf, 3200 * 2)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                callbacks.onCallError("মাইক্রোফোন চালু করা যায়নি।")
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

            recorder.startRecording()
            val chunk = ByteArray(3200) // ~100ms of 16kHz 16-bit mono

            while (isActive && !isEndedByUser && setupCompleted) {
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    if (_isMicMuted.value) {
                        _userMicLevel.value = 0f
                        continue
                    }
                    _userMicLevel.value = computePcmRms(chunk, read)
                    val b64 = Base64.encodeToString(chunk, 0, read, Base64.NO_WRAP)
                    val msg = JSONObject().put(
                        "realtimeInput",
                        JSONObject().put(
                            "mediaChunks",
                            JSONArray().put(
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=16000")
                                    .put("data", b64)
                            )
                        )
                    )
                    webSocket?.send(msg.toString())
                }
            }
        }
    }

    private fun initAudioOutput() {
        releaseAudioTrack()
        val sampleRate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val usage = if (currentEarpieceMode) {
            AudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            AudioAttributes.USAGE_MEDIA
        }
        val streamType = if (currentEarpieceMode) {
            AudioManager.STREAM_VOICE_CALL
        } else {
            AudioManager.STREAM_MUSIC
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setLegacyStreamType(streamType)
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
                play()
            }
    }

    private fun playPcmChunk(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        val rms = computePcmRms(pcm, pcm.size)
        _isAiSpeaking.value = true
        _aiVoiceLevel.value = rms.coerceIn(0.25f, 1.0f)

        speakingDecayJob?.cancel()
        speakingDecayJob = scope.launch {
            delay(360)
            _isAiSpeaking.value = false
            _aiVoiceLevel.value = 0f
        }

        runCatching {
            audioTrack?.write(pcm, 0, pcm.size)
        }
    }

    private fun flushAudioOutput() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    fun updateEarpieceRouting(earpiece: Boolean) {
        if (currentEarpieceMode == earpiece) return
        currentEarpieceMode = earpiece
        if (setupCompleted && audioTrack != null) {
            initAudioOutput()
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
                val msg = JSONObject().put(
                    "realtimeInput",
                    JSONObject().put(
                        "mediaChunks",
                        JSONArray().put(
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                )
                webSocket?.send(msg.toString())
            }
        }
    }

    fun stopSession() {
        isEndedByUser = true
        setupCompleted = false
        micCaptureJob?.cancel()
        micCaptureJob = null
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
        runCatching { webSocket?.close(1000, "Call ended") }
        webSocket = null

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
        return (rms * 4.5f).coerceIn(0f, 1f)
    }

    fun release() {
        stopSession()
        scope.cancel()
    }
}
