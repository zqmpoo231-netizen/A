package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.ChatMessage
import com.example.data.ImportedPhotoAsset
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.PhotoRigData
import com.example.data.SystemPrompts
import com.example.photo.PhotoRigAnalyzer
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class GeminiChatResult(
    val cleanReply: String,
    val photoLookId: String?,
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
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val fastTtsClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3200, TimeUnit.MILLISECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var cachedKey: String = ""

    @Volatile
    private var cachedModels: DiscoveredModels? = null

    @Volatile
    private var cloudTtsCooldownUntilMs: Long = 0L

    private val deadModels = ConcurrentHashMap.newKeySet<String>()
    private val modelsRejectingThinking = ConcurrentHashMap.newKeySet<String>()

    private fun isDeprecatedOrDead(modelId: String): Boolean {
        val id = modelId.removePrefix("models/").trim().lowercase()
        if (id.isBlank() || id == "auto") return false
        return id in deadModels || id.contains("2.0-flash")
    }

    private fun markDeadIfModelError(modelId: String, errorMsg: String?) {
        val msg = errorMsg.orEmpty().lowercase()
        if (msg.contains("no longer available") ||
            msg.contains("is not found") ||
            msg.contains("not supported") ||
            msg.contains("does not exist") ||
            msg.contains("deprecated")
        ) {
            deadModels.add(modelId.removePrefix("models/").trim().lowercase())
            Regex("models/([a-z0-9._-]+)").find(msg)?.groupValues?.getOrNull(1)?.let { named ->
                deadModels.add(named)
            }
        }
    }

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

                        if (isDeprecatedOrDead(id)) continue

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
     * Automatically inspects any uploaded photo (small, full-body, portrait, or wide) with:
     * 1) On-device ML Kit Face Contours for exact pixel-space eye/lip/nose/chin anchors.
     * 2) Gemini Vision to understand her outfit/look, mood, trigger keywords, body/hand anchors,
     *    and stylized face fallback only if ML Kit didn't detect contours.
     */
    suspend fun analyzeBodyPhoto(
        apiKey: String,
        preferredModel: String,
        existingAsset: ImportedPhotoAsset,
        photoFile: File
    ): Result<ImportedPhotoAsset> = withContext(Dispatchers.IO) {
        runCatching {
            if (!photoFile.exists()) error("ছবিটি পাওয়া যায়নি।")

            val mlRig = PhotoRigAnalyzer.detectFaceRig(photoFile)
            val key = apiKey.trim()
            if (key.isBlank()) {
                return@runCatching existingAsset.copy(
                    rig = mlRig ?: PhotoRigData(hasFace = false),
                    analyzedByAi = false
                )
            }

            val bmp = decodeScaledBitmap(photoFile, maxDim = 768) ?: error("ছবিটি লোড করা যায়নি।")
            val b64 = try {
                bitmapToBase64(bmp, maxDim = 720)
            } finally {
                bmp.recycle()
            }

            val discovered = discoverModels(key, forceRefresh = isDeprecatedOrDead(preferredModel)).getOrNull()
            val candidates = buildList {
                preferredModel.takeIf { it.isNotBlank() && it != "auto" && !isDeprecatedOrDead(it) }?.let { add(it) }
                discovered?.chatModels?.filterNot { isDeprecatedOrDead(it) }?.take(3)?.let { addAll(it) }
                addAll(listOf("gemini-3.8-flash", "gemini-2.5-flash"))
            }.filterNot { isDeprecatedOrDead(it) }.distinct().take(3)

            val prompt = """
Analyze this companion photo so the AI companion knows what she looks like / is wearing in this look and can softly animate the body in real time.
Return ONLY a single valid JSON object (no markdown fences) with these exact fields:
{
  "title": "<short 2-5 word title in natural Bengali describing this look, e.g. লাল শাড়িতে রোমান্টিক লুক / ক্যাজুয়াল হুডি লুক>",
  "outfitSummary": "<1 sentence in Bengali describing dress, color, hair, expression, and pose>",
  "mood": "neutral" | "happy" | "romantic" | "shy" | "playful" | "cozy" | "sad" | "angry",
  "triggerKeywords": ["<Bengali keyword>", "<Hindi keyword>", "<English keyword>", ... 5 to 8 keywords],
  "shoulderY": <normalized 0.0..1.0 vertical coordinate of shoulders>,
  "torsoBottomY": <normalized 0.0..1.0 vertical coordinate of waist/torso bottom>,
  "hasLeftHand": <true if left hand/arm is clearly visible, else false>,
  "leftHandX": <0.0..1.0 normalized X of visible left hand>,
  "leftHandY": <0.0..1.0 normalized Y of visible left hand>,
  "hasRightHand": <true if right hand/arm is clearly visible, else false>,
  "rightHandX": <0.0..1.0 normalized X of visible right hand>,
  "rightHandY": <0.0..1.0 normalized Y of visible right hand>,
  "hasVisibleFace": <true ONLY if a clear human/anime face with eyes & lips is visible>,
  "faceCenterX": <0.0..1.0>,
  "faceCenterY": <0.0..1.0>,
  "faceWidth": <0.0..1.0>,
  "faceHeight": <0.0..1.0>,
  "leftEyeX": <0.0..1.0>,
  "leftEyeY": <0.0..1.0>,
  "rightEyeX": <0.0..1.0>,
  "rightEyeY": <0.0..1.0>,
  "noseBottomY": <0.0..1.0>,
  "mouthCenterX": <0.0..1.0>,
  "mouthCenterY": <0.0..1.0>,
  "mouthWidth": <0.0..1.0>,
  "chinY": <0.0..1.0>
}
Rules:
- All coordinates must be normalized ratios between 0.0 and 1.0 relative to full image width and height.
- If no clear face is visible (e.g. silhouette, back turned, object only), set "hasVisibleFace": false.
""".trimIndent()

            val parts = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("inline_data", JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", b64)
                        })
                    }
                )
                put(JSONObject().put("text", prompt))
            }

            val payload = JSONObject().apply {
                put("contents", JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", parts)
                    }
                ))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.15)
                    put("maxOutputTokens", 1200)
                    put("responseMimeType", "application/json")
                })
            }

            var lastErr: Throwable? = null
            for (modelId in candidates) {
                if (isDeprecatedOrDead(modelId)) continue
                val attempt = executePhotoAnalysisCall(key, modelId, payload, existingAsset, mlRig)
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                val err = attempt.exceptionOrNull()
                markDeadIfModelError(modelId, err?.message)
                lastErr = err
            }
            throw lastErr ?: IllegalStateException("AI দিয়ে ছবিটি চেনা যায়নি।")
        }
    }

    private fun executePhotoAnalysisCall(
        key: String,
        modelId: String,
        basePayload: JSONObject,
        existingAsset: ImportedPhotoAsset,
        mlRig: PhotoRigData?
    ): Result<ImportedPhotoAsset> {
        val includeNoThinking = modelId !in modelsRejectingThinking && modelId.contains("flash", ignoreCase = true)
        val attempt1 = runSinglePhotoAnalysis(key, modelId, withThinkingZero(basePayload, modelId, includeNoThinking), existingAsset, mlRig)
        if (attempt1.isSuccess) return attempt1
        val msg = attempt1.exceptionOrNull()?.message.orEmpty().lowercase()
        if (includeNoThinking && (msg.contains("thinking") || msg.contains("budget") || msg.contains("level") || msg.contains("unknown name"))) {
            modelsRejectingThinking.add(modelId)
            return runSinglePhotoAnalysis(key, modelId, basePayload, existingAsset, mlRig)
        }
        return attempt1
    }

    private fun runSinglePhotoAnalysis(
        key: String,
        modelId: String,
        payload: JSONObject,
        existingAsset: ImportedPhotoAsset,
        mlRig: PhotoRigData?
    ): Result<ImportedPhotoAsset> = runCatching {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$key"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error(extractErrorMessage(rawBody) ?: "Photo Analysis Error (${response.code})")
            }
            val rawText = extractTextFromCandidate(rawBody)
            parseAnalyzedPhotoJson(rawText, existingAsset, mlRig)
        }
    }

    private fun parseAnalyzedPhotoJson(
        rawText: String,
        existingAsset: ImportedPhotoAsset,
        mlRig: PhotoRigData?
    ): ImportedPhotoAsset {
        val startIdx = rawText.indexOf('{')
        val endIdx = rawText.lastIndexOf('}')
        val cleanJson = if (startIdx >= 0 && endIdx > startIdx) {
            rawText.substring(startIdx, endIdx + 1)
        } else {
            rawText.trim()
        }
        val obj = JSONObject(cleanJson)
        val title = obj.optString("title", "").trim().ifBlank { existingAsset.title }
        val outfitSummary = obj.optString("outfitSummary", "").trim().ifBlank { title }
        val mood = obj.optString("mood", "neutral").trim().lowercase().ifBlank { "neutral" }
        val kwArr = obj.optJSONArray("triggerKeywords") ?: JSONArray()
        val keywords = buildList {
            for (i in 0 until kwArr.length()) {
                val w = kwArr.optString(i, "").trim()
                if (w.isNotBlank()) add(w)
            }
        }

        val shoulderY = obj.optDouble("shoulderY", (mlRig?.shoulderY ?: 0.54f).toDouble()).toFloat().coerceIn(0.10f, 0.85f)
        val torsoBottomY = obj.optDouble("torsoBottomY", (mlRig?.torsoBottomY ?: 0.88f).toDouble()).toFloat()
            .coerceIn((shoulderY + 0.08f).coerceAtMost(0.95f), 0.99f)

        val hasLeftHand = obj.optBoolean("hasLeftHand", false)
        val leftHandX = obj.optDouble("leftHandX", 0.28).toFloat().coerceIn(0.05f, 0.95f)
        val leftHandY = obj.optDouble("leftHandY", 0.72).toFloat().coerceIn(0.10f, 0.95f)
        val hasRightHand = obj.optBoolean("hasRightHand", false)
        val rightHandX = obj.optDouble("rightHandX", 0.72).toFloat().coerceIn(0.05f, 0.95f)
        val rightHandY = obj.optDouble("rightHandY", 0.72).toFloat().coerceIn(0.10f, 0.95f)

        // Prefer pixel-exact ML Kit facial contours first; only fall back to Vision geometry
        // if Vision confirms a valid geometric face (eyeY < noseBottomY < mouthCenterY < chinY).
        val baseRig = if (mlRig != null && mlRig.hasFace) {
            mlRig
        } else {
            buildValidatedVisionFaceRig(obj)
        }

        val mergedRig = baseRig.copy(
            shoulderY = shoulderY,
            torsoBottomY = torsoBottomY,
            hasLeftHand = hasLeftHand,
            leftHandX = leftHandX,
            leftHandY = leftHandY,
            hasRightHand = hasRightHand,
            rightHandX = rightHandX,
            rightHandY = rightHandY
        )

        return existingAsset.copy(
            title = title,
            outfitSummary = outfitSummary,
            mood = mood,
            triggerKeywords = keywords,
            rig = mergedRig,
            analyzedByAi = true
        )
    }

    private fun buildValidatedVisionFaceRig(obj: JSONObject): PhotoRigData {
        if (!obj.optBoolean("hasVisibleFace", false)) {
            return PhotoRigData(hasFace = false)
        }
        val fCx = obj.optDouble("faceCenterX", -1.0).toFloat()
        val fCy = obj.optDouble("faceCenterY", -1.0).toFloat()
        val fW = obj.optDouble("faceWidth", -1.0).toFloat()
        val fH = obj.optDouble("faceHeight", -1.0).toFloat()
        val lEx = obj.optDouble("leftEyeX", -1.0).toFloat()
        val lEy = obj.optDouble("leftEyeY", -1.0).toFloat()
        val rEx = obj.optDouble("rightEyeX", -1.0).toFloat()
        val rEy = obj.optDouble("rightEyeY", -1.0).toFloat()
        val noseY = obj.optDouble("noseBottomY", -1.0).toFloat()
        val mCx = obj.optDouble("mouthCenterX", -1.0).toFloat()
        val mCy = obj.optDouble("mouthCenterY", -1.0).toFloat()
        val mW = obj.optDouble("mouthWidth", -1.0).toFloat()
        val chinY = obj.optDouble("chinY", -1.0).toFloat()

        val allValid = listOf(fCx, fCy, fW, fH, lEx, lEy, rEx, rEy, noseY, mCx, mCy, mW, chinY)
            .all { it in 0.02f..0.98f }
        val avgEyeY = (lEy + rEy) * 0.5f
        val geometrySane = allValid &&
            fW >= 0.04f && fH >= 0.05f &&
            avgEyeY < noseY && noseY < mCy && mCy < chinY

        if (!geometrySane) return PhotoRigData(hasFace = false)

        val eyeRx = (fW * 0.11f).coerceIn(0.008f, 0.06f)
        val eyeRy = (fH * 0.042f).coerceIn(0.004f, 0.03f)
        val mouthHalfW = (mW * 0.5f).coerceIn(fW * 0.13f, fW * 0.38f)
        val lipOffset = (fH * 0.028f).coerceIn(0.004f, 0.025f)

        return PhotoRigData(
            hasFace = true,
            faceCenterX = fCx,
            faceCenterY = fCy,
            faceWidth = fW,
            faceHeight = fH,
            leftEyeX = lEx,
            leftEyeY = lEy,
            leftEyeRx = eyeRx,
            leftEyeRy = eyeRy,
            rightEyeX = rEx,
            rightEyeY = rEy,
            rightEyeRx = eyeRx,
            rightEyeRy = eyeRy,
            noseBottomY = noseY,
            mouthCenterX = mCx,
            mouthCenterY = mCy,
            upperLipY = (mCy - lipOffset).coerceAtLeast(noseY + 0.004f),
            lowerLipY = (mCy + lipOffset).coerceAtMost(chinY - 0.005f),
            mouthHalfWidth = mouthHalfW,
            chinY = chinY,
            isMlKitVerified = false
        )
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

            val hasValidResolvedChat = (config.selectedModel.isNotBlank() && config.selectedModel != "auto" && !isDeprecatedOrDead(config.selectedModel)) ||
                (config.resolvedChatModel.isNotBlank() && !isDeprecatedOrDead(config.resolvedChatModel))

            val discovered = if (!hasValidResolvedChat || isDeprecatedOrDead(config.resolvedChatModel)) {
                discoverModels(
                    key,
                    forceRefresh = isDeprecatedOrDead(config.resolvedChatModel)
                ).getOrNull()?.also { d ->
                    onModelsResolved(
                        d.chatModels.firstOrNull().orEmpty(),
                        d.liveModels.firstOrNull().orEmpty()
                    )
                }
            } else null

            val candidates = buildChatModelCandidates(config, discovered)
            val contents = buildContentsArray(history, userMessage, cameraSnapshot)
            val systemPrompt = SystemPrompts.buildConversationSystemPrompt(
                config = config,
                longTermMemories = memories,
                isLiveVoiceCall = false
            )
            val shouldSearch = shouldUseLiveSearch(userMessage, config.enableLiveSearch)

            var lastError: Throwable? = null
            for (modelId in candidates) {
                if (isDeprecatedOrDead(modelId)) continue
                val attempt = executeChatCallWithFastConfig(
                    key = key,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    contents = contents,
                    useSearch = shouldSearch
                )
                if (attempt.isSuccess) {
                    return@runCatching attempt.getOrThrow()
                }
                val err = attempt.exceptionOrNull()
                markDeadIfModelError(modelId, err?.message)
                lastError = err

                val msg = err?.message.orEmpty().lowercase()
                if (config.enableLiveSearch && (msg.contains("tool") || msg.contains("search") || msg.contains("grounding"))) {
                    val noSearchAttempt = executeChatCallWithFastConfig(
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
            val freshTop = refreshed?.chatModels?.firstOrNull { it !in candidates && !isDeprecatedOrDead(it) }
            if (freshTop != null) {
                val retry = executeChatCallWithFastConfig(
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

            val hasPreferred = preferredModel.isNotBlank() && preferredModel != "auto" && !isDeprecatedOrDead(preferredModel)
            val discovered = if (!hasPreferred) {
                discoverModels(key, forceRefresh = isDeprecatedOrDead(preferredModel)).getOrNull()
            } else null
            val candidates = buildList {
                preferredModel.takeIf { it.isNotBlank() && it != "auto" && !isDeprecatedOrDead(it) }?.let { add(it) }
                discovered?.chatModels?.filterNot { isDeprecatedOrDead(it) }?.take(2)?.let { addAll(it) }
                addAll(listOf("gemini-3.8-flash", "gemini-2.5-flash"))
            }.filterNot { isDeprecatedOrDead(it) }.distinct().take(2)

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
                            put("data", bitmapToBase64(screenshot, maxDim = 640))
                        })
                    }
                )
            }
            parts.put(JSONObject().put("text", promptText))

            val basePayload = JSONObject().apply {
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
                    put("temperature", 0.1)
                    put("maxOutputTokens", 512)
                    put("responseMimeType", "application/json")
                })
            }

            var lastErr: Throwable? = null
            for (modelId in candidates) {
                if (isDeprecatedOrDead(modelId)) continue
                val includeNoThinking = modelId !in modelsRejectingThinking && modelId.contains("flash", ignoreCase = true)
                val attempt = runSingleAutomationPlan(key, modelId, withThinkingZero(basePayload, modelId, includeNoThinking))
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()

                val msg = attempt.exceptionOrNull()?.message.orEmpty().lowercase()
                if (includeNoThinking && (msg.contains("thinking") || msg.contains("budget") || msg.contains("level") || msg.contains("unknown name"))) {
                    modelsRejectingThinking.add(modelId)
                    val retry = runSingleAutomationPlan(key, modelId, basePayload)
                    if (retry.isSuccess) return@runCatching retry.getOrThrow()
                    lastErr = retry.exceptionOrNull()
                } else {
                    markDeadIfModelError(modelId, attempt.exceptionOrNull()?.message)
                    lastErr = attempt.exceptionOrNull()
                }
            }
            throw lastErr ?: IllegalStateException("ফোনের কাজের পরের ধাপ পাওয়া যায়নি।")
        }
    }

    private fun runSingleAutomationPlan(
        key: String,
        modelId: String,
        payload: JSONObject
    ): Result<DeviceActionPlan> = runCatching {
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

    private fun buildChatModelCandidates(config: MiraConfig, discovered: DiscoveredModels?): List<String> {
        val list = mutableListOf<String>()
        if (config.selectedModel.isNotBlank() && config.selectedModel != "auto" && !isDeprecatedOrDead(config.selectedModel)) {
            list.add(config.selectedModel)
        }
        if (config.resolvedChatModel.isNotBlank() && !isDeprecatedOrDead(config.resolvedChatModel)) {
            list.add(config.resolvedChatModel)
        }
        discovered?.chatModels?.filterNot { isDeprecatedOrDead(it) }?.take(3)?.let { list.addAll(it) }
        list.addAll(
            listOf(
                "gemini-3.8-flash",
                "gemini-2.5-flash"
            )
        )
        return list.filterNot { isDeprecatedOrDead(it) }.distinct().take(3)
    }

    internal fun buildThinkingConfigForModel(modelId: String): JSONObject {
        return if (modelId.contains("3.", ignoreCase = true) || modelId.startsWith("gemini-3", ignoreCase = true)) {
            JSONObject().put("thinkingLevel", "MINIMAL")
        } else {
            JSONObject().put("thinkingBudget", 0)
        }
    }

    internal fun shouldUseLiveSearch(userMessage: String, enableLiveSearch: Boolean): Boolean {
        if (!enableLiveSearch) return false
        if (com.example.data.AutomationIntentParser.detectAutomationGoal(userMessage) != null) return false
        val lower = userMessage.trim().lowercase()
        if (lower.length < 4) return false
        val webCues = listOf(
            "সার্চ", "গুগল", "খবর", "নিউজ", "আবহাওয়া", "আবহাওয়া", "বৃষ্টি", "তাপমাত্রা",
            "দাম", "রেট", "স্কোর", "ম্যাচ", "খেলা", "আজকে", "আজকের", "এখনকার", "কয়টা বাজে",
            "সময়", "তারিখ", "সর্বশেষ", "লেটেস্ট", "কিভাবে", "কোন দেশে", "রাজধানী",
            "सर्च", "गूगल", "खबर", "न्यूज़", "मौसम", "तापमान", "कीमत", "रेट", "स्कोर", "मैच",
            "आज की", "तारीख", "समय", "लेटेस्ट",
            "search", "google", "news", "weather", "temperature", "price", "score", "match",
            "latest", "today", "current", "live", "who is", "what is the", "when is"
        )
        return webCues.any { lower.contains(it) }
    }

    private fun withThinkingZero(payload: JSONObject, modelId: String, enableZeroThinking: Boolean): JSONObject {
        if (!enableZeroThinking) return payload
        return runCatching {
            val copy = JSONObject(payload.toString())
            val genCfg = copy.optJSONObject("generationConfig") ?: JSONObject()
            genCfg.put("thinkingConfig", buildThinkingConfigForModel(modelId))
            copy.put("generationConfig", genCfg)
            copy
        }.getOrDefault(payload)
    }

    private fun buildContentsArray(
        history: List<ChatMessage>,
        userMessage: String,
        cameraSnapshot: Bitmap?
    ): JSONArray {
        val contents = JSONArray()
        history.takeLast(10).forEach { msg ->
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

    private fun executeChatCallWithFastConfig(
        key: String,
        modelId: String,
        systemPrompt: String,
        contents: JSONArray,
        useSearch: Boolean
    ): Result<GeminiChatResult> {
        val disableThinking = modelId !in modelsRejectingThinking && modelId.contains("flash", ignoreCase = true)
        val first = executeChatCall(key, modelId, systemPrompt, contents, useSearch, disableThinking)
        if (first.isSuccess) return first
        val msg = first.exceptionOrNull()?.message.orEmpty().lowercase()
        if (disableThinking && (msg.contains("thinking") || msg.contains("budget") || msg.contains("level") || msg.contains("unknown name"))) {
            modelsRejectingThinking.add(modelId)
            return executeChatCall(key, modelId, systemPrompt, contents, useSearch, disableThinking = false)
        }
        return first
    }

    private fun executeChatCall(
        key: String,
        modelId: String,
        systemPrompt: String,
        contents: JSONArray,
        useSearch: Boolean,
        disableThinking: Boolean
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
                put("temperature", 0.85)
                put("maxOutputTokens", 380)
                if (disableThinking) {
                    put("thinkingConfig", buildThinkingConfigForModel(modelId))
                }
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
            s.contains("2.0-flash") -> 99
            s.startsWith("gemini-3") && s.contains("flash") && !s.contains("lite") -> 1
            s == "gemini-2.5-flash" -> 2
            s.startsWith("gemini-2.5-flash") && !s.contains("lite") -> 3
            s.contains("flash-lite") -> 6
            s.contains("flash") -> 8
            s.contains("pro") -> 15
            else -> 25
        }
    }

    private fun liveModelRank(id: String): Int {
        val s = id.lowercase()
        return when {
            s.contains("2.0-flash") -> 99
            s.contains("native-audio") && s.contains("3.") -> 1
            s.contains("2.5-flash-native-audio") -> 2
            s.contains("live-2.5-flash") -> 3
            s.contains("native-audio") -> 4
            s.contains("live") -> 5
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

        val photoRegex = Regex("\\[PHOTO:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val rememberRegex = Regex("\\[REMEMBER:([^\\]]+)]", RegexOption.IGNORE_CASE)
        val autoRegex = Regex("\\[AUTOMATE:([^\\]]+)]", RegexOption.IGNORE_CASE)

        val photoLookId = photoRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        val rememberFacts = rememberRegex.findAll(rawText)
            .mapNotNull { it.groupValues.getOrNull(1)?.trim()?.takeIf { f -> f.isNotBlank() } }
            .toList()
        val autoMatch = autoRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()

        val cleanText = rawText
            .replace(photoRegex, "")
            .replace(rememberRegex, "")
            .replace(autoRegex, "")
            .trim()

        return GeminiChatResult(
            cleanReply = cleanText.ifBlank { "হুম, বলো!" },
            photoLookId = photoLookId,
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
        voiceName: String = "Leda",
        allowSlowLiveFallback: Boolean = true
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            val cleanText = text.trim()
            if (key.isBlank() || cleanText.isBlank()) error("Missing API key or text")

            if (!allowSlowLiveFallback && System.currentTimeMillis() < cloudTtsCooldownUntilMs) {
                error("Cloud TTS temporarily on cooldown for instant speech")
            }

            val discovered = if (cachedKey == key && cachedModels != null) cachedModels else null
            val modelsToTry = buildList {
                discovered?.ttsModels?.filterNot { isDeprecatedOrDead(it) }?.let { addAll(it) }
                if (isEmpty()) add("gemini-2.5-flash-preview-tts")
            }.filterNot { isDeprecatedOrDead(it) }.distinct().take(1)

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
                    fastTtsClient.newCall(request).execute().use { response ->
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
                if (attempt.isSuccess) {
                    cloudTtsCooldownUntilMs = 0L
                    return@runCatching attempt.getOrThrow()
                }
                val errMsg = attempt.exceptionOrNull()?.message
                markDeadIfModelError(modelId, errMsg)
                if (!allowSlowLiveFallback) {
                    cloudTtsCooldownUntilMs = System.currentTimeMillis() + 60_000L
                }
                lastError = attempt.exceptionOrNull()
            }

            // Live WebSocket 1-shot audio fallback is only run for Settings voice preview or fast 1st candidate,
            // never stalling normal chat replies across 4 WebSocket timeouts.
            if (allowSlowLiveFallback) {
                val liveCandidates = buildList {
                    discovered?.liveModels?.filterNot { isDeprecatedOrDead(it) }?.let { addAll(it) }
                    addAll(
                        listOf(
                            "gemini-2.5-flash-native-audio-preview-12-2025",
                            "gemini-live-2.5-flash-native-audio"
                        )
                    )
                }.filterNot { isDeprecatedOrDead(it) }.distinct().take(2)

                for (liveModel in liveCandidates) {
                    val livePcm = synthesizeViaLiveWebSocket(key, liveModel, cleanText, voiceName)
                    if (livePcm != null && livePcm.isNotEmpty()) {
                        return@runCatching livePcm
                    }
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
    ): ByteArray? = withTimeoutOrNull(7500L) {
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

    private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while ((opts.outWidth / sample) > maxDim || (opts.outHeight / sample) > maxDim) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        }.getOrNull()
    }

    private fun bitmapToBase64(bitmap: Bitmap, maxDim: Int = 640): String {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height))
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
        val baos = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 76, baos)
        if (resized !== bitmap) resized.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
