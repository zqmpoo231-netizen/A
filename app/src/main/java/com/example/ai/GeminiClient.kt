package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.ChatMessage
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.SystemPrompts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class GeminiChatResult(
    val cleanReply: String,
    val pose: AvatarPose?,
    val expression: AvatarExpression?,
    val lookPrompt: String? = null,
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
    val liveModels: List<String>
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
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
                    val discovered = DiscoveredModels(sortedChat, sortedLive)
                    cachedKey = trimmed
                    cachedModels = discovered
                    discovered
                }
            }
        }

    suspend fun validateApiKey(apiKey: String): Result<DiscoveredModels> {
        return discoverModels(apiKey, forceRefresh = true)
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
                // First try with google_search if enabled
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

                // If search tool caused a 400 error on this model, retry same model without google_search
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

            // Force refresh model list once in case cached model list is stale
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
            val modelId = listOf(
                preferredModel.takeIf { it.isNotBlank() && it != "auto" },
                discovered?.chatModels?.firstOrNull(),
                "gemini-2.5-flash",
                "gemini-2.0-flash"
            ).firstNotNullOf { it }

            val promptText = buildString {
                appendLine("USER GOAL: $goal")
                appendLine("CURRENT PACKAGE: $currentPackage")
                appendLine("INSTALLED APPS SAMPLE: $installedAppsHint")
                if (stepHistory.isNotEmpty()) {
                    appendLine("RECENT STEPS:")
                    stepHistory.takeLast(12).forEachIndexed { idx, s -> appendLine("${idx + 1}. $s") }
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
                    put("temperature", 0.2)
                    put("maxOutputTokens", 450)
                    put("responseMimeType", "application/json")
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
                    error(extractErrorMessage(rawBody) ?: "Automation Gemini Error (${response.code})")
                }
                val text = extractTextFromCandidate(rawBody)
                val cleanJson = text.trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val obj = JSONObject(cleanJson)
                DeviceActionPlan(
                    action = obj.optString("action", "wait"),
                    targetNodeIndex = obj.optInt("targetNodeIndex", -1),
                    x = obj.optInt("x", -1),
                    y = obj.optInt("y", -1),
                    text = obj.optString("text", ""),
                    narration = obj.optString("narration", "Working on your task...")
                )
            }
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

        val poseRegex = Regex("\\[POSE:([a-zA-Z_]+)]", RegexOption.IGNORE_CASE)
        val exprRegex = Regex("\\[EXPR:([a-zA-Z_]+)]", RegexOption.IGNORE_CASE)
        val lookRegex = Regex("\\[CHANGE_LOOK:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val rememberRegex = Regex("\\[REMEMBER:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val autoRegex = Regex("\\[AUTOMATE:([^\\]]+)]", RegexOption.IGNORE_CASE)

        val poseMatch = poseRegex.find(rawText)?.groupValues?.getOrNull(1)?.lowercase()
        val exprMatch = exprRegex.find(rawText)?.groupValues?.getOrNull(1)?.lowercase()
        val lookMatch = lookRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()
        val rememberFacts = rememberRegex.findAll(rawText)
            .mapNotNull { it.groupValues.getOrNull(1)?.trim()?.takeIf { f -> f.isNotBlank() } }
            .toList()
        val autoMatch = autoRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()

        val pose = AvatarPose.entries.firstOrNull { it.jsName == poseMatch }
        val expr = AvatarExpression.entries.firstOrNull { it.name.lowercase() == exprMatch || it.jsName == exprMatch }

        val cleanText = rawText
            .replace(poseRegex, "")
            .replace(exprRegex, "")
            .replace(lookRegex, "")
            .replace(rememberRegex, "")
            .replace(autoRegex, "")
            .trim()

        return GeminiChatResult(
            cleanReply = cleanText.ifBlank { "হুম, বলো!" },
            pose = pose,
            expression = expr,
            lookPrompt = lookMatch?.takeIf { it.isNotBlank() },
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

            val modelsToTry = listOf("gemini-2.5-flash-preview-tts", "gemini-2.5-pro-preview-tts")
            var lastError: Throwable? = null

            for (modelId in modelsToTry) {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().apply {
                            put("parts", JSONArray().put(
                                JSONObject().put("text", "Speak warmly, naturally, and expressively: $cleanText")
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
                                val bytes = Base64.decode(dataB64, Base64.DEFAULT)
                                pcmOut.write(bytes)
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
            throw lastError ?: IllegalStateException("TTS synthesis failed")
        }
    }

    suspend fun generateRealisticLook(
        apiKey: String,
        baseBitmap: Bitmap,
        lookInstruction: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            if (key.isBlank()) error("Gemini API Key দেওয়া হয়নি।")

            val discovered = discoverModels(key).getOrNull()
            val discoveredImageModels = (discovered?.chatModels.orEmpty() + listOf(
                "gemini-2.5-flash-image",
                "gemini-2.5-flash-image-preview",
                "gemini-2.0-flash-preview-image-generation",
                "gemini-2.0-flash-exp-image-generation"
            )).filter {
                it.contains("image", ignoreCase = true)
            }.distinct()

            val fullPrompt = "Keep the EXACT same woman's face, facial features, eyes, nose, smile, skin tone, and hair identity from the reference image. " +
                "Generate an ultra-photorealistic 85mm DSLR studio portrait of her against a clean seamless pitch-dark #0B091A obsidian background with soft subtle rim lighting: $lookInstruction. " +
                "Real human photography, natural skin texture, zero cartoon, zero anime, zero 3D render."

            var lastErr: Throwable? = null
            for (modelId in discoveredImageModels) {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("inline_data", JSONObject().apply {
                                        put("mime_type", "image/jpeg")
                                        put("data", bitmapToBase64(baseBitmap, maxDim = 768))
                                    })
                                })
                                put(JSONObject().put("text", fullPrompt))
                            })
                        }
                    ))
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().put("IMAGE").put("TEXT"))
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
                            error(extractErrorMessage(raw) ?: "Image Gen HTTP ${response.code}")
                        }
                        val root = JSONObject(raw)
                        val parts = root.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                            ?: error("No generated image parts")

                        var outBytes: ByteArray? = null
                        for (i in 0 until parts.length()) {
                            val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData")
                                ?: parts.optJSONObject(i)?.optJSONObject("inline_data")
                                ?: continue
                            val dataB64 = inlineData.optString("data", "")
                            if (dataB64.isNotBlank()) {
                                outBytes = Base64.decode(dataB64, Base64.DEFAULT)
                                break
                            }
                        }
                        outBytes ?: error("Model returned text without image")
                    }
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastErr = attempt.exceptionOrNull()
            }
            throw lastErr ?: IllegalStateException("Image generation failed")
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
        resized.compress(Bitmap.CompressFormat.JPEG, 72, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
