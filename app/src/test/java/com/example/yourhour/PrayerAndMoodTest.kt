package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class PrayerAndMoodTest {

    @Test
    fun `offline prayer calculator produces chronological times and Hanafi Asr is later than Shafi`() {
        val date = LocalDate.of(2026, 12, 19)
        val shafi = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = 23.8103,
            longitude = 90.4125,
            timeZoneOffsetHours = 6.0,
            method = PrayerCalculationMethod.KARACHI,
            hanafiAsr = false
        )
        val hanafi = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = 23.8103,
            longitude = 90.4125,
            timeZoneOffsetHours = 6.0,
            method = PrayerCalculationMethod.KARACHI,
            hanafiAsr = true
        )

        val fajr = shafi.timesByName.getValue("Fajr")
        val dhuhr = shafi.timesByName.getValue("Dhuhr")
        val asrShafi = shafi.timesByName.getValue("Asr")
        val asrHanafi = hanafi.timesByName.getValue("Asr")
        val maghrib = shafi.timesByName.getValue("Maghrib")
        val isha = shafi.timesByName.getValue("Isha")

        assertTrue(fajr.isBefore(dhuhr))
        assertTrue(dhuhr.isBefore(asrShafi))
        assertTrue(asrShafi.isBefore(asrHanafi))
        assertTrue(asrHanafi.isBefore(maghrib))
        assertTrue(maghrib.isBefore(isha))

        // Dhaka mid-December sanity bounds: Fajr around ~5:05-5:25 AM, Maghrib around ~5:10-5:25 PM
        assertTrue(fajr.hour == 5)
        assertTrue(maghrib.hour == 17)
    }

    @Test
    fun `Umm al-Qura Isha is exactly 90 minutes after Maghrib and next prayer wraps past Isha`() {
        val today = LocalDate.of(2026, 6, 15)
        val tomorrow = today.plusDays(1)
        val schedToday = PrayerTimesCalculator.calculateForDate(
            date = today,
            latitude = 21.3891,
            longitude = 39.8579,
            timeZoneOffsetHours = 3.0,
            method = PrayerCalculationMethod.UMM_AL_QURA,
            hanafiAsr = false
        )
        val schedTomorrow = PrayerTimesCalculator.calculateForDate(
            date = tomorrow,
            latitude = 21.3891,
            longitude = 39.8579,
            timeZoneOffsetHours = 3.0,
            method = PrayerCalculationMethod.UMM_AL_QURA,
            hanafiAsr = false
        )

        val maghrib = schedToday.timesByName.getValue("Maghrib")
        val isha = schedToday.timesByName.getValue("Isha")
        val maghribMin = maghrib.hour * 60 + maghrib.minute
        val ishaMin = isha.hour * 60 + isha.minute
        assertEquals(90, ishaMin - maghribMin)

        val lateNight = LocalTime.of(23, 30)
        val next = PrayerTimesCalculator.findNextPrayer(lateNight, schedToday, schedTomorrow)
        assertEquals("Fajr", next.prayerName)
        assertTrue(next.isTomorrow)
    }

    @Test
    fun `mood insight waits for 3 paired days and correlates calm vs drained screen time`() {
        val history = mapOf(
            "2026-12-16" to DailyUsageSnapshot("2026-12-16", 2 * 3_600_000L, 20, 0L),
            "2026-12-17" to DailyUsageSnapshot("2026-12-17", 3 * 3_600_000L, 30, 0L),
            "2026-12-18" to DailyUsageSnapshot("2026-12-18", 5 * 3_600_000L, 70, 0L),
            "2026-12-19" to DailyUsageSnapshot("2026-12-19", 6 * 3_600_000L, 80, 0L)
        )

        val twoDaysOnly = MoodInsightCalculator.computeInsight(
            entries = listOf(
                MoodEntry("2026-12-16", MoodLevel.CALM),
                MoodEntry("2026-12-18", MoodLevel.DRAINED)
            ),
            historyByDate = history
        )
        assertFalse(twoDaysOnly.hasEnoughData)
        assertTrue(twoDaysOnly.summaryText.contains("1 more day"))

        val fourDays = MoodInsightCalculator.computeInsight(
            entries = listOf(
                MoodEntry("2026-12-16", MoodLevel.CALM),
                MoodEntry("2026-12-17", MoodLevel.GOOD),
                MoodEntry("2026-12-18", MoodLevel.RESTLESS),
                MoodEntry("2026-12-19", MoodLevel.DRAINED)
            ),
            historyByDate = history
        )
        assertTrue(fourDays.hasEnoughData)
        assertNotNull(fourDays.calmGoodAvgMillis)
        assertNotNull(fourDays.drainedRestlessAvgMillis)
        assertEquals((2.5 * 3_600_000L).toLong(), fourDays.calmGoodAvgMillis)
        assertEquals((5.5 * 3_600_000L).toLong(), fourDays.drainedRestlessAvgMillis)
        assertTrue(fourDays.summaryText.contains("2h 30m"))
        assertTrue(fourDays.summaryText.contains("5h 30m"))
    }

    @Test
    fun `bedtime logic handles overnight wrap and same-day windows`() {
        // 11:00 PM to 6:00 AM
        assertTrue(BedtimeLogic.isWithinBedtime(23, 0, 23, 0, 6, 0))
        assertTrue(BedtimeLogic.isWithinBedtime(2, 30, 23, 0, 6, 0))
        assertFalse(BedtimeLogic.isWithinBedtime(6, 0, 23, 0, 6, 0))
        assertFalse(BedtimeLogic.isWithinBedtime(15, 0, 23, 0, 6, 0))

        // Same-day window 01:00 to 05:00
        assertTrue(BedtimeLogic.isWithinBedtime(3, 15, 1, 0, 5, 0))
        assertFalse(BedtimeLogic.isWithinBedtime(23, 30, 1, 0, 5, 0))
    }

    @Test
    fun `offline prayer calculator handles southern hemisphere and high latitude safely`() {
        val date = LocalDate.of(2026, 6, 21)
        val sydney = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = -33.8688,
            longitude = 151.2093,
            timeZoneOffsetHours = 10.0,
            method = PrayerCalculationMethod.MWL,
            hanafiAsr = false
        )
        val london = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = 51.5072,
            longitude = -0.1276,
            timeZoneOffsetHours = 1.0,
            method = PrayerCalculationMethod.ISNA,
            hanafiAsr = true
        )
        listOf(sydney, london).forEach { sched ->
            val fajr = sched.timesByName.getValue("Fajr")
            val dhuhr = sched.timesByName.getValue("Dhuhr")
            val asr = sched.timesByName.getValue("Asr")
            val maghrib = sched.timesByName.getValue("Maghrib")
            val isha = sched.timesByName.getValue("Isha")
            assertTrue(fajr.isBefore(dhuhr))
            assertTrue(dhuhr.isBefore(asr))
            assertTrue(asr.isBefore(maghrib))
            assertTrue(maghrib.isBefore(isha))
        }
    }
}
