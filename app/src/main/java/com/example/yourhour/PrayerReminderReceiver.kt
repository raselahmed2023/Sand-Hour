package com.example.yourhour

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PrayerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayerName = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER_NAME) ?: "Prayer"
        val prayerTime = intent.getStringExtra(PrayerReminderScheduler.EXTRA_PRAYER_TIME).orEmpty()

        if (PermissionUtils.hasNotificationPermission(context)) {
            NotificationHelper.createPrayerChannel(context)
            val body = if (prayerTime.isNotBlank()) {
                "It is time for $prayerName ($prayerTime). Pause gently and reconnect."
            } else {
                "It is time for $prayerName. Pause gently and reconnect."
            }
            val notification = NotificationCompat.Builder(context, NotificationHelper.PRAYER_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("🕌 $prayerName Wakt")
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(NotificationHelper.openTabIntent(context, AppTab.LIFE, LifeSection.HABITS))
                .setAutoCancel(true)
                .build()

            context.getSystemService(NotificationManager::class.java)?.notify(7702, notification)
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PrayerReminderScheduler.syncFromSettings(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
