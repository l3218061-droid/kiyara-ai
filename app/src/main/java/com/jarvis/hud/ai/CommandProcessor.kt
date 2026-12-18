package com.jarvis.hud.ai

import com.jarvis.hud.data.JarvisStore
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

enum class SpecialUiAction {
    NONE,
    REQUEST_CAMERA_PERMISSION,
    REQUEST_SCREEN_ACCESS
}

data class CommandResult(
    val reply: String,
    val tag: String = "LOCAL",
    val specialAction: SpecialUiAction = SpecialUiAction.NONE
)

class CommandProcessor(
    private val store: JarvisStore,
    private val device: DeviceActions
) {

    fun tryLocalCommand(rawInput: String): CommandResult? {
        val input = rawInput.trim()
        val lower = input.lowercase(Locale.getDefault())
        val userName = store.loadConfig().userName

        if (lower.isEmpty()) return null

        // Help / capabilities
        if (lower == "help" || lower == "commands" || lower == "मदद" || lower.contains("what can you do") ||
            lower.contains("kya kar sakti ho") || lower.contains("क्या कर सकती हो")
        ) {
            return CommandResult(
                "नमस्ते $userName! मैं Kiyara हूँ। आप हिन्दी या English में बोल सकते हैं:\n" +
                    "• \"कैमरा खोलो\" / \"Camera kholo\" (अनुमति के साथ)\n" +
                    "• \"Screen access do\" / \"स्क्रीन कैप्चर\"\n" +
                    "• \"YouTube खोलो\" / \"Open WhatsApp\"\n" +
                    "• \"WiFi settings खोलो\" / \"Bluetooth / Brightness settings\"\n" +
                    "• \"टॉर्च चालू करो\" / \"Flashlight off\"\n" +
                    "• \"5 मिनट का टाइमर\" / \"Set timer for 5 minutes\"\n" +
                    "• \"7:30 baje alarm lagao\" / \"Set alarm for 7:30 am\"\n" +
                    "• \"10 minute baad reminder lagao pani peene ka\"\n" +
                    "• \"Note likho ...\" / \"Yaad rakhna ...\" / \"मेरे नोट्स\"\n" +
                    "• \"बैटरी कितनी है\" / \"समय क्या हुआ\" / \"आवाज़ बढ़ाओ\"\n" +
                    "• \"Google pe search karo ...\" / \"Calculate 24 * 7\"",
                tag = "KIYARA"
            )
        }

        // Camera (strictly with user permission)
        if (lower.contains("camera") || lower.contains("कैमरा") || lower.contains("photo lo") ||
            lower.contains("फोटो लो") || lower.contains("selfie") || lower.contains("सेल्फी")
        ) {
            val res = device.openCamera()
            return if (res == "NEEDS_CAMERA_PERMISSION") {
                CommandResult(
                    "कैमरा खोलने के लिए आपकी अनुमति (Camera permission) चाहिए। कृपया Allow दबाएँ।",
                    tag = "PERMISSION",
                    specialAction = SpecialUiAction.REQUEST_CAMERA_PERMISSION
                )
            } else {
                CommandResult(res, tag = "CAMERA")
            }
        }

        // Screen Access / Capture (strictly via Android MediaProjection consent dialog)
        if (lower.contains("screen access") || lower.contains("screen capture") || lower.contains("screenshot") ||
            lower.contains("स्क्रीनशॉट") || lower.contains("स्क्रीन शेयर") || lower.contains("स्क्रीन एक्सेस") ||
            lower.contains("screen dekho") || lower.contains("स्क्रीन देखो")
        ) {
            return CommandResult(
                "Screen Access केवल आपकी अनुमति से शुरू होगा। कृपया सिस्टम डायलॉग में Allow चुनें।",
                tag = "PERMISSION",
                specialAction = SpecialUiAction.REQUEST_SCREEN_ACCESS
            )
        }

        // Flashlight / Torch (Hindi + Hinglish + English)
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("टॉर्च") ||
            lower.contains("फ्लैशलाइट") || lower.contains("flash light")
        ) {
            return when {
                lower.contains("off") || lower.contains("band") || lower.contains("बंद") || lower.contains("disable") ->
                    CommandResult(device.setFlashlight(false), "HARDWARE")
                lower.contains("on") || lower.contains("chalu") || lower.contains("चालू") || lower.contains("enable") ->
                    CommandResult(device.setFlashlight(true), "HARDWARE")
                else ->
                    CommandResult(device.toggleFlashlight(), "HARDWARE")
            }
        }

        // Permitted Android Settings Control
        if (lower.contains("setting") || lower.contains("सेटिंग") || lower.contains("wifi") || lower.contains("wi-fi") ||
            lower.contains("वाईफाई") || lower.contains("bluetooth") || lower.contains("ब्लूटूथ") ||
            lower.contains("brightness") || lower.contains("ब्राइटनेस") || lower.contains("hotspot") || lower.contains("हॉटस्पॉट")
        ) {
            if (lower.contains("setting") || lower.contains("सेटिंग") || lower.contains("khol") || lower.contains("खोल") || lower.contains("open")) {
                return CommandResult(device.openSettingsPage(lower), "SETTINGS")
            }
        }

        // Battery / system status
        if (lower.contains("battery") || lower.contains("बैटरी") || lower.contains("power level") ||
            lower == "status" || lower.contains("system status") || lower.contains("charge")
        ) {
            return CommandResult(device.getBatterySummary(), "STATUS")
        }

        // Time / date
        if (lower == "time" || lower == "date" || lower.contains("what time") || lower.contains("time kya") ||
            lower.contains("समय") || lower.contains("तारीख") || lower.contains("today's date") || lower.contains("kitne baje")
        ) {
            return CommandResult(device.getCurrentTimeSummary(), "STATUS")
        }

        // Volume (Hindi + Hinglish + English)
        if (lower.contains("volume") || lower.contains("आवाज") || lower.contains("आवाज़") || lower.contains("awaz") ||
            lower.contains("mute") || lower.contains("म्यूट") || lower.contains("unmute")
        ) {
            return when {
                lower.contains("unmute") || lower.contains("अनम्यूट") ->
                    CommandResult(device.adjustVolume("unmute"), "HARDWARE")
                lower.contains("mute") || lower.contains("म्यूट") || lower.contains("band") || lower.contains("चुप") ->
                    CommandResult(device.adjustVolume("mute"), "HARDWARE")
                lower.contains("up") || lower.contains("badha") || lower.contains("बढ़ा") || lower.contains("tez") || lower.contains("increase") ->
                    CommandResult(device.adjustVolume("up"), "HARDWARE")
                lower.contains("down") || lower.contains("kam") || lower.contains("कम") || lower.contains("dhim") || lower.contains("decrease") ->
                    CommandResult(device.adjustVolume("down"), "HARDWARE")
                else -> null
            }
        }

        // Reminders (English + Hinglish)
        val reminderMatcher = REMINDER_REGEX.matcher(input)
        val reminderHiMatcher = REMINDER_HI_REGEX.matcher(input)
        if (reminderMatcher.find()) {
            val amount = reminderMatcher.group(1)?.toLongOrNull() ?: 0L
            val unit = reminderMatcher.group(2)?.lowercase(Locale.getDefault()) ?: "minutes"
            val text = reminderMatcher.group(3)?.trim().orEmpty().ifEmpty { "Scheduled reminder" }
            return scheduleReminderResult(amount, unit, text)
        } else if (reminderHiMatcher.find()) {
            val amount = reminderHiMatcher.group(1)?.toLongOrNull() ?: 0L
            val unit = reminderHiMatcher.group(2)?.lowercase(Locale.getDefault()) ?: "minutes"
            val text = reminderHiMatcher.group(3)?.trim().orEmpty().ifEmpty { "याद दिलाने का अलर्ट" }
            return scheduleReminderResult(amount, unit, text)
        }

        // Timer (English + Hindi/Hinglish)
        val timerMatcher = TIMER_REGEX.matcher(lower)
        val timerHiMatcher = TIMER_HI_REGEX.matcher(lower)
        if (timerMatcher.find()) {
            val amount = timerMatcher.group(1)?.toIntOrNull() ?: 0
            val unit = timerMatcher.group(2) ?: "minutes"
            if (amount > 0) return CommandResult(device.setTimer(toSeconds(amount, unit)), "TIMER")
        } else if (timerHiMatcher.find()) {
            val amount = timerHiMatcher.group(1)?.toIntOrNull() ?: 0
            val unit = timerHiMatcher.group(2) ?: "minutes"
            if (amount > 0) return CommandResult(device.setTimer(toSeconds(amount, unit)), "TIMER")
        }

        // Alarm (English + Hindi/Hinglish: "7:30 baje alarm lagao")
        val alarmMatcher = ALARM_REGEX.matcher(lower)
        val alarmHiMatcher = ALARM_HI_REGEX.matcher(lower)
        if (alarmMatcher.find()) {
            var hour = alarmMatcher.group(1)?.toIntOrNull() ?: 0
            val minute = alarmMatcher.group(2)?.toIntOrNull() ?: 0
            val ampm = alarmMatcher.group(3)
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            return CommandResult(device.setAlarm(hour, minute), "ALARM")
        } else if (alarmHiMatcher.find()) {
            var hour = alarmHiMatcher.group(1)?.toIntOrNull() ?: 0
            val minute = alarmHiMatcher.group(2)?.toIntOrNull() ?: 0
            if (lower.contains("shaam") || lower.contains("शाम") || lower.contains("raat") || lower.contains("रात") || lower.contains("pm")) {
                if (hour in 1..11) hour += 12
            }
            return CommandResult(device.setAlarm(hour, minute), "ALARM")
        }

        // Notes (English + Hindi/Hinglish)
        if (lower.startsWith("note ") || lower.startsWith("note likho ") || lower.startsWith("take a note ") ||
            lower.startsWith("save note ") || lower.startsWith("नोट लिखो ")
        ) {
            val text = input
                .replaceFirst(Regex("^(take a note|save note|note likho|नोट लिखो|note)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
            if (text.isNotEmpty()) {
                store.addNote(text)
                return CommandResult("नोट सेव कर लिया है: \"$text\".", "NOTES")
            }
        }
        if (lower == "notes" || lower.contains("show notes") || lower.contains("mere notes") ||
            lower.contains("मेरे नोट्स") || lower.contains("list notes")
        ) {
            val notes = store.getNotes()
            if (notes.isEmpty()) return CommandResult("अभी कोई नोट सेव नहीं है।", "NOTES")
            val body = notes.take(8).mapIndexed { i, n -> "${i + 1}. ${n.text}" }.joinToString("\n")
            return CommandResult("आपके नोट्स:\n$body", "NOTES")
        }
        if (lower.contains("clear notes")) {
            store.clearNotes()
            return CommandResult("सभी नोट्स हटा दिए गए हैं।", "NOTES")
        }

        // Memories (English + Hindi/Hinglish)
        if (lower.startsWith("remember that ") || lower.startsWith("remember ") ||
            lower.startsWith("yaad rakhna ") || lower.startsWith("याद रखना ")
        ) {
            val fact = input
                .replaceFirst(Regex("^(remember\\s+that|remember|yaad\\s+rakhna|याद\\s+रखना)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
            if (fact.isNotEmpty()) {
                store.addMemory(fact)
                return CommandResult("मैंने याद रख लिया है, $userName: \"$fact\".", "MEMORY")
            }
        }
        if (lower.contains("what do you remember") || lower.contains("show memories") || lower.contains("kya yaad hai")) {
            val memories = store.getMemories()
            if (memories.isEmpty()) return CommandResult("अभी कोई मेमोरी सेव नहीं है। \"याद रखना ...\" बोलकर सेव करें।", "MEMORY")
            val body = memories.take(10).mapIndexed { i, m -> "${i + 1}. ${m.text}" }.joinToString("\n")
            return CommandResult("मुझे ये बातें याद हैं:\n$body", "MEMORY")
        }

        // Reminders list
        if (lower.contains("show reminders") || lower.contains("list reminders") || lower.contains("my reminders") || lower.contains("मेरे रिमाइंडर")) {
            val reminders = store.getReminders()
            if (reminders.isEmpty()) return CommandResult("कोई रिमाइंडर सेट नहीं है।", "REMINDER")
            val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
            val body = reminders.take(8).joinToString("\n") { "• ${it.text} (${fmt.format(Date(it.triggerAt))})" }
            return CommandResult("आपके रिमाइंडर्स:\n$body", "REMINDER")
        }

        // Open website / URL
        if (lower.startsWith("open website ") || lower.startsWith("go to ")) {
            val url = input.replaceFirst(Regex("^(open website|go to)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (url.contains(".")) return CommandResult(device.openUrl(url), "ACTION")
        }

        // Open app (English: "open youtube" | Hinglish/Hindi: "youtube kholo", "यूट्यूब खोलो")
        if (lower.startsWith("open ") || lower.startsWith("launch ")) {
            val appName = input.replaceFirst(Regex("^(open|launch)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (appName.isNotEmpty()) {
                return CommandResult(device.openAppByName(mapHindiAppAlias(appName)), "ACTION")
            }
        }
        val openHiMatch = Regex("^(.+?)\\s+(?:app\\s+)?(?:kholo|khol\\s+do|chalu\\s+karo|खोलो|खोल\\s+दो|चालू\\s+करो)$", RegexOption.IGNORE_CASE).find(input)
        if (openHiMatch != null) {
            val appName = openHiMatch.groupValues[1].trim()
            if (appName.isNotEmpty()) {
                return CommandResult(device.openAppByName(mapHindiAppAlias(appName)), "ACTION")
            }
        }

        // Call phone number
        if (lower.startsWith("call ") || lower.startsWith("dial ")) {
            val target = input.replaceFirst(Regex("^(call|dial)\\s+", RegexOption.IGNORE_CASE), "").trim()
            val digits = target.filter { it.isDigit() || it == '+' }
            if (digits.length >= 3) {
                return CommandResult(device.placeCall(digits), "ACTION")
            }
        }

        // Web search
        if (lower.startsWith("search for ") || lower.startsWith("search ") || lower.startsWith("google ") ||
            lower.startsWith("google pe search karo ") || lower.startsWith("सर्च करो ")
        ) {
            val q = input.replaceFirst(Regex("^(search for|search|google pe search karo|google|सर्च करो)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (q.isNotEmpty()) {
                return CommandResult(device.webSearch(q), "ACTION")
            }
        }

        // Simple math evaluator
        if (lower.startsWith("calculate ") || lower.startsWith("calc ") || MATH_ONLY_REGEX.matcher(lower).matches()) {
            val expr = lower.replaceFirst(Regex("^(calculate|calc)\\s+"), "").replace("x", "*")
            val evaluated = evaluateSimpleMath(expr)
            if (evaluated != null) {
                val formatted = DecimalFormat("#.######").format(evaluated)
                return CommandResult("उत्तर है $formatted। / Result: $formatted.", "COMPUTE")
            }
        }

        return null
    }

    private fun scheduleReminderResult(amount: Long, unit: String, text: String): CommandResult? {
        if (amount <= 0) return null
        val millis = when {
            unit.startsWith("sec") || unit.startsWith("सेक") -> amount * 1_000L
            unit.startsWith("hour") || unit == "hr" || unit == "hrs" || unit.startsWith("घंट") || unit.startsWith("ghant") -> amount * 3_600_000L
            else -> amount * 60_000L
        }
        val triggerAt = System.currentTimeMillis() + millis
        val item = store.addReminder(text, triggerAt)
        val ok = device.scheduleReminder(item)
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(triggerAt))
        return if (ok) {
            CommandResult("रिमाइंडर $fmt के लिए सेट कर दिया है: \"$text\".", "REMINDER")
        } else {
            CommandResult("रिमाइंडर सेव हो गया है, लेकिन अलार्म शेड्यूल नहीं हो पाया।", "REMINDER")
        }
    }

    private fun toSeconds(amount: Int, unit: String): Int = when {
        unit.startsWith("hour") || unit == "hr" || unit == "hrs" || unit.startsWith("घंट") || unit.startsWith("ghant") -> amount * 3600
        unit.startsWith("sec") || unit.startsWith("सेक") -> amount
        else -> amount * 60
    }

    private fun mapHindiAppAlias(raw: String): String {
        val low = raw.trim().lowercase(Locale.getDefault())
        return when (low) {
            "यूट्यूब" -> "youtube"
            "व्हाट्सएप", "व्हाट्सऐप" -> "whatsapp"
            "इंस्टाग्राम" -> "instagram"
            "क्रोम" -> "chrome"
            "मैप्स", "गूगल मैप्स" -> "maps"
            "गैलरी" -> "gallery"
            "कैलकुलेटर" -> "calculator"
            "म्यूजिक" -> "music"
            "फेसबुक" -> "facebook"
            "टेलीग्राम" -> "telegram"
            else -> raw
        }
    }

    fun processAiResponse(rawAiText: String): CommandResult {
        val matcher = ACTION_TAG_REGEX.matcher(rawAiText)
        if (!matcher.find()) {
            return CommandResult(rawAiText.trim(), tag = "KIYARA AI")
        }

        val actionJsonStr = matcher.group(1)
        val cleaned = ACTION_TAG_REGEX.matcher(rawAiText).replaceAll("").trim()
        var specialAction = SpecialUiAction.NONE

        val feedback = runCatching {
            val json = JSONObject(actionJsonStr ?: "{}")
            val type = json.optString("type").lowercase(Locale.getDefault())
            if (type == "camera" && !device.hasCameraPermission()) {
                specialAction = SpecialUiAction.REQUEST_CAMERA_PERMISSION
                "Camera अनुमति आवश्यक है"
            } else {
                executeAiAction(json)
            }
        }.getOrNull()

        val finalReply = buildString {
            if (cleaned.isNotEmpty()) append(cleaned)
            if (!feedback.isNullOrBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("[")
                append(feedback)
                append("]")
            }
        }.ifEmpty { feedback ?: "Done." }

        return CommandResult(
            reply = finalReply,
            tag = if (feedback != null) "KIYARA + ACTION" else "KIYARA AI",
            specialAction = specialAction
        )
    }

    private fun executeAiAction(json: JSONObject): String? {
        return when (json.optString("type").lowercase(Locale.getDefault())) {
            "flashlight" -> {
                val on = json.optString("state").lowercase(Locale.getDefault()) != "off"
                device.setFlashlight(on)
            }
            "open_app" -> device.openAppByName(mapHindiAppAlias(json.optString("name")))
            "settings" -> device.openSettingsPage(json.optString("target"))
            "camera" -> device.openCamera()
            "timer" -> {
                val secs = json.optInt("seconds", 60)
                val label = json.optString("label", "Kiyara Timer")
                device.setTimer(secs, label)
            }
            "alarm" -> {
                val hour = json.optInt("hour", 7)
                val min = json.optInt("minute", 0)
                val label = json.optString("label", "Kiyara Alarm")
                device.setAlarm(hour, min, label)
            }
            "search" -> device.webSearch(json.optString("query"))
            "note" -> {
                val text = json.optString("text").trim()
                if (text.isNotEmpty()) {
                    store.addNote(text)
                    "नोट सेव किया गया"
                } else null
            }
            "memory" -> {
                val text = json.optString("text").trim()
                if (text.isNotEmpty()) {
                    store.addMemory(text)
                    "मेमोरी सेव की गई"
                } else null
            }
            "reminder" -> {
                val mins = json.optLong("minutes", 10L).coerceAtLeast(1L)
                val text = json.optString("text", "Reminder").trim()
                val triggerAt = System.currentTimeMillis() + mins * 60_000L
                val item = store.addReminder(text, triggerAt)
                device.scheduleReminder(item)
                val fmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(triggerAt))
                "रिमाइंडर $fmt के लिए सेट"
            }
            "volume" -> device.adjustVolume(json.optString("direction"))
            else -> null
        }
    }

    fun offlineFallbackReply(): CommandResult {
        val userName = store.loadConfig().userName
        return CommandResult(
            "मैं अभी Offline मोड में हूँ, $userName। सामान्य बातचीत और AI Chat के लिए ऊपर Settings (gear icon) में Gemini / OpenAI / OpenRouter की API Key जोड़ें। लोकल कमांड्स देखने के लिए \"मदद\" या \"commands\" लिखें।",
            tag = "OFFLINE"
        )
    }

    private fun evaluateSimpleMath(expression: String): Double? {
        return runCatching {
            val parser = object {
                var pos = -1
                var ch = 0
                fun nextChar() {
                    ch = if (++pos < expression.length) expression[pos].code else -1
                }
                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }
                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < expression.length) throw IllegalArgumentException("Unexpected char")
                    return x
                }
                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        x = when {
                            eat('+'.code) -> x + parseTerm()
                            eat('-'.code) -> x - parseTerm()
                            else -> return x
                        }
                    }
                }
                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        x = when {
                            eat('*'.code) -> x * parseFactor()
                            eat('/'.code) -> x / parseFactor()
                            eat('%'.code) -> x % parseFactor()
                            else -> return x
                        }
                    }
                }
                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    val x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        eat(')'.code)
                    } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                        while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                        x = expression.substring(startPos, pos).toDouble()
                    } else {
                        throw IllegalArgumentException("Unexpected token")
                    }
                    return x
                }
            }
            val result = parser.parse()
            if (result.isNaN() || result.isInfinite()) null else result
        }.getOrNull()
    }

    companion object {
        private val REMINDER_REGEX = Pattern.compile(
            "remind\\s+me\\s+in\\s+(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\\s*(?:to\\s+)?(.*)",
            Pattern.CASE_INSENSITIVE
        )
        private val REMINDER_HI_REGEX = Pattern.compile(
            "(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?|मिनट|घंटे|ghante|सेकंड)\\s*(?:baad|बाद)\\s*(?:reminder\\s*(?:lagao)?|याद\\s*दिलाओ)?\\s*(.*)",
            Pattern.CASE_INSENSITIVE
        )
        private val TIMER_REGEX = Pattern.compile(
            "timer\\s+(?:for\\s+)?(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)",
            Pattern.CASE_INSENSITIVE
        )
        private val TIMER_HI_REGEX = Pattern.compile(
            "(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?|मिनट|घंटे|सेकंड)\\s*(?:ka|का)?\\s*(?:timer|टाइमर)",
            Pattern.CASE_INSENSITIVE
        )
        private val ALARM_REGEX = Pattern.compile(
            "alarm\\s+(?:for\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?",
            Pattern.CASE_INSENSITIVE
        )
        private val ALARM_HI_REGEX = Pattern.compile(
            "(\\d{1,2})(?::(\\d{2}))?\\s*(?:baje|बजे)\\s*(?:ka|का)?\\s*(?:alarm|अलार्म)",
            Pattern.CASE_INSENSITIVE
        )
        private val MATH_ONLY_REGEX = Pattern.compile("^[0-9+\\-*/().%\\sx]+$")
        private val ACTION_TAG_REGEX = Pattern.compile("\\[\\[ACTION:(\\{.*?\\})\\]\\]", Pattern.DOTALL)
    }
}
