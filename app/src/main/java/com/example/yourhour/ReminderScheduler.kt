package com.example.yourhour

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import java.util.TimeZone

enum class AlarmScheduleResult {
    EXACT,
    INEXACT,
    FAILED
}

object ReminderScheduler {

    const val EXTRA_TITLE = "title"
    const val EXTRA_REQUEST_CODE = "request_code"

    /**
     * Computes the next future trigger timestamp for a 12-hour clock time.
     * Handles 12 AM (00:xx) and 12 PM (12:xx) without rolling into the wrong half-day.
     */
    fun computeNextTriggerMillis(
        nowMillis: Long,
        hour12: Int,
        minute: Int,
        isPm: Boolean,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val clampedHour12 = hour12.coerceIn(1, 12)
        val hour24 = (clampedHour12 % 12) + if (isPm) 12 else 0
        val clampedMinute = minute.coerceIn(0, 59)

        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, clampedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return calendar.timeInMillis
    }

    fun parseDisplayTime(timeStr: String): Triple<Int, Int, Boolean>? {
        val trimmed = timeStr.trim()
        val parts = trimmed.split(" ")
        if (parts.size != 2) return null
        val hm = parts[0].split(":")
        if (hm.size != 2) return null
        val hour = hm[0].toIntOrNull() ?: return null
        val minute = hm[1].toIntOrNull() ?: return null
        val amPm = parts[1].uppercase()
        if (amPm != "AM" && amPm != "PM") return null
        return Triple(hour, minute, amPm == "PM")
    }

    fun scheduleReminder(
        context: Context,
        title: String,
        hour12: Int,
        minute: Int,
        isPm: Boolean,
        requestCode: Int
    ): AlarmScheduleResult {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAtMillis = computeNextTriggerMillis(
            nowMillis = System.currentTimeMillis(),
            hour12 = hour12,
            minute = minute,
            isPm = isPm
        )
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        return if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                AlarmScheduleResult.EXACT
            } catch (_: SecurityException) {
                scheduleInexactFallback(alarmManager, triggerAtMillis, pendingIntent)
            } catch (_: RuntimeException) {
                AlarmScheduleResult.FAILED
            }
        } else {
            scheduleInexactFallback(alarmManager, triggerAtMillis, pendingIntent)
        }
    }

    private fun scheduleInexactFallback(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ): AlarmScheduleResult {
        return try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
            AlarmScheduleResult.INEXACT
        } catch (_: RuntimeException) {
            AlarmScheduleResult.FAILED
        }
    }

    fun cancelReminder(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}
