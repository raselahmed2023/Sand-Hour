package com.example.yourhour

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object PrayerReminderScheduler {

    const val EXTRA_PRAYER_NAME = "prayer_name"
    const val EXTRA_PRAYER_TIME = "prayer_time"
    private const val REQUEST_CODE = 7701

    suspend fun syncFromSettings(context: Context) {
        val settings = AppSettingsManager(context).getSnapshot()
        if (settings.prayerRemindersEnabled) {
            scheduleNextPrayer(context, settings)
        } else {
            cancelAll(context)
        }
    }

    fun scheduleNextPrayer(context: Context, settings: AppSettingsState) {
        if (!settings.prayerRemindersEnabled) {
            cancelAll(context)
            return
        }
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val method = PrayerCalculationMethod.fromName(settings.prayerMethodName)
        val todaySched = PrayerTimesCalculator.calculateForDate(
            date = today,
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )
        val tomorrowSched = PrayerTimesCalculator.calculateForDate(
            date = tomorrow,
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )

        val nowDateTime = LocalDateTime.now()
        val next = PrayerTimesCalculator.findNextPrayer(
            now = nowDateTime.toLocalTime().plusSeconds(5),
            todaySchedule = todaySched,
            tomorrowSchedule = tomorrowSched
        )
        val targetDate = if (next.isTomorrow) tomorrow else today
        val triggerMillis = targetDate.atTime(next.prayerTime)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, next.prayerName)
            putExtra(EXTRA_PRAYER_TIME, next.formattedTime())
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent) }
        } catch (_: RuntimeException) {
        }
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, PrayerReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}
