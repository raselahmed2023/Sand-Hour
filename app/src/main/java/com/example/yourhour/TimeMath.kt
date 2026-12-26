package com.example.yourhour

import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object TimeMath {

    fun formatDuration(millis: Long): String {
        val safeMillis = millis.coerceAtLeast(0L)
        val hours = TimeUnit.MILLISECONDS.toHours(safeMillis)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(safeMillis) % 60
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }

    fun formatFractionalHours(hours: Float): String {
        val totalMinutes = (hours.coerceAtLeast(0f) * 60f).roundToInt()
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "${h}h ${m}m"
    }

    fun millisToFractionalHours(millis: Long): Float {
        return millis.coerceAtLeast(0L) / 3_600_000f
    }

    /** Average over days that have data, so a new install or a gap does not drag the figure down. */
    fun averageRecordedHours(hours: List<Float>): Float {
        val recorded = hours.filter { it > 0f }
        return if (recorded.isEmpty()) 0f else recorded.average().toFloat()
    }

    fun rawGoalPercent(usedMillis: Long, goalHours: Long): Int {
        if (goalHours <= 0L) return 0
        val goalMillis = goalHours * 3_600_000.0
        return ((usedMillis.coerceAtLeast(0L) * 100.0) / goalMillis).roundToInt()
    }

    fun clampedGoalPercent(usedMillis: Long, goalHours: Long): Int {
        return rawGoalPercent(usedMillis, goalHours).coerceIn(0, 100)
    }

    fun isGoalExceeded(usedMillis: Long, goalHours: Long): Boolean {
        return goalHours > 0L && usedMillis > goalHours * 3_600_000L
    }

    fun remainingMillis(usedMillis: Long, goalHours: Long): Long {
        if (goalHours <= 0L) return 0L
        return (goalHours * 3_600_000L - usedMillis.coerceAtLeast(0L)).coerceAtLeast(0L)
    }
}
