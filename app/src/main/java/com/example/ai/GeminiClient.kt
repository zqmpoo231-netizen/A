package com.example.ai

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Base64
import com.example.data.ChatMessage
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.SystemPrompts
import com.example.data.VideoActionSegment
import com.example.data.VideoClipRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

data class GeminiChatResult(
    val cleanReply: String,
    val videoClipId: String?,
    val stopAction: Boolean,
    val rememberFacts: List<String>,
    val automationGoal: String?,
    val searchSources: List<String>,
    val usedModel: String
)

data class DeviceActionPlan(
    val action: String,
    val targetNodeIndex: Int,
    val x: Int,
    val y: Int,
    val text: String,
    val narration: String
)

data class DiscoveredModels(
    val chatModels: List<String>,
    val liveModels: List<String>,
    val ttsModels: List<String> = emptyList()
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var cachedKey: String = ""

    @Volatile
    private var cachedModels: DiscoveredModels? = null

    suspend fun discoverModels(apiKey: String, forceRefresh: Boolean = false): Result<DiscoveredModels> =
        withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.length < 20) {
                return@withContext Result.failure(IllegalArgumentException("API Key সঠিক নয় বা খুব ছোট।"))
            }
            if (!forceRefresh && cachedKey == trimmed && cachedModels != null) {
                return@withContext Result.success(cachedModels!!)
            }

            runCatching {
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models?key=$trimmed&pageSize=100")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val msg = extractErrorMessage(raw) ?: "HTTP ${response.code}"
                        error("API Key / Server Error: $msg")
                    }

                    val root = JSONObject(raw)
                    val arr = root.optJSONArray("models") ?: JSONArray()
                    val chatList = mutableListOf<String>()
                    val liveList = mutableListOf<String>()
                    val ttsList = mutableListOf<String>()

                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val fullName = m.optString("name", "")
                        val id = fullName.removePrefix("models/")
                        if (id.isBlank()) continue
                        val methodsArr = m.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                        val methods = buildSet {
                            for (j in 0 until methodsArr.length()) {
                                add(methodsArr.getString(j))
                            }
                        }

                        if ("bidiGenerateContent" in methods && !id.contains("translate", ignoreCase = true)) {
                            liveList.add(id)
                        }
                        if ("generateContent" in methods && id.contains("tts", ignoreCase = true)) {
                            ttsList.add(id)
                        }
                        if ("generateContent" in methods &&
                            !id.contains("embedding", ignoreCase = true) &&
                            !id.contains("imagen", ignoreCase = true) &&
                            !id.contains("veo", ignoreCase = true) &&
                            !id.contains("tts", ignoreCase = true) &&
                            !id.contains("-live", ignoreCase = true)
                        ) {
                            chatList.add(id)
                        }
                    }

                    val sortedChat = chatList.sortedBy { chatModelRank(it) }
                    val sortedLive = liveList.sortedBy { liveModelRank(it) }
                    val discovered = DiscoveredModels(sortedChat, sortedLive, ttsList.distinct())
                    cachedKey = trimmed
                    cachedModels = discovered
                    discovered
                }
            }
        }

    suspend fun validateApiKey(apiKey: String): Result<DiscoveredModels> {
        return discoverModels(apiKey, forceRefresh = true)
    }

    /**
     * Automatically samples evenly spaced keyframes from an uploaded MP4 video using MediaMetadataRetriever
     * and asks Gemini Vision to identify every distinct posture/action/talking/idle segment and exact ms timestamps.
     */
    suspend fun analyzeVideoActions(
        apiKey: String,
        preferredModel: String,
        videoId: String,
        videoFile: File,
        displayName: String,
        durationMs: Long
    ): Result<List<VideoActionSegment>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            if (key.isBlank()) error("AI বিশ্লেষণের জন্য API Key প্রয়োজন।")
            if (!videoFile.exists()) error("ভিডিও ফাইল পাওয়া যায়নি।")

            val sampledFrames = extractSampledKeyframes(videoFile, durationMs)
            if (sampledFrames.isEmpty()) error("ভিডিও থেকে ফ্রেম পড়া যায়নি।")

            val discovered = discoverModels(key).getOrNull()
            val candidates = buildList {
                preferredModel.takeIf { it.isNotBlank() && it != "auto" }?.let { add(it) }
                discovered?.chatModels?.take(4)?.let { addAll(it) }
                addAll(listOf("gemini-2.5-flash", "gemini-2.0-flash"))
            }.distinct()

            val parts = JSONArray()
            val frameIndexSummary = StringBuilder()
            sampledFrames.forEachIndexed { idx, (timeMs, bmp) ->
                val secStr = "%.2f".format(timeMs / 1000.0)
                frameIndexSummary.appendLine("Frame ${idx + 1}: ${timeMs}ms (${secStr}s)")
                parts.put(JSONObject().put("text", "Frame ${idx + 1} at ${timeMs}ms (${secStr}s):"))
                parts.put(
                    JSONObject().apply {
                        put("inline_data", JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", bitmapToBase64(bmp, maxDim = 448))
                        })
                    }
                )
                bmp.recycle()
            }

            val instructionText = """
You are analyzing an uploaded MP4 companion character video named "$displayName" (total duration: ${durationMs}ms).
Below are ${sampledFrames.size} chronological keyframes extracted from the video with their exact timestamps in milliseconds:
$frameIndexSummary

Your task:
Identify every distinct behavior/action segment in this video so an AI companion app can play the exact right segment automatically during conversations (no manual sliders!).
- If the whole video is ONE continuous behavior (e.g. just idle breathing, just talking, just walking, or just dancing), output 1 segment covering 0 to $durationMs.
- If a 5-15 second video contains MULTIPLE actions/transitions (for example: standing idle 0-2500ms, then waving 2500-5000ms, then smiling shyly 5000-8000ms, then talking 8000-10000ms), split it cleanly into separate segments with accurate `startMs` and `endMs`.

Return ONLY a valid JSON array of 1 to 6 objects (no markdown fences):
[
  {
    "role": "idle" | "talk" | "listen" | "action",
    "title": "<short 2-5 word title in natural Bengali or English, e.g. হাসিমুখে তাকানো / কথা বলা / হাত নাড়া / নাচা>",
    "description": "<clear description of posture, facial expression, and movement>",
    "mood": "neutral" | "happy" | "romantic" | "shy" | "sad" | "angry" | "playful" | "excited",
    "startMs": <integer >= 0>,
    "endMs": <integer <= $durationMs>,
    "isLoop": <true for continuous idle/talk/listen/walk/dance/sit/lie, false for one-time gestures like wave/kiss/jump/turn>,
    "triggerKeywords": ["<Bengali keyword>", "<Hindi keyword>", "<English keyword>"]
  }
]

Role classification guide:
- "idle": calm standing/sitting/breathing/blinking/looking at camera without obvious lip movement or big action.
- "talk": visibly speaking, moving lips/jaw naturally as if talking to someone.
- "listen": attentive listening, nodding gently, tilting head with soft focus.
- "action": noticeable gesture, emotion, posture shift, dance, wave, shy blush, laugh, walk, sit, lie down, blow kiss, hair fix, etc.
Make sure every segment has `endMs - startMs >= 500` and stays within `0..$durationMs`.
""".trimIndent()

            parts.put(JSONObject().put("text", instructionText))

            val payload = JSONObject().apply {
                put("contents", JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                ))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("maxOutputTokens", 2048)
                    put("responseMimeType", "application/json")
                })
            }

            var lastErr: Throwable? = null
            for (modelId in candidates) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$key"
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val attempt = runCatching {
                    client.newCall(request).execute().use { response ->
                        val rawBody = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            error(extractErrorMessage(rawBody) ?: "Video Analysis Error (${response.code})")
                        }
                        val text = extractTextFromCandidate(rawBody)
                        parseAnalyzedSegments(text, videoId, durationMs)
                    }
                }
                if (attempt.isSuccess) {
                    val segs = attempt.getOrThrow()
                    if (segs.isNotEmpty()) return@runCatching segs
                }
                lastErr = attempt.exceptionOrNull()
            }
            throw lastErr ?: IllegalStateException("AI দিয়ে ভিডিও অ্যাকশন বিশ্লেষণ করা যায়নি।")
        }
    }

    private fun extractSampledKeyframes(videoFile: File, durationMs: Long): List<Pair<Long, Bitmap>> {
        val targetCount = when {
            durationMs <= 3000L -> 5
            durationMs <= 7000L -> 9
            durationMs <= 12000L -> 12
            else -> 15
        }
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Pair<Long, Bitmap>>()
        try {
            retriever.setDataSource(videoFile.absolutePath)
            val safeDuration = durationMs.coerceAtLeast(500L)
            for (i in 0 until targetCount) {
                val ratio = if (targetCount == 1) 0f else i.toFloat() / (targetCount - 1)
                val timeMs = (ratio * (safeDuration - 120L).coerceAtLeast(0L)).toLong()
                val timeUs = timeMs * 1000L
                val bmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bmp != null) {
                    frames.add(timeMs to bmp)
                }
            }
        } finally {
            runCatching { retriever.release() }
        }
        return frames
    }

    private fun parseAnalyzedSegments(
        rawText: String,
        videoId: String,
        durationMs: Long
    ): List<VideoActionSegment> {
        val startIdx = rawText.indexOf('[')
        val endIdx = rawText.lastIndexOf(']')
        val cleanJson = if (startIdx >= 0 && endIdx > startIdx) {
            rawText.substring(startIdx, endIdx + 1)
        } else {
            rawText.trim()
        }
        val arr = JSONArray(cleanJson)
        val parsed = mutableListOf<VideoActionSegment>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val role = VideoClipRole.fromWire(obj.optString("role", "action"))
            val rawStart = obj.optLong("startMs", 0L).coerceIn(0L, (durationMs - 500L).coerceAtLeast(0L))
            val rawEnd = obj.optLong("endMs", durationMs).coerceIn((rawStart + 500L).coerceAtMost(durationMs), durationMs)
            val title = obj.optString("title", "").trim().ifBlank { role.labelBn }
            val desc = obj.optString("description", "").trim().ifBlank { title }
            val mood = obj.optString("mood", "neutral").trim().lowercase().ifBlank { "neutral" }
            val defaultLoop = role != VideoClipRole.ACTION
            val isLoop = obj.optBoolean("isLoop", defaultLoop)
            val kwArr = obj.optJSONArray("triggerKeywords") ?: JSONArray()
            val keywords = buildList {
                for (k in 0 until kwArr.length()) {
                    val word = kwArr.optString(k, "").trim()
                    if (word.isNotBlank()) add(word)
                }
            }
            parsed.add(
                VideoActionSegment(
                    id = "${videoId}_s${i + 1}",
                    videoId = videoId,
                    role = role,
                    title = title,
                    description = desc,
                    mood = mood,
                    startMs = rawStart,
                    endMs = rawEnd,
                    isLoop = isLoop,
                    triggerKeywords = keywords
                )
            )
        }
        return parsed.take(6)
    }

    suspend fun chatWithMira(
        config: MiraConfig,
        history: List<ChatMessage>,
        memories: List<MemoryFact>,
        userMessage: String,
        cameraSnapshot: Bitmap? = null,
        onModelsResolved: (chatModel: String, liveModel: String) -> Unit = { _, _ -> }
    ): Result<GeminiChatResult> = withContext(Dispatchers.IO) {
        runCatching {
            val key = config.apiKey.trim()
            if (key.isBlank()) error("Gemini API Key দেওয়া হয়নি।")

            val discovered = discoverModels(key).getOrNull()
            if (discovered != null) {
                onModelsResolved(
                    discovered.chatModels.firstOrNull().orEmpty(),
                    discovered.liveModels.firstOrNull().orEmpty()
                )
            }

            val candidates = buildChatModelCandidates(config, discovered)
            val contents = buildContentsArray(history, userMessage, cameraSnapshot)
            val systemPrompt = SystemPrompts.buildConversationSystemPrompt(
                config = config,
                longTermMemories = memories,
                isLiveVoiceCall = false
            )

            var lastError: Throwable? = null
            for (modelId in candidates) {
                val attempt = executeChatCall(
                    key = key,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    contents = contents,
                    useSearch = config.enableLiveSearch
                )
                if (attempt.isSuccess) {
                    return@runCatching attempt.getOrThrow()
                }
                val err = attempt.exceptionOrNull()
                lastError = err

                val msg = err?.message.orEmpty().lowercase()
                if (config.enableLiveSearch && (msg.contains("tool") || msg.contains("search") || msg.contains("grounding"))) {
                    val noSearchAttempt = executeChatCall(
                        key = key,
                        modelId = modelId,
                        systemPrompt = systemPrompt,
                        contents = contents,
                        useSearch = false
                    )
                    if (noSearchAttempt.isSuccess) {
                        return@runCatching noSearchAttempt.getOrThrow()
                    }
                    lastError = noSearchAttempt.exceptionOrNull()
                }
            }

            val refreshed = discoverModels(key, forceRefresh = true).getOrNull()
            val freshTop = refreshed?.chatModels?.firstOrNull { it !in candidates }
            if (freshTop != null) {
                val retry = executeChatCall(
                    key = key,
                    modelId = freshTop,
                    systemPrompt = systemPrompt,
                    contents = contents,
                    useSearch = false
                )
                if (retry.isSuccess) {
                    onModelsResolved(freshTop, refreshed.liveModels.firstOrNull().orEmpty())
                    return@runCatching retry.getOrThrow()
                }
                lastError = retry.exceptionOrNull()
            }

            throw lastError ?: IllegalStateException("Gemini সার্ভারের সাথে সংযোগ করা যায়নি।")
        }
    }

    suspend fun planNextDeviceAction(
        apiKey: String,
        preferredModel: String,
        goal: String,
        currentPackage: String,
        uiDump: String,
        installedAppsHint: String,
        stepHistory: List<String>,
        screenshot: Bitmap? = null
    ): Result<DeviceActionPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            if (key.isBlank()) error("Gemini API Key দেওয়া হয়নি।")

            val discovered = discoverModels(key).getOrNull()
            val candidates = buildList {
                preferredModel.takeIf { it.isNotBlank() && it != "auto" }?.let { add(it) }
                discovered?.chatModels?.take(4)?.let { addAll(it) }
                addAll(listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-2.5-flash", "gemini-2.0-flash"))
            }.distinct()

            val promptText = buildString {
                appendLine("USER GOAL: $goal")
                appendLine("CURRENT PACKAGE: $currentPackage")
                appendLine("INSTALLED APPS: $installedAppsHint")
                if (stepHistory.isNotEmpty()) {
                    appendLine("RECENT STEPS:")
                    stepHistory.takeLast(25).forEachIndexed { idx, s -> appendLine("${idx + 1}. $s") }
                }
                appendLine("CURRENT INTERACTIVE UI NODES:")
                appendLine(uiDump.ifBlank { "(No accessible nodes detected; rely on screenshot or system navigation)" })
            }

            val parts = JSONArray()
            if (screenshot != null) {
                parts.put(
                    JSONObject().apply {
                        put("inline_data", JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", bitmapToBase64(screenshot, maxDim = 768))
                        })
                    }
                )
            }
            parts.put(JSONObject().put("text", promptText))

            val payload = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", SystemPrompts.DEVICE_AUTOMATION_PROMPT)))
                })
                put("contents", JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                ))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.15)
                    put("maxOutputTokens", 2048)
                    put("responseMimeType", "application/json")
                })
            }

            var lastErr: Throwable? = null
            for (modelId in candidates) {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$key"
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val attempt = runCatching {
                    client.newCall(request).execute().use { response ->
                        val rawBody = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            error(extractErrorMessage(rawBody) ?: "Automation Gemini Error (${response.code})")
                        }
                        val text = extractTextFromCandidate(rawBody)
                        val startIdx = text.indexOf('{')
                        val endIdx = text.lastIndexOf('}')
                        val cleanJson = if (startIdx >= 0 && endIdx > startIdx) {
                            text.substring(startIdx, endIdx + 1)
                        } else {
                            text.trim()
                        }
                        val obj = JSONObject(cleanJson)
                        DeviceActionPlan(
                            action = obj.optString("action", "wait"),
                            targetNodeIndex = obj.optInt("targetNodeIndex", -1),
                            x = obj.optInt("x", -1),
                            y = obj.optInt("y", -1),
                            text = obj.optString("text", ""),
                            narration = obj.optString("narration", "কাজ চলছে...")
                        )
                    }
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastErr = attempt.exceptionOrNull()
            }
            throw lastErr ?: IllegalStateException("ফোনের কাজের পরের ধাপ পাওয়া যায়নি।")
        }
    }

    private fun buildChatModelCandidates(config: MiraConfig, discovered: DiscoveredModels?): List<String> {
        val list = mutableListOf<String>()
        if (config.selectedModel.isNotBlank() && config.selectedModel != "auto") {
            list.add(config.selectedModel)
        }
        if (config.resolvedChatModel.isNotBlank()) {
            list.add(config.resolvedChatModel)
        }
        discovered?.chatModels?.take(4)?.let { list.addAll(it) }
        list.addAll(
            listOf(
                "gemini-4-hydrogen",
                "gemini-3.8-flash",
                "gemini-2.5-flash",
                "gemini-2.0-flash"
            )
        )
        return list.distinct()
    }

    private fun buildContentsArray(
        history: List<ChatMessage>,
        userMessage: String,
        cameraSnapshot: Bitmap?
    ): JSONArray {
        val contents = JSONArray()
        history.takeLast(18).forEach { msg ->
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
            )
        }

        val currentParts = JSONArray()
        if (cameraSnapshot != null) {
            currentParts.put(
                JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", bitmapToBase64(cameraSnapshot))
                    })
                }
            )
        }
        currentParts.put(JSONObject().put("text", userMessage))
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            }
        )
        return contents
    }

    private fun executeChatCall(
        key: String,
        modelId: String,
        systemPrompt: String,
        contents: JSONArray,
        useSearch: Boolean
    ): Result<GeminiChatResult> = runCatching {
        val payload = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            if (useSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.88)
                put("maxOutputTokens", 900)
            })
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$key"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error(extractErrorMessage(rawBody) ?: "Gemini API Error (${response.code})")
            }
            parseChatResponse(rawBody, modelId)
        }
    }

    private fun chatModelRank(id: String): Int {
        val s = id.lowercase()
        return when {
            s == "gemini-4-hydrogen" -> 1
            s.startsWith("gemini-4") && !s.contains("carbon") -> 2
            s.startsWith("gemini-3.8-flash") -> 3
            s.startsWith("gemini-3.5-flash") -> 4
            s.startsWith("gemini-3") && s.contains("flash") -> 5
            s == "gemini-2.5-flash" -> 6
            s.startsWith("gemini-2.5-flash") -> 7
            s == "gemini-2.0-flash" -> 8
            s.contains("flash") -> 9
            s.contains("pro") -> 15
            else -> 25
        }
    }

    private fun liveModelRank(id: String): Int {
        val s = id.lowercase()
        return when {
            s == "gemini-4-live" -> 1
            s.startsWith("gemini-4-live") -> 2
            s.startsWith("gemini-3.8-live") -> 3
            s.contains("2.5-flash-native-audio") -> 4
            s.contains("live-2.5-flash") -> 5
            s.contains("2.0-flash-live") -> 6
            s.contains("native-audio") -> 7
            s.contains("live") -> 8
            s.contains("2.0-flash-exp") -> 9
            else -> 20
        }
    }

    private fun parseChatResponse(rawBody: String, usedModel: String): GeminiChatResult {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: JSONArray()
        if (candidates.length() == 0) error("Gemini থেকে উত্তর আসেনি।")

        val candidate = candidates.getJSONObject(0)
        val rawText = extractTextFromCandidate(rawBody)

        val sources = mutableListOf<String>()
        val grounding = candidate.optJSONObject("groundingMetadata")
        val chunks = grounding?.optJSONArray("groundingChunks")
        if (chunks != null) {
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web")
                val title = web?.optString("title").orEmpty()
                val uri = web?.optString("uri").orEmpty()
                if (title.isNotBlank() || uri.isNotBlank()) {
                    sources.add(listOf(title, uri).filter { it.isNotBlank() }.joinToString(" • "))
                }
            }
        }

        val clipRegex = Regex("\\[CLIP:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val stopRegex = Regex("\\[STOP_ACTION]", RegexOption.IGNORE_CASE)
        val rememberRegex = Regex("\\[REMEMBER:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val autoRegex = Regex("\\[AUTOMATE:([^\\]]+)]", RegexOption.IGNORE_CASE)

        val clipId = clipRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        val stopAction = stopRegex.containsMatchIn(rawText)
        val rememberFacts = rememberRegex.findAll(rawText)
            .mapNotNull { it.groupValues.getOrNull(1)?.trim()?.takeIf { f -> f.isNotBlank() } }
            .toList()
        val autoMatch = autoRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()

        val cleanText = rawText
            .replace(clipRegex, "")
            .replace(stopRegex, "")
            .replace(rememberRegex, "")
            .replace(autoRegex, "")
            .trim()

        return GeminiChatResult(
            cleanReply = cleanText.ifBlank { "হুম, বলো!" },
            videoClipId = clipId,
            stopAction = stopAction,
            rememberFacts = rememberFacts,
            automationGoal = autoMatch?.takeIf { it.isNotBlank() },
            searchSources = sources.distinct().take(4),
            usedModel = usedModel
        )
    }

    private fun extractTextFromCandidate(rawBody: String): String {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (t.isNotBlank()) sb.append(t)
        }
        return sb.toString()
    }

    suspend fun synthesizeSweetSpeech(
        apiKey: String,
        text: String,
        voiceName: String = "Leda"
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            val cleanText = text.trim()
            if (key.isBlank() || cleanText.isBlank()) error("Missing API key or text")

            val discovered = discoverModels(key).getOrNull()
            val modelsToTry = buildList {
                discovered?.ttsModels?.let { addAll(it) }
                add("gemini-2.5-flash-preview-tts")
                add("gemini-2.5-pro-preview-tts")
            }.distinct()

            var lastError: Throwable? = null
            for (modelId in modelsToTry) {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().apply {
                            put("parts", JSONArray().put(
                                JSONObject().put("text", "Speak warmly, sweetly, and expressively: $cleanText")
                            ))
                        }
                    ))
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", voiceName)
                                })
                            })
                        })
                    })
                }

                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$key"
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val attempt = runCatching {
                    client.newCall(request).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            error(extractErrorMessage(raw) ?: "TTS HTTP ${response.code}")
                        }
                        val root = JSONObject(raw)
                        val parts = root.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?: error("No TTS audio parts")

                        val pcmOut = ByteArrayOutputStream()
                        for (i in 0 until parts.length()) {
                            val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                            val dataB64 = inlineData.optString("data", "")
                            if (dataB64.isNotBlank()) {
                                pcmOut.write(Base64.decode(dataB64, Base64.DEFAULT))
                            }
                        }
                        val bytes = pcmOut.toByteArray()
                        if (bytes.isEmpty()) error("Empty TTS audio")
                        bytes
                    }
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastError = attempt.exceptionOrNull()
            }

            // Fallback: 1-shot Live WebSocket audio synthesis so preview works with Live Call voices on any key tier
            val liveCandidates = buildList {
                discovered?.liveModels?.let { addAll(it) }
                addAll(
                    listOf(
                        "gemini-2.5-flash-native-audio-preview-12-2025",
                        "gemini-2.5-flash-native-audio-preview-09-2025",
                        "gemini-live-2.5-flash-native-audio",
                        "gemini-2.0-flash-live-001",
                        "gemini-4-live"
                    )
                )
            }.distinct().take(4)

            for (liveModel in liveCandidates) {
                val livePcm = synthesizeViaLiveWebSocket(key, liveModel, cleanText, voiceName)
                if (livePcm != null && livePcm.isNotEmpty()) {
                    return@runCatching livePcm
                }
            }

            throw lastError ?: IllegalStateException("TTS synthesis failed")
        }
    }

    private suspend fun synthesizeViaLiveWebSocket(
        apiKey: String,
        modelId: String,
        text: String,
        voiceName: String
    ): ByteArray? = withTimeoutOrNull(10_000L) {
        val deferred = CompletableDeferred<ByteArray?>()
        val pcmBuffer = ByteArrayOutputStream()
        val wsUrl =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
        val request = Request.Builder().url(wsUrl).build()

        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setup = JSONObject().apply {
                    put("model", "models/$modelId")
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", voiceName)
                                })
                            })
                        })
                    })
                    put("systemInstruction", JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "Read the exact sentence the user sends aloud warmly, sweetly, and expressively. Do not add any extra words."
                                )
                            )
                        )
                    })
                }
                webSocket.send(JSONObject().put("setup", setup).toString())
            }

            override fun onMessage(webSocket: WebSocket, textMsg: String) {
                handleLiveTtsMessage(webSocket, textMsg, text, pcmBuffer, deferred)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleLiveTtsMessage(webSocket, bytes.utf8(), text, pcmBuffer, deferred)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val collected = pcmBuffer.toByteArray()
                if (!deferred.isCompleted) deferred.complete(collected.takeIf { it.isNotEmpty() })
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val collected = pcmBuffer.toByteArray()
                if (!deferred.isCompleted) deferred.complete(collected.takeIf { it.isNotEmpty() })
            }
        })

        try {
            deferred.await()
        } finally {
            runCatching { socket.close(1000, "Done") }
        }
    }

    private fun handleLiveTtsMessage(
        ws: WebSocket,
        raw: String,
        targetText: String,
        pcmBuffer: ByteArrayOutputStream,
        deferred: CompletableDeferred<ByteArray?>
    ) {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (root.has("error")) {
            if (!deferred.isCompleted) deferred.complete(null)
            return
        }
        if (root.has("setupComplete")) {
            val content = JSONObject().put(
                "clientContent",
                JSONObject().apply {
                    put(
                        "turns",
                        JSONArray().put(
                            JSONObject().apply {
                                put("role", "user")
                                put("parts", JSONArray().put(JSONObject().put("text", targetText)))
                            }
                        )
                    )
                    put("turnComplete", true)
                }
            )
            ws.send(content.toString())
            return
        }

        val serverContent = root.optJSONObject("serverContent") ?: return
        val parts = serverContent.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                val mime = inlineData.optString("mimeType", "")
                val b64 = inlineData.optString("data", "")
                if (mime.startsWith("audio/pcm") && b64.isNotBlank()) {
                    pcmBuffer.write(Base64.decode(b64, Base64.DEFAULT))
                }
            }
        }
        if (serverContent.optBoolean("turnComplete", false)) {
            val bytes = pcmBuffer.toByteArray()
            if (!deferred.isCompleted) deferred.complete(bytes.takeIf { it.isNotEmpty() })
            runCatching { ws.close(1000, "TTS complete") }
        }
    }

    private fun extractErrorMessage(rawBody: String): String? {
        return runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun bitmapToBase64(bitmap: Bitmap, maxDim: Int = 640): String {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height))
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
        val baos = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 74, baos)
        if (resized !== bitmap) resized.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
