package com.jarvis.hud.ai

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.jarvis.hud.data.ReminderItem
import com.jarvis.hud.service.ReminderReceiver
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeviceActions(private val context: Context) {

    @Volatile
    var isFlashlightOn: Boolean = false
        private set

    fun setFlashlight(enable: Boolean): String {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                val chars = camManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                "No flashlight hardware detected on this device."
            } else {
                camManager.setTorchMode(cameraId, enable)
                isFlashlightOn = enable
                if (enable) "Flashlight engaged." else "Flashlight powered down."
            }
        } catch (e: Exception) {
            "Unable to control the flashlight: ${e.message ?: "unknown error"}."
        }
    }

    fun toggleFlashlight(): String = setFlashlight(!isFlashlightOn)

    fun openAppByName(rawQuery: String): String {
        val query = rawQuery.trim().lowercase(Locale.getDefault())
        if (query.isEmpty()) return "Please tell me which app to launch."

        // Common friendly aliases
        val target = when (query) {
            "yt" -> "youtube"
            "insta", "ig" -> "instagram"
            "wa" -> "whatsapp"
            "calc" -> "calculator"
            "cam" -> "camera"
            "browser" -> "chrome"
            else -> query
        }

        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)

        val exact = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.getDefault()) == target
        }
        val partial = apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase(Locale.getDefault())
            label.contains(target) || it.activityInfo.packageName.lowercase(Locale.getDefault()).contains(target)
        }
        val match = exact ?: partial

        return if (match != null) {
            val label = match.loadLabel(pm).toString()
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                "Launching $label."
            } else {
                "I found $label, but Android declined to launch it."
            }
        } else {
            "I couldn't find an installed app matching \"$rawQuery\"."
        }
    }

    fun openSettingsPage(rawTarget: String): String {
        val target = rawTarget.trim().lowercase(Locale.getDefault())
        val (action, label) = when {
            target.contains("wifi") || target.contains("wi-fi") || target.contains("वाईफाई") ->
                Settings.ACTION_WIFI_SETTINGS to "Wi-Fi Settings"
            target.contains("bluetooth") || target.contains("ब्लूटूथ") ->
                Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth Settings"
            target.contains("display") || target.contains("brightness") || target.contains("screen") || target.contains("ब्राइटनेस") || target.contains("डिस्प्ले") ->
                Settings.ACTION_DISPLAY_SETTINGS to "Display & Brightness Settings"
            target.contains("sound") || target.contains("audio") || target.contains("volume") || target.contains("साउंड") || target.contains("आवाज") ->
                Settings.ACTION_SOUND_SETTINGS to "Sound Settings"
            target.contains("battery") || target.contains("बैटरी") ->
                Settings.ACTION_BATTERY_SAVER_SETTINGS to "Battery Settings"
            target.contains("location") || target.contains("gps") || target.contains("लोकेशन") ->
                Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Location Settings"
            target.contains("network") || target.contains("data") || target.contains("hotspot") || target.contains("नेटवर्क") || target.contains("हॉटस्पॉट") ->
                Settings.ACTION_WIRELESS_SETTINGS to "Network & Wireless Settings"
            target.contains("airplane") || target.contains("flight") || target.contains("एयरप्लेन") ->
                Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Airplane Mode Settings"
            target.contains("app") || target.contains("permission") || target.contains("अनुमति") ->
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS to "Kiyara App Permissions"
            else -> Settings.ACTION_SETTINGS to "Android Settings"
        }

        val intent = if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            Intent(action, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(action)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            "$label खोल रही हूँ। / Opening $label."
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Opening Android Settings."
            } catch (_: Exception) {
                "Settings page उपलब्ध नहीं है।"
            }
        }
    }

    fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    fun openCamera(): String {
        if (!hasCameraPermission()) {
            return "NEEDS_CAMERA_PERMISSION"
        }
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "Camera खोल रही हूँ। / Opening Camera."
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "Camera खोल रही हूँ। / Opening Camera."
            } catch (e: Exception) {
                "Camera उपलब्ध नहीं हो पाया: ${e.message ?: "error"}"
            }
        }
    }

    fun setTimer(seconds: Int, label: String = "Kiyara Timer"): String {
        val safeSeconds = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val display = formatDuration(safeSeconds)
            "Timer set for $display."
        } catch (e: Exception) {
            "No clock app available to start a timer."
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "Kiyara Alarm"): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h)
            putExtra(AlarmClock.EXTRA_MINUTES, m)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val formatted = String.format(Locale.getDefault(), "%02d:%02d", h, m)
            "Alarm configured for $formatted."
        } catch (e: Exception) {
            "Unable to set alarm via your clock app."
        }
    }

    fun placeCall(numberOrRaw: String): String {
        val digits = numberOrRaw.filter { it.isDigit() || it == '+' }
        if (digits.isEmpty()) {
            return "I need a phone number to place a call."
        }
        val uri = Uri.parse("tel:$digits")
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = Intent(
            if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            uri
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            if (hasCallPermission) "Dialing $digits now." else "Opening dialer with $digits."
        } catch (e: Exception) {
            "Unable to initiate call on this device."
        }
    }

    fun webSearch(query: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return "What would you like me to search for?"
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "Searching the web for \"$clean\"."
        } catch (e: Exception) {
            "No browser available to run web searches."
        }
    }

    fun openUrl(url: String): String {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "Opening $normalized."
        } catch (e: Exception) {
            "Unable to open that link."
        }
    }

    fun adjustVolume(direction: String): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (direction.lowercase(Locale.getDefault())) {
            "up", "increase", "louder" -> {
                audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media volume increased."
            }
            "down", "decrease", "quieter", "lower" -> {
                audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media volume decreased."
            }
            "mute", "silence" -> {
                audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media audio muted."
            }
            "unmute" -> {
                audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Media audio restored."
            }
            else -> "Specify volume up, down, mute, or unmute."
        }
    }

    fun getBatteryInfo(): BatteryInfo {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val statusIntent = context.registerReceiver(null, filter)
        val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = statusIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        return BatteryInfo(percent = pct, isCharging = charging, tempC = tempC)
    }

    fun getBatterySummary(): String {
        val b = getBatteryInfo()
        if (b.percent < 0) return "Battery telemetry unavailable."
        val state = if (b.isCharging) "charging" else "discharging"
        val temp = String.format(Locale.getDefault(), "%.1f°C", b.tempC)
        return "Power reserves at ${b.percent}%, currently $state. Core temperature $temp."
    }

    fun getCurrentTimeSummary(): String {
        val now = Date()
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(now)
        return "It is currently $timeFmt on $dateFmt."
    }

    fun scheduleReminder(item: ReminderItem): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TEXT, item.text)
            putExtra(ReminderReceiver.EXTRA_ID, item.id)
            putExtra(ReminderReceiver.EXTRA_REQ_CODE, item.requestCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            item.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            }
            true
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAt, pi)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun cancelReminder(item: ReminderItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            item.requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun formatDuration(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        val parts = mutableListOf<String>()
        if (hours > 0) parts.add("$hours hour${if (hours > 1) "s" else ""}")
        if (mins > 0) parts.add("$mins minute${if (mins > 1) "s" else ""}")
        if (secs > 0) parts.add("$secs second${if (secs > 1) "s" else ""}")
        return parts.joinToString(", ").ifEmpty { "1 second" }
    }

    data class BatteryInfo(val percent: Int, val isCharging: Boolean, val tempC: Float)
}
