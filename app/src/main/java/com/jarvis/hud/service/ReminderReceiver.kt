package com.jarvis.hud.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.jarvis.hud.JarvisApp
import com.jarvis.hud.MainActivity
import com.jarvis.hud.R
import com.jarvis.hud.data.JarvisStore

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra(EXTRA_TEXT) ?: "Scheduled reminder"
        val id = intent.getStringExtra(EXTRA_ID)
        val reqCode = intent.getIntExtra(EXTRA_REQ_CODE, (System.currentTimeMillis() and 0x7FFFFFFF).toInt())

        if (!id.isNullOrBlank()) {
            JarvisStore(context).deleteReminder(id)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, JarvisApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Kiyara Reminder")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(reqCode, notification)
    }

    companion object {
        const val EXTRA_TEXT = "extra_reminder_text"
        const val EXTRA_ID = "extra_reminder_id"
        const val EXTRA_REQ_CODE = "extra_reminder_req_code"
    }
}
