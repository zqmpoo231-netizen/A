package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.ChatMessage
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
    val automationGoal: String?,
    val searchSources: List<String>
)

data class DeviceActionPlan(
    val action: String,
    val targetNodeIndex: Int,
    val x: Int,
    val y: Int,
    val text: String,
    val narration: String
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun validateApiKey(apiKey: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.length < 20) {
            return@withContext Result.failure(IllegalArgumentException("API Key looks too short."))
        }
        runCatching {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$trimmed")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val msg = extractErrorMessage(body) ?: "HTTP ${response.code}"
                    error("Invalid API Key: $msg")
                }
                true
            }
        }
    }

    suspend fun chatWithMira(
        config: MiraConfig,
        history: List<ChatMessage>,
        userMessage: String,
        cameraSnapshot: Bitmap? = null
    ): Result<GeminiChatResult> = withContext(Dispatchers.IO) {
        runCatching {
            val key = config.apiKey.trim()
            if (key.isBlank()) error("Gemini API Key is missing.")

            val contents = JSONArray()
            history.takeLast(14).forEach { msg ->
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

            val payload = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", SystemPrompts.buildConversationSystemPrompt(config))))
                })
                put("contents", contents)
                if (config.enableLiveSearch) {
                    put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.85)
                    put("maxOutputTokens", 900)
                })
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/${config.selectedModel}:generateContent?key=$key"
            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error(extractErrorMessage(rawBody) ?: "Gemini API Error (${response.code})")
                }
                parseChatResponse(rawBody)
            }
        }
    }

    suspend fun planNextDeviceAction(
        apiKey: String,
        model: String,
        goal: String,
        currentPackage: String,
        uiDump: String,
        installedAppsHint: String,
        stepHistory: List<String>,
        screenshot: Bitmap? = null
    ): Result<DeviceActionPlan> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKey.trim()
            if (key.isBlank()) error("Gemini API Key is missing.")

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

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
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

    private fun parseChatResponse(rawBody: String): GeminiChatResult {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: JSONArray()
        if (candidates.length() == 0) error("No response from Gemini.")

        val candidate = candidates.getJSONObject(0)
        val rawText = extractTextFromCandidate(rawBody)

        // Extract grounding sources if live search triggered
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

        // Parse [POSE:...], [EXPR:...], [AUTOMATE:...]
        val poseRegex = Regex("\\[POSE:([a-zA-Z_]+)]", RegexOption.IGNORE_CASE)
        val exprRegex = Regex("\\[EXPR:([a-zA-Z_]+)]", RegexOption.IGNORE_CASE)
        val autoRegex = Regex("\\[AUTOMATE:([^\\]]+)]", RegexOption.IGNORE_CASE)

        val poseMatch = poseRegex.find(rawText)?.groupValues?.getOrNull(1)?.lowercase()
        val exprMatch = exprRegex.find(rawText)?.groupValues?.getOrNull(1)?.lowercase()
        val autoMatch = autoRegex.find(rawText)?.groupValues?.getOrNull(1)?.trim()

        val pose = AvatarPose.entries.firstOrNull { it.jsName == poseMatch }
        val expr = AvatarExpression.entries.firstOrNull { it.name.lowercase() == exprMatch || it.jsName == exprMatch }

        val cleanText = rawText
            .replace(poseRegex, "")
            .replace(exprRegex, "")
            .replace(autoRegex, "")
            .trim()

        return GeminiChatResult(
            cleanReply = cleanText.ifBlank { "হুম, বলো!" },
            pose = pose,
            expression = expr,
            automationGoal = autoMatch?.takeIf { it.isNotBlank() },
            searchSources = sources.distinct().take(4)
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
