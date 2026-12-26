package com.example.yourhour

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Reminder"
        val requestCode = intent.getIntExtra(
            ReminderScheduler.EXTRA_REQUEST_CODE,
            System.currentTimeMillis().toInt()
        )
        if (PermissionUtils.hasNotificationPermission(context)) {
            showReminder(context, title, requestCode)
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TodoManager(appContext).markReminderDelivered(requestCode)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showReminder(context: Context, title: String, requestCode: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        NotificationHelper.createRemindersChannel(context)

        val notification = NotificationCompat.Builder(context, NotificationHelper.REMINDERS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Sand Hour Reminder")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(NotificationHelper.openTabIntent(context, AppTab.LIFE, LifeSection.TODOS))
            .setAutoCancel(true)
            .build()

        manager.notify(requestCode, notification)
    }
}
