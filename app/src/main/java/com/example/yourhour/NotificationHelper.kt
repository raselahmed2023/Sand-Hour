package com.example.yourhour

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.yourhour.widgets.WidgetIntentFactory

object NotificationHelper {

    const val LIMITS_CHANNEL_ID = "yourhour_limits"
    const val REMINDERS_CHANNEL_ID = "yourhour_reminders"
    const val FOCUS_CHANNEL_ID = "yourhour_focus"
    const val SERVICE_STATUS_CHANNEL_ID = "vacation_service_status"
    const val ALERTS_CHANNEL_ID = "vacation_notice"
    const val PRAYER_CHANNEL_ID = "yourhour_prayers"
    const val BEDTIME_CHANNEL_ID = "yourhour_bedtime"

    const val EXTRA_OPEN_TOMORROW_TOP3 = "open_tomorrow_top3"

    private const val PREF_NAME = "notif_shown_prefs"

    /** Tap target for notifications. The request code differs per target so they do not overwrite each other. */
    fun openTabIntent(context: Context, tab: AppTab, lifeSection: LifeSection? = null): PendingIntent {
        return PendingIntent.getActivity(
            context,
            4000 + tab.ordinal * 10 + (lifeSection?.ordinal ?: 0),
            WidgetIntentFactory.launchTabIntent(context, tab, lifeSection = lifeSection),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ensureChannel(
        context: Context,
        channelId: String,
        name: String,
        importance: Int,
        descriptionText: String
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(channelId, name, importance).apply {
            description = descriptionText
        }
        manager.createNotificationChannel(channel)
    }

    fun createNotificationChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = LIMITS_CHANNEL_ID,
            name = "App Limits",
            importance = NotificationManager.IMPORTANCE_HIGH,
            descriptionText = "Sand Hour per-app limit alerts"
        )
    }

    fun createRemindersChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = REMINDERS_CHANNEL_ID,
            name = "Task Reminders",
            importance = NotificationManager.IMPORTANCE_HIGH,
            descriptionText = "Sand Hour scheduled task reminders"
        )
    }

    fun createFocusChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = FOCUS_CHANNEL_ID,
            name = "Focus Timer",
            importance = NotificationManager.IMPORTANCE_HIGH,
            descriptionText = "Pomodoro work and break completion alerts"
        )
    }

    fun createPrayerChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = PRAYER_CHANNEL_ID,
            name = "Prayer Wakt Reminders",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
            descriptionText = "Gentle offline notifications for daily prayer times"
        )
    }

    fun createBedtimeChannel(context: Context) {
        ensureChannel(
            context = context,
            channelId = BEDTIME_CHANNEL_ID,
            name = "Bedtime Wind-Down",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
            descriptionText = "Evening reminder to unwind and plan tomorrow's Top 3 To-Dos"
        )
    }

    fun sendBedtimeWindDownNotification(context: Context): Boolean {
        if (!PermissionUtils.hasNotificationPermission(context)) return false
        createBedtimeChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TOMORROW_TOP3, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            3001,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, BEDTIME_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🌙 Bedtime Wind-Down")
            .setContentText("Rest your eyes and tap to jot down tomorrow's Top 3 To-Dos.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        context.getSystemService(NotificationManager::class.java)?.notify(3001, notification)
        return true
    }

    fun sendLimitAlert(
        context: Context,
        packageName: String,
        appName: String,
        percent: Int
    ) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        createNotificationChannel(context)

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val key = "${packageName}_$percent"
        if (prefs.getBoolean(key, false)) return

        val message = when (percent) {
            50 -> "You've used $appName for 50% of your daily limit."
            80 -> "Warning: 80% of your $appName limit reached."
            100 -> "Limit reached for $appName. Time to step back."
            else -> "Usage alert for $appName"
        }

        val notification = NotificationCompat.Builder(context, LIMITS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Sand Hour App Limit")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openTabIntent(context, AppTab.GOALS))
            .setAutoCancel(true)
            .build()

        val notifId = (packageName.hashCode() and 0x7FFF) * 1000 + percent
        context.getSystemService(NotificationManager::class.java)?.notify(notifId, notification)
        prefs.edit().putBoolean(key, true).apply()
    }

    fun sendFocusCompleteAlert(
        context: Context,
        completedWorkSession: Boolean,
        sessionCount: Int
    ) {
        if (!PermissionUtils.hasNotificationPermission(context)) return
        createFocusChannel(context)

        val (title, text) = if (completedWorkSession) {
            val isLong = sessionCount > 0 && sessionCount % 4 == 0
            "Focus session #$sessionCount complete" to if (isLong) {
                "Great discipline! Enjoy a 15-minute long break."
            } else {
                "Nice work! Take a 5-minute short break."
            }
        } else {
            "Break finished" to "Ready for your next focus session?"
        }

        val notification = NotificationCompat.Builder(context, FOCUS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openTabIntent(context, AppTab.FOCUS))
            .setAutoCancel(true)
            .build()

        context.getSystemService(NotificationManager::class.java)?.notify(2001, notification)
    }

    fun resetDailyAlerts(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
