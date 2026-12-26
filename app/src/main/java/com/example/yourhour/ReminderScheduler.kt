package com.example.yourhour

import android.content.Context
import android.content.Intent
import java.util.Calendar
import java.util.TimeZone

/** Why pending reminders are being armed again. */
enum class ReminderRefresh {
    /** A reboot clears every alarm. */
    REBOOT,

    /** App update or exact-alarm grant: alarms are still set, but may now be exact. */
    ALARMS_KEPT,
    TIME_ZONE_CHANGED,
    BACKUP_RESTORED
}

object ReminderScheduler {

    const val EXTRA_TITLE = "title"
    const val EXTRA_REQUEST_CODE = "request_code"

    private const val HALF_DAY_MS = 12 * 3_600_000L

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
        if (hour !in 1..12 || minute !in 0..59) return null
        if (amPm != "AM" && amPm != "PM") return null
        return Triple(hour, minute, amPm == "PM")
    }

    /**
     * When [todo]'s alarm should fire after [reason], or null to leave it alone. Reminders ring once,
     * so one that was already delivered must not come back the next time the phone restarts.
     */
    internal fun nextTriggerFor(
        todo: TodoItem,
        reason: ReminderRefresh,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (todo.isDone || todo.reminderAtMillis == TodoItem.REMINDER_DELIVERED) return null
        val (hour12, minute, isPm) = parseDisplayTime(todo.reminderTime) ?: return null
        fun nextAfter(millis: Long) = computeNextTriggerMillis(millis, hour12, minute, isPm, timeZone)

        val planned = todo.reminderAtMillis
        if (planned <= 0L) {
            // Saved by an older version, which did not record whether the reminder had rung
            return when (reason) {
                ReminderRefresh.REBOOT, ReminderRefresh.BACKUP_RESTORED -> nextAfter(nowMillis)
                ReminderRefresh.ALARMS_KEPT, ReminderRefresh.TIME_ZONE_CHANGED -> null
            }
        }
        return when (reason) {
            // A trigger missed while the phone was off is in the past, so it rings straight away
            ReminderRefresh.REBOOT, ReminderRefresh.ALARMS_KEPT -> planned
            // Same clock time in the new zone, on the day closest to the original plan
            ReminderRefresh.TIME_ZONE_CHANGED ->
                nextAfter(planned - HALF_DAY_MS).takeIf { it > nowMillis } ?: nextAfter(nowMillis)
            ReminderRefresh.BACKUP_RESTORED ->
                planned.takeIf { it > nowMillis } ?: nextAfter(nowMillis)
        }
    }

    suspend fun rescheduleAll(context: Context, reason: ReminderRefresh) {
        val todoManager = TodoManager(context)
        val now = System.currentTimeMillis()
        val triggers = todoManager.getTodosSnapshot().mapNotNull { todo ->
            nextTriggerFor(todo, reason, now)?.let { todo to it }
        }
        // Save first: an overdue alarm fires at once and then marks itself delivered
        todoManager.setReminderTimes(triggers.associate { (todo, trigger) -> todo.id to trigger })
        triggers.forEach { (todo, trigger) ->
            scheduleReminder(context, todo.title, todo.requestCode, trigger)
        }
    }

    fun scheduleReminder(
        context: Context,
        title: String,
        requestCode: Int,
        triggerAtMillis: Long
    ): AlarmScheduleResult {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_REQUEST_CODE, requestCode)
        }
        return AlarmHelper.schedule(context, requestCode, intent, triggerAtMillis)
    }

    fun cancelReminder(context: Context, requestCode: Int) {
        AlarmHelper.cancel(context, requestCode, Intent(context, ReminderReceiver::class.java))
    }
}
