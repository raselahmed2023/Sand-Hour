package com.example.yourhour

import android.content.Context
import android.content.Intent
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
        // The margin skips the prayer whose alarm just fired. Taking the date from the same value keeps
        // the two together when the margin crosses midnight.
        val now = LocalDateTime.now().plusSeconds(5)
        val today = now.toLocalDate()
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

        val next = PrayerTimesCalculator.findNextPrayer(
            now = now.toLocalTime(),
            todaySchedule = todaySched,
            tomorrowSchedule = tomorrowSched
        )
        val targetDate = if (next.isTomorrow) tomorrow else today
        val triggerMillis = targetDate.atTime(next.prayerTime)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
            putExtra(EXTRA_PRAYER_NAME, next.prayerName)
            putExtra(EXTRA_PRAYER_TIME, next.formattedTime())
        }
        AlarmHelper.schedule(context, REQUEST_CODE, intent, triggerMillis)
    }

    fun cancelAll(context: Context) {
        AlarmHelper.cancel(context, REQUEST_CODE, Intent(context, PrayerReminderReceiver::class.java))
    }
}
