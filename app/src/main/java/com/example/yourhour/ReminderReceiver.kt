package com.example.yourhour

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!PermissionUtils.hasNotificationPermission(context)) return

        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Reminder"
        val requestCode = intent.getIntExtra(
            ReminderScheduler.EXTRA_REQUEST_CODE,
            System.currentTimeMillis().toInt()
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        NotificationHelper.createRemindersChannel(context)

        val notification = NotificationCompat.Builder(context, NotificationHelper.REMINDERS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Sand Hour Reminder")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(requestCode, notification)
    }
}
