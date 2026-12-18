package com.jarvis.hud.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class JarvisStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): AiConfig {
        val provider = AiProvider.fromId(prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.id))
        return AiConfig(
            provider = provider,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            model = prefs.getString(KEY_MODEL, "") ?: "",
            baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
            userName = prefs.getString(KEY_USER_NAME, "Dost") ?: "Dost",
            systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, AiConfig.DEFAULT_SYSTEM_PROMPT)
                ?: AiConfig.DEFAULT_SYSTEM_PROMPT,
            voiceLanguage = prefs.getString(KEY_VOICE_LANG, "hi-IN") ?: "hi-IN",
            autoSpeak = prefs.getBoolean(KEY_AUTO_SPEAK, true),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.05f),
            voiceRate = prefs.getFloat(KEY_VOICE_RATE, 0.98f)
        )
    }

    fun saveConfig(config: AiConfig) {
        prefs.edit()
            .putString(KEY_PROVIDER, config.provider.id)
            .putString(KEY_API_KEY, config.apiKey.trim())
            .putString(KEY_MODEL, config.model.trim())
            .putString(KEY_BASE_URL, config.baseUrl.trim())
            .putString(KEY_USER_NAME, config.userName.trim().ifEmpty { "Dost" })
            .putString(
                KEY_SYSTEM_PROMPT,
                config.systemPrompt.trim().ifEmpty { AiConfig.DEFAULT_SYSTEM_PROMPT }
            )
            .putString(KEY_VOICE_LANG, config.voiceLanguage.ifBlank { "hi-IN" })
            .putBoolean(KEY_AUTO_SPEAK, config.autoSpeak)
            .putFloat(KEY_VOICE_PITCH, config.voicePitch.coerceIn(0.5f, 2.0f))
            .putFloat(KEY_VOICE_RATE, config.voiceRate.coerceIn(0.5f, 2.0f))
            .apply()
    }

    // --- Chat History ---

    fun getMessages(): MutableList<ChatMessage> {
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ChatMessage>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ChatMessage(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        fromUser = o.optBoolean("fromUser", false),
                        text = o.optString("text", ""),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        tag = o.optString("tag").takeIf { it.isNotBlank() }
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addMessage(msg: ChatMessage) {
        val list = getMessages()
        list.add(msg)
        val trimmed = if (list.size > MAX_MESSAGES) list.takeLast(MAX_MESSAGES) else list
        val arr = JSONArray()
        for (m in trimmed) {
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("fromUser", m.fromUser)
                put("text", m.text)
                put("timestamp", m.timestamp)
                if (m.tag != null) put("tag", m.tag)
            })
        }
        prefs.edit().putString(KEY_MESSAGES, arr.toString()).apply()
    }

    fun clearMessages() {
        prefs.edit().remove(KEY_MESSAGES).apply()
    }

    // --- Notes ---

    fun getNotes(): MutableList<NoteItem> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<NoteItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    NoteItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        text = o.optString("text", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addNote(text: String): NoteItem {
        val item = NoteItem(UUID.randomUUID().toString(), text.trim(), System.currentTimeMillis())
        val list = getNotes()
        list.add(0, item)
        saveNotes(list)
        return item
    }

    fun deleteNote(id: String) {
        saveNotes(getNotes().filterNot { it.id == id })
    }

    fun clearNotes() {
        prefs.edit().remove(KEY_NOTES).apply()
    }

    private fun saveNotes(list: List<NoteItem>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("text", n.text)
                put("createdAt", n.createdAt)
            })
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    // --- Long-Term Memories ---

    fun getMemories(): MutableList<MemoryItem> {
        val raw = prefs.getString(KEY_MEMORIES, null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<MemoryItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    MemoryItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        text = o.optString("text", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addMemory(text: String): MemoryItem {
        val item = MemoryItem(UUID.randomUUID().toString(), text.trim(), System.currentTimeMillis())
        val list = getMemories()
        list.add(0, item)
        saveMemories(list)
        return item
    }

    fun deleteMemory(id: String) {
        saveMemories(getMemories().filterNot { it.id == id })
    }

    private fun saveMemories(list: List<MemoryItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("text", m.text)
                put("createdAt", m.createdAt)
            })
        }
        prefs.edit().putString(KEY_MEMORIES, arr.toString()).apply()
    }

    // --- Reminders ---

    fun getReminders(): MutableList<ReminderItem> {
        val raw = prefs.getString(KEY_REMINDERS, null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ReminderItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ReminderItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        requestCode = o.optInt("requestCode", (System.currentTimeMillis() and 0x7FFFFFFF).toInt()),
                        text = o.optString("text", ""),
                        triggerAt = o.optLong("triggerAt", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addReminder(text: String, triggerAt: Long): ReminderItem {
        val reqCode = ((System.currentTimeMillis() xor text.hashCode().toLong()) and 0x7FFFFFFF).toInt()
        val item = ReminderItem(UUID.randomUUID().toString(), reqCode, text.trim(), triggerAt)
        val list = getReminders()
        list.add(0, item)
        saveReminders(list)
        return item
    }

    fun deleteReminder(id: String): ReminderItem? {
        val all = getReminders()
        val target = all.firstOrNull { it.id == id }
        saveReminders(all.filterNot { it.id == id })
        return target
    }

    private fun saveReminders(list: List<ReminderItem>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("requestCode", r.requestCode)
                put("text", r.text)
                put("triggerAt", r.triggerAt)
            })
        }
        prefs.edit().putString(KEY_REMINDERS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "jarvis_hud_prefs"
        private const val MAX_MESSAGES = 80

        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_VOICE_LANG = "voice_language"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_VOICE_RATE = "voice_rate"

        private const val KEY_MESSAGES = "messages_json"
        private const val KEY_NOTES = "notes_json"
        private const val KEY_MEMORIES = "memories_json"
        private const val KEY_REMINDERS = "reminders_json"
    }
}
