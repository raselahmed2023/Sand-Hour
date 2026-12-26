package com.example.yourhour

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object BedtimeLogic {

    fun isWithinBedtime(
        nowHour: Int,
        nowMinute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Boolean {
        val nowMin = nowHour.coerceIn(0, 23) * 60 + nowMinute.coerceIn(0, 59)
        val startMin = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endMin = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)
        if (startMin == endMin) return false
        return if (startMin > endMin) {
            // Overnight window (e.g., 23:00 -> 06:00)
            nowMin >= startMin || nowMin < endMin
        } else {
            nowMin in startMin until endMin
        }
    }

    /**
     * The date on which the bedtime window containing [now] began, or null outside the window.
     * An overnight window keeps one identity across midnight, so its reminder is sent once per night.
     */
    fun windowStartDate(
        now: LocalDateTime,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): LocalDate? {
        if (!isWithinBedtime(now.hour, now.minute, startHour, startMinute, endHour, endMinute)) return null
        val start = LocalTime.of(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
        return if (now.toLocalTime().isBefore(start)) now.toLocalDate().minusDays(1) else now.toLocalDate()
    }

    /**
     * The day being planned from the wind-down card. During bedtime that is the day the night ends on,
     * so planning at 00:30 means the coming morning; at any other time it is the next calendar day.
     */
    fun planningDate(
        now: LocalDateTime,
        bedtimeEnabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): LocalDate {
        val nextDay = now.toLocalDate().plusDays(1)
        if (!bedtimeEnabled) return nextDay
        val windowStart = windowStartDate(now, startHour, startMinute, endHour, endMinute) ?: return nextDay
        val isOvernight = startHour * 60 + startMinute > endHour * 60 + endMinute
        return if (isOvernight) windowStart.plusDays(1) else windowStart
    }

    fun formatTime24To12(hour: Int, minute: Int): String {
        val time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    fun formatWindow(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): String {
        return "${formatTime24To12(startHour, startMinute)} – ${formatTime24To12(endHour, endMinute)}"
    }
}
