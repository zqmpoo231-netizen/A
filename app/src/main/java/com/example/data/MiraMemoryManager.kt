package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

class MiraMemoryManager(private val context: Context) {

    private val memoryDir: File
        get() = File(context.filesDir, "mira_memory").apply { if (!exists()) mkdirs() }

    private val chatFile: File
        get() = File(memoryDir, "chat_history.json")

    private val factsFile: File
        get() = File(memoryDir, "user_memories.json")

    suspend fun loadChatHistory(): List<ChatMessage> = withContext(Dispatchers.IO) {
        if (!chatFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(chatFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val poseName = o.optString("poseApplied", "")
                    val sourcesArr = o.optJSONArray("searchSources") ?: JSONArray()
                    val sources = buildList {
                        for (j in 0 until sourcesArr.length()) {
                            add(sourcesArr.getString(j))
                        }
                    }
                    add(
                        ChatMessage(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            isUser = o.optBoolean("isUser", true),
                            text = o.optString("text", ""),
                            poseApplied = AvatarPose.entries.firstOrNull { it.name == poseName },
                            searchSources = sources,
                            automationTask = o.optString("automationTask", "").takeIf { it.isNotBlank() },
                            timestamp = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveChatHistory(messages: List<ChatMessage>) = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = messages.takeLast(120)
            val arr = JSONArray()
            trimmed.forEach { msg ->
                arr.put(
                    JSONObject().apply {
                        put("id", msg.id)
                        put("isUser", msg.isUser)
                        put("text", msg.text)
                        put("poseApplied", msg.poseApplied?.name ?: "")
                        put("searchSources", JSONArray(msg.searchSources))
                        put("automationTask", msg.automationTask ?: "")
                        put("timestamp", msg.timestamp)
                    }
                )
            }
            chatFile.writeText(arr.toString())
        }
    }

    suspend fun clearChatHistory() = withContext(Dispatchers.IO) {
        runCatching { if (chatFile.exists()) chatFile.delete() }
    }

    suspend fun loadMemoryFacts(): List<MemoryFact> = withContext(Dispatchers.IO) {
        if (!factsFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(factsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val fact = o.optString("fact", "").trim()
                    if (fact.isNotBlank()) {
                        add(
                            MemoryFact(
                                id = o.optString("id", UUID.randomUUID().toString()),
                                fact = fact,
                                createdAt = o.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun addMemoryFact(fact: String): List<MemoryFact> = withContext(Dispatchers.IO) {
        val clean = fact.trim()
        if (clean.isBlank()) return@withContext loadMemoryFacts()
        val current = loadMemoryFacts().toMutableList()
        val exists = current.any { it.fact.equals(clean, ignoreCase = true) }
        if (!exists) {
            current.add(0, MemoryFact(fact = clean))
            val capped = current.take(60)
            saveMemoryFacts(capped)
            capped
        } else {
            current
        }
    }

    suspend fun deleteMemoryFact(id: String): List<MemoryFact> = withContext(Dispatchers.IO) {
        val updated = loadMemoryFacts().filterNot { it.id == id }
        saveMemoryFacts(updated)
        updated
    }

    suspend fun clearAllMemories() = withContext(Dispatchers.IO) {
        runCatching { if (factsFile.exists()) factsFile.delete() }
    }

    private fun saveMemoryFacts(facts: List<MemoryFact>) {
        runCatching {
            val arr = JSONArray()
            facts.forEach { f ->
                arr.put(
                    JSONObject().apply {
                        put("id", f.id)
                        put("fact", f.fact)
                        put("createdAt", f.createdAt)
                    }
                )
            }
            factsFile.writeText(arr.toString())
        }
    }
}
