package com.example.yourhour

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class PrayerTimezoneTest {

    private val sampleDates = (1..12).map { LocalDate.of(2026, it, 21) }

    @Test
    fun `every preset city calculates in every device time zone without crashing`() {
        val failures = mutableListOf<String>()
        OfflinePrayerCities.presets.forEach { city ->
            for (offset in -12..14) {
                PrayerCalculationMethod.entries.forEach { method ->
                    sampleDates.forEach { date ->
                        runCatching {
                            PrayerTimesCalculator.calculateForDate(
                                date = date,
                                latitude = city.latitude,
                                longitude = city.longitude,
                                timeZoneOffsetHours = offset.toDouble(),
                                method = method,
                                hanafiAsr = city.defaultHanafi
                            )
                        }.onFailure { failures += "${city.name} UTC$offset $method $date: ${it.message}" }
                    }
                }
            }
        }
        assertTrue("${failures.size} failures, e.g. ${failures.take(3)}", failures.isEmpty())
    }

    @Test
    fun `high latitude summer sunset after midnight does not crash`() {
        // Reykjavik keeps UTC all year, so midsummer sunset lands just after civil midnight
        val schedule = PrayerTimesCalculator.calculateForDate(
            date = LocalDate.of(2026, 6, 21),
            latitude = 64.1466,
            longitude = -21.9426,
            timeZoneOffsetHours = 0.0,
            method = PrayerCalculationMethod.MWL,
            hanafiAsr = false
        )
        assertEquals(5, schedule.orderedPrayers.size)
    }

    @Test
    fun `changing the device time zone only shifts the clock and keeps the same instants`() {
        val date = LocalDate.of(2026, 3, 21)
        fun minutesUtc(offset: Int): List<Int> = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = 23.8103,
            longitude = 90.4125,
            timeZoneOffsetHours = offset.toDouble(),
            method = PrayerCalculationMethod.KARACHI,
            hanafiAsr = true
        ).orderedPrayers.map { (_, time) ->
            Math.floorMod(time.hour * 60 + time.minute - offset * 60, 24 * 60)
        }

        val home = minutesUtc(6)
        listOf(-8, -5, 0, 1, 9, 12).forEach { offset ->
            minutesUtc(offset).zip(home).forEach { (actual, expected) ->
                val diff = Math.floorMod(actual - expected, 24 * 60)
                assertTrue("UTC$offset drifted by $diff min", diff <= 2 || diff >= 24 * 60 - 2)
            }
        }
    }

    @Test
    fun `next prayer picks the soonest time when the schedule wraps past midnight`() {
        // Dhaka prayers on a New York clock: Fajr is in the evening, Dhuhr just after midnight
        val times = listOf(
            "Fajr" to LocalTime.of(18, 15),
            "Dhuhr" to LocalTime.of(0, 58),
            "Asr" to LocalTime.of(4, 30),
            "Maghrib" to LocalTime.of(6, 20),
            "Isha" to LocalTime.of(7, 40)
        )
        val today = LocalDate.of(2026, 12, 19)
        val schedule = DailyPrayerSchedule(today, times.toMap(), times)
        val tomorrow = schedule.copy(date = today.plusDays(1))

        val early = PrayerTimesCalculator.findNextPrayer(LocalTime.of(0, 30), schedule, tomorrow)
        assertEquals("Dhuhr", early.prayerName)
        assertEquals(28L, early.minutesRemaining)

        val late = PrayerTimesCalculator.findNextPrayer(LocalTime.of(23, 0), schedule, tomorrow)
        assertEquals("Dhuhr", late.prayerName)
        assertTrue(late.isTomorrow)
        assertEquals(118L, late.minutesRemaining)
    }

    @Test
    fun `a new install starts from the preset city of its own time zone`() {
        mapOf(
            "Asia/Dhaka" to "Dhaka",
            "Asia/Karachi" to "Karachi",
            "Asia/Riyadh" to "Riyadh",
            "Asia/Dubai" to "Dubai",
            "Asia/Kuala_Lumpur" to "Kuala Lumpur",
            "Asia/Jakarta" to "Jakarta",
            "Europe/Istanbul" to "Istanbul",
            "Europe/London" to "London",
            "Africa/Cairo" to "Cairo",
            "America/New_York" to "New York",
            "America/Toronto" to "Toronto",
            "Australia/Sydney" to "Sydney"
        ).forEach { (zone, city) ->
            val settings = AppSettingsManager.fromPreferences(emptyPreferences(), ZoneId.of(zone).id)
            val preset = OfflinePrayerCities.presets.single { it.name == city }
            assertEquals(zone, city, settings.prayerCityName)
            assertEquals(zone, preset.latitude, settings.prayerLatitude, 0.0)
            assertEquals(zone, preset.longitude, settings.prayerLongitude, 0.0)
            assertEquals(zone, preset.defaultMethod.name, settings.prayerMethodName)
            assertEquals(zone, preset.defaultHanafi, settings.prayerHanafiAsr)
            assertFalse(zone, settings.prayerCityChosen)
        }

        // No preset shares these zones, so the app keeps Dhaka and asks for a city
        listOf("Asia/Kolkata", "Africa/Lagos", "UTC").forEach { zone ->
            val settings = AppSettingsManager.fromPreferences(emptyPreferences(), zone)
            assertEquals(zone, "Dhaka", settings.prayerCityName)
            assertFalse(zone, settings.prayerCityChosen)
        }
    }

    @Test
    fun `a saved city stays put when the owner travels`() {
        val saved = preferencesOf(
            AppSettingsManager.KEY_PRAYER_CITY to "Makkah",
            AppSettingsManager.KEY_PRAYER_LAT to 21.3891,
            AppSettingsManager.KEY_PRAYER_LON to 39.8579,
            AppSettingsManager.KEY_PRAYER_METHOD to "UMM_AL_QURA",
            AppSettingsManager.KEY_PRAYER_HANAFI to false
        )
        val settings = AppSettingsManager.fromPreferences(saved, "Europe/London")
        assertEquals("Makkah", settings.prayerCityName)
        assertEquals(21.3891, settings.prayerLatitude, 0.0)
        assertEquals("UMM_AL_QURA", settings.prayerMethodName)
        assertTrue(settings.prayerCityChosen)
    }
}
