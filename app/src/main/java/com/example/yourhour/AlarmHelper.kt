package com.example.yourhour

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

enum class AlarmScheduleResult {
    EXACT,
    INEXACT,
    FAILED
}

/** One place for the exact-alarm permission check and its fallback, shared by every scheduler. */
internal object AlarmHelper {

    fun schedule(
        context: Context,
        requestCode: Int,
        intent: Intent,
        triggerAtMillis: Long
    ): AlarmScheduleResult {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                return AlarmScheduleResult.EXACT
            } catch (_: SecurityException) {
                // Permission was withdrawn between the check and the call; fall back below
            } catch (_: RuntimeException) {
                return AlarmScheduleResult.FAILED
            }
        }
        return try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            AlarmScheduleResult.INEXACT
        } catch (_: RuntimeException) {
            AlarmScheduleResult.FAILED
        }
    }

    fun cancel(context: Context, requestCode: Int, intent: Intent) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent)
        pendingIntent.cancel()
    }
}
