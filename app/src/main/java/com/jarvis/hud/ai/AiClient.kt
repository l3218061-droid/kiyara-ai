package com.jarvis.hud.ai

import com.jarvis.hud.data.AiConfig
import com.jarvis.hud.data.AiProvider
import com.jarvis.hud.data.ChatMessage
import com.jarvis.hud.data.MemoryItem
import com.jarvis.hud.data.NoteItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AiClient {

    suspend fun sendMessage(
        config: AiConfig,
        userText: String,
        history: List<ChatMessage>,
        memories: List<MemoryItem>,
        notes: List<NoteItem>,
        batterySummary: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val systemPrompt = buildSystemPrompt(config, memories, notes, batterySummary)
            val recentHistory = history.takeLast(12)

            when (config.provider) {
                AiProvider.GEMINI -> callGemini(config, systemPrompt, recentHistory, userText)
                AiProvider.OPENAI -> callOpenAiCompatible(
                    endpoint = "https://api.openai.com/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = config.effectiveModel(),
                    systemPrompt = systemPrompt,
                    history = recentHistory,
                    userText = userText
                )
                AiProvider.OPENROUTER -> callOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = config.effectiveModel(),
                    systemPrompt = systemPrompt,
                    history = recentHistory,
                    userText = userText,
                    extraHeaders = mapOf(
                        "HTTP-Referer" to "https://github.com/kiyara-ai",
                        "X-Title" to "Kiyara AI Voice Assistant"
                    )
                )
                AiProvider.CUSTOM -> {
                    val raw = config.baseUrl.trim()
                    val endpoint = when {
                        raw.endsWith("/chat/completions") -> raw
                        raw.endsWith("/v1") -> "$raw/chat/completions"
                        raw.endsWith("/") -> "${raw}v1/chat/completions"
                        else -> "$raw/v1/chat/completions"
                    }
                    callOpenAiCompatible(
                        endpoint = endpoint,
                        apiKey = config.apiKey,
                        model = config.effectiveModel(),
                        systemPrompt = systemPrompt,
                        history = recentHistory,
                        userText = userText
                    )
                }
                AiProvider.OFFLINE -> throw IllegalStateException("Offline mode is active.")
            }
        }
    }

    private fun buildSystemPrompt(
        config: AiConfig,
        memories: List<MemoryItem>,
        notes: List<NoteItem>,
        batterySummary: String
    ): String {
        val now = SimpleDateFormat("EEEE, MMM d yyyy, h:mm a", Locale.getDefault()).format(Date())
        val sb = StringBuilder()
        sb.appendLine(config.systemPrompt.trim())
        sb.appendLine()
        sb.appendLine("Address the user as \"${config.userName}\".")
        sb.appendLine("Current local time: $now")
        sb.appendLine("Device status: $batterySummary")

        if (memories.isNotEmpty()) {
            sb.appendLine("\nStored user memories:")
            memories.take(20).forEach { sb.appendLine("- ${it.text}") }
        }
        if (notes.isNotEmpty()) {
            sb.appendLine("\nRecent user notes:")
            notes.take(10).forEach { sb.appendLine("- ${it.text}") }
        }

        sb.appendLine(
            """
            
            You can optionally trigger a real Android device action by appending ONE tag at the very end of your reply:
            - Flashlight: [[ACTION:{"type":"flashlight","state":"on"}]] or "off"
            - Open app: [[ACTION:{"type":"open_app","name":"YouTube"}]]
            - Open permitted Android settings: [[ACTION:{"type":"settings","target":"wifi"}]] (wifi/bluetooth/display/sound/battery/location/network/airplane/app/general)
            - Open camera (with permission): [[ACTION:{"type":"camera"}]]
            - Timer: [[ACTION:{"type":"timer","seconds":300,"label":"Tea"}]]
            - Alarm: [[ACTION:{"type":"alarm","hour":7,"minute":30,"label":"Wake up"}]]
            - Web search: [[ACTION:{"type":"search","query":"weather today"}]]
            - Save note: [[ACTION:{"type":"note","text":"buy milk"}]]
            - Save memory: [[ACTION:{"type":"memory","text":"User prefers dark coffee"}]]
            - Reminder: [[ACTION:{"type":"reminder","minutes":30,"text":"Stretch"}]]
            - Volume: [[ACTION:{"type":"volume","direction":"up"}]] (up/down/mute/unmute)
            Only emit an action tag when the user clearly intends that action.
            """.trimIndent()
        )
        return sb.toString()
    }

    private fun callGemini(
        config: AiConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userText: String
    ): String {
        val model = URLEncoder.encode(config.effectiveModel(), "UTF-8")
        val key = URLEncoder.encode(config.apiKey.trim(), "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"

        val contents = JSONArray()
        for (m in history) {
            if (m.text.isBlank()) continue
            contents.put(JSONObject().apply {
                put("role", if (m.fromUser) "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", m.text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userText)))
        })

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 512)
            })
        }

        val responseText = postJson(endpoint, body.toString(), emptyMap())
        val json = JSONObject(responseText)
        val candidates = json.optJSONArray("candidates")
            ?: throw IllegalStateException(json.optJSONObject("error")?.optString("message") ?: "Empty Gemini response")
        if (candidates.length() == 0) throw IllegalStateException("No reply candidates returned.")
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("Malformed Gemini response.")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            sb.append(parts.getJSONObject(i).optString("text", ""))
        }
        return sb.toString().trim().ifEmpty { "I received an empty response." }
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userText: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().apply {
            put("role", "system")
            put("content", systemPrompt)
        })
        for (m in history) {
            if (m.text.isBlank()) continue
            messages.put(JSONObject().apply {
                put("role", if (m.fromUser) "user" else "assistant")
                put("content", m.text)
            })
        }
        messages.put(JSONObject().apply {
            put("role", "user")
            put("content", userText)
        })

        val body = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.7)
            put("max_tokens", 512)
        }

        val headers = LinkedHashMap<String, String>()
        if (apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer ${apiKey.trim()}"
        }
        headers.putAll(extraHeaders)

        val responseText = postJson(endpoint, body.toString(), headers)
        val json = JSONObject(responseText)
        val choices = json.optJSONArray("choices")
            ?: throw IllegalStateException(json.optJSONObject("error")?.optString("message") ?: "Empty AI response")
        if (choices.length() == 0) throw IllegalStateException("No choices returned.")
        return choices.getJSONObject(0)
            .getJSONObject("message")
            .optString("content", "")
            .trim()
            .ifEmpty { "I received an empty response." }
    }

    private fun postJson(urlStr: String, body: String, headers: Map<String, String>): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).optJSONObject("error")?.optString("message")
                }.getOrNull().takeUnless { it.isNullOrBlank() } ?: text.take(220)
                throw IllegalStateException("HTTP $code: $msg")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
