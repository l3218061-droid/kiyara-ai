package com.jarvis.hud.data

enum class AiProvider(val id: String, val displayName: String, val defaultModel: String) {
    GEMINI("gemini", "Gemini", "gemini-2.0-flash"),
    OPENAI("openai", "OpenAI", "gpt-4o-mini"),
    OPENROUTER("openrouter", "OpenRouter", "google/gemini-2.0-flash-001"),
    CUSTOM("custom", "Custom", "llama3.2"),
    OFFLINE("offline", "Offline", "");

    companion object {
        fun fromId(id: String?): AiProvider =
            values().firstOrNull { it.id == id } ?: GEMINI
    }
}

data class AiConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val model: String = "",
    val baseUrl: String = "",
    val userName: String = "Dost",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val voiceLanguage: String = "hi-IN",
    val autoSpeak: Boolean = true,
    val voicePitch: Float = 1.05f,
    val voiceRate: Float = 0.98f
) {
    fun effectiveModel(): String =
        model.trim().ifEmpty { provider.defaultModel }

    fun isCloudReady(): Boolean = when (provider) {
        AiProvider.OFFLINE -> false
        AiProvider.CUSTOM -> baseUrl.trim().isNotEmpty()
        else -> apiKey.trim().isNotEmpty()
    }

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are Kiyara, a friendly, smart, warm AI voice assistant built for Android. " +
                "Always match the user's language: reply naturally in Hindi (Devanagari) or Hinglish when addressed in Hindi/Hinglish, and English when addressed in English. " +
                "Keep voice replies concise (1-3 sentences unless asked for detail)."
    }
}

data class ChatMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val timestamp: Long,
    val tag: String? = null
)

data class NoteItem(
    val id: String,
    val text: String,
    val createdAt: Long
)

data class MemoryItem(
    val id: String,
    val text: String,
    val createdAt: Long
)

data class ReminderItem(
    val id: String,
    val requestCode: Int,
    val text: String,
    val triggerAt: Long
)
