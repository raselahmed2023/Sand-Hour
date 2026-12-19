package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderSchedulerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour24: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `12 AM schedules for midnight hour 00 not noon`() {
        val now = utcMillis(2026, Calendar.DECEMBER, 19, 10, 0) // 10:00 AM
        val trigger = ReminderScheduler.computeNextTriggerMillis(
            nowMillis = now,
            hour12 = 12,
            minute = 15,
            isPm = false,
            timeZone = utc
        )
        // Since 00:15 today already passed at 10:00 AM, it must roll to 00:15 next day
        val expected = utcMillis(2026, Calendar.DECEMBER, 20, 0, 15)
        assertEquals(expected, trigger)
    }

    @Test
    fun `12 PM schedules for noon hour 12 not next midnight`() {
        val now = utcMillis(2026, Calendar.DECEMBER, 19, 10, 0) // 10:00 AM
        val trigger = ReminderScheduler.computeNextTriggerMillis(
            nowMillis = now,
            hour12 = 12,
            minute = 30,
            isPm = true,
            timeZone = utc
        )
        val expected = utcMillis(2026, Calendar.DECEMBER, 19, 12, 30)
        assertEquals(expected, trigger)
    }

    @Test
    fun `passed time rolls forward to next day with zeroed milliseconds`() {
        val now = utcMillis(2026, Calendar.DECEMBER, 19, 20, 5) + 450L
        val trigger = ReminderScheduler.computeNextTriggerMillis(
            nowMillis = now,
            hour12 = 8,
            minute = 5,
            isPm = true,
            timeZone = utc
        )
        val expected = utcMillis(2026, Calendar.DECEMBER, 20, 20, 5)
        assertEquals(expected, trigger)
        assertEquals(0L, trigger % 1000L)
    }

    @Test
    fun `parseDisplayTime parses AM and PM and rejects invalid strings`() {
        assertEquals(Triple(12, 0, false), ReminderScheduler.parseDisplayTime("12:00 AM"))
        assertEquals(Triple(7, 45, true), ReminderScheduler.parseDisplayTime("07:45 PM"))
        assertNull(ReminderScheduler.parseDisplayTime("invalid"))
        assertNull(ReminderScheduler.parseDisplayTime("07:45"))
    }
}
