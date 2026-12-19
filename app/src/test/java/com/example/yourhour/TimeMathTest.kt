package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeMathTest {

    @Test
    fun `formatDuration formats hours and minutes accurately`() {
        assertEquals("0m", TimeMath.formatDuration(0L))
        assertEquals("45m", TimeMath.formatDuration(45 * 60_000L))
        assertEquals("3h 59m", TimeMath.formatDuration((3 * 60 + 59) * 60_000L))
    }

    @Test
    fun `formatFractionalHours rounds minutes without truncating`() {
        // 3h 59m = 3.9833333h -> should not truncate to 3h 0m
        val hours = TimeMath.millisToFractionalHours((3 * 60 + 59) * 60_000L)
        assertEquals("3h 59m", TimeMath.formatFractionalHours(hours))
        assertEquals("0h 30m", TimeMath.formatFractionalHours(0.5f))
    }

    @Test
    fun `goal percentages do not truncate sub-hour progress`() {
        val threeHoursFiftyNineMin = (3 * 60 + 59) * 60_000L
        assertEquals(100, TimeMath.clampedGoalPercent(threeHoursFiftyNineMin, 4L))
        assertEquals(50, TimeMath.clampedGoalPercent(119 * 60_000L, 4L))
        assertEquals(100, TimeMath.clampedGoalPercent(6 * 3_600_000L, 4L))
        assertEquals(150, TimeMath.rawGoalPercent(6 * 3_600_000L, 4L))
    }

    @Test
    fun `isGoalExceeded triggers immediately past exact hour boundary`() {
        val fourHours = 4 * 3_600_000L
        val fourHoursOneMin = fourHours + 60_000L
        assertFalse(TimeMath.isGoalExceeded(fourHours, 4L))
        assertTrue(TimeMath.isGoalExceeded(fourHoursOneMin, 4L))
        assertEquals(0L, TimeMath.remainingMillis(fourHoursOneMin, 4L))
        assertEquals(60_000L, TimeMath.remainingMillis(fourHours - 60_000L, 4L))
    }
}
