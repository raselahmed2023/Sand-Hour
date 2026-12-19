package com.example.yourhour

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

    fun formatTime24To12(hour: Int, minute: Int): String {
        val time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    fun formatWindow(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): String {
        return "${formatTime24To12(startHour, startMinute)} – ${formatTime24To12(endHour, endMinute)}"
    }
}
