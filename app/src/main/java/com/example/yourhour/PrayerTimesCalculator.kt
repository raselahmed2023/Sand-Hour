package com.example.yourhour

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

enum class PrayerCalculationMethod(
    val displayName: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaMinutesAfterMaghrib: Int? = null
) {
    KARACHI("Karachi (UIS)", 18.0, 18.0),
    MWL("Muslim World League", 18.0, 17.0),
    ISNA("ISNA (North America)", 15.0, 15.0),
    UMM_AL_QURA("Umm al-Qura (Makkah)", 18.5, 0.0, ishaMinutesAfterMaghrib = 90),
    EGYPTIAN("Egyptian General Authority", 19.5, 17.5);

    companion object {
        fun fromName(name: String?): PrayerCalculationMethod {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: KARACHI
        }
    }
}

data class PrayerCityPreset(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val defaultMethod: PrayerCalculationMethod,
    val defaultHanafi: Boolean
)

object OfflinePrayerCities {
    val presets: List<PrayerCityPreset> = listOf(
        PrayerCityPreset("Dhaka", 23.8103, 90.4125, PrayerCalculationMethod.KARACHI, true),
        PrayerCityPreset("Makkah", 21.3891, 39.8579, PrayerCalculationMethod.UMM_AL_QURA, false),
        PrayerCityPreset("Madinah", 24.5247, 39.5692, PrayerCalculationMethod.UMM_AL_QURA, false),
        PrayerCityPreset("Karachi", 24.8607, 67.0011, PrayerCalculationMethod.KARACHI, true),
        PrayerCityPreset("Lahore", 31.5204, 74.3587, PrayerCalculationMethod.KARACHI, true),
        PrayerCityPreset("Istanbul", 41.0082, 28.9784, PrayerCalculationMethod.MWL, true),
        PrayerCityPreset("Cairo", 30.0444, 31.2357, PrayerCalculationMethod.EGYPTIAN, false),
        PrayerCityPreset("Riyadh", 24.7136, 46.6753, PrayerCalculationMethod.UMM_AL_QURA, false),
        PrayerCityPreset("Dubai", 25.2048, 55.2708, PrayerCalculationMethod.UMM_AL_QURA, false),
        PrayerCityPreset("Kuala Lumpur", 3.1390, 101.6869, PrayerCalculationMethod.MWL, false),
        PrayerCityPreset("Jakarta", -6.2088, 106.8456, PrayerCalculationMethod.MWL, false),
        PrayerCityPreset("London", 51.5072, -0.1276, PrayerCalculationMethod.MWL, false),
        PrayerCityPreset("New York", 40.7128, -74.0060, PrayerCalculationMethod.ISNA, false),
        PrayerCityPreset("Toronto", 43.6532, -79.3832, PrayerCalculationMethod.ISNA, false),
        PrayerCityPreset("Sydney", -33.8688, 151.2093, PrayerCalculationMethod.MWL, false)
    )
}

data class DailyPrayerSchedule(
    val date: LocalDate,
    val timesByName: Map<String, LocalTime>,
    val orderedPrayers: List<Pair<String, LocalTime>>
)

data class NextPrayerInfo(
    val prayerName: String,
    val prayerTime: LocalTime,
    val minutesRemaining: Long,
    val isTomorrow: Boolean
) {
    fun formattedTime(): String {
        return prayerTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    fun formattedCountdown(): String {
        val h = minutesRemaining / 60
        val m = minutesRemaining % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }
}

/**
 * 100% offline astronomical prayer times calculator based on Meeus solar ephemeris
 * and standard PrayTimes spherical trigonometry equations.
 */
object PrayerTimesCalculator {

    private val PRAYER_ORDER = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    fun calculateForDate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        timeZoneOffsetHours: Double,
        method: PrayerCalculationMethod,
        hanafiAsr: Boolean
    ): DailyPrayerSchedule {
        val lat = latitude.coerceIn(-65.0, 65.0)
        val lon = longitude.coerceIn(-180.0, 180.0)
        val jd0 = julianDay(date.year, date.monthValue, date.dayOfMonth)

        // Initial approximations in day fraction
        var tFajr = 5.0 / 24.0
        var tSunrise = 6.0 / 24.0
        var tDhuhr = 12.0 / 24.0
        var tAsr = 15.0 / 24.0
        var tMaghrib = 18.0 / 24.0
        var tIsha = 19.5 / 24.0

        // Two refinement passes yield sub-minute solar accuracy
        repeat(2) {
            tFajr = computeSunDepressionHour(jd0 + tFajr, lat, lon, timeZoneOffsetHours, method.fajrAngle, afterNoon = false) / 24.0
            tSunrise = computeSunDepressionHour(jd0 + tSunrise, lat, lon, timeZoneOffsetHours, 0.833, afterNoon = false) / 24.0
            tDhuhr = computeDhuhrHour(jd0 + tDhuhr, lon, timeZoneOffsetHours) / 24.0
            tAsr = computeAsrHour(jd0 + tAsr, lat, lon, timeZoneOffsetHours, if (hanafiAsr) 2.0 else 1.0) / 24.0
            tMaghrib = computeSunDepressionHour(jd0 + tMaghrib, lat, lon, timeZoneOffsetHours, 0.833, afterNoon = true) / 24.0
            tIsha = if (method.ishaMinutesAfterMaghrib != null) {
                tMaghrib + (method.ishaMinutesAfterMaghrib / (24.0 * 60.0))
            } else {
                computeSunDepressionHour(jd0 + tIsha, lat, lon, timeZoneOffsetHours, method.ishaAngle, afterNoon = true) / 24.0
            }
        }

        // High-latitude angle-based adjustment (standard PrayTimes rule) when astronomical twilight persists past midnight
        var hFajr = tFajr * 24.0
        val hSunrise = tSunrise * 24.0
        val hDhuhr = tDhuhr * 24.0
        val hAsr = tAsr * 24.0
        val hMaghrib = tMaghrib * 24.0
        var hIsha = tIsha * 24.0

        val nightDuration = ((hSunrise + 24.0) - hMaghrib).coerceIn(1.0, 23.0)
        if (hFajr <= 0.0 || hFajr >= hSunrise || (hSunrise - hFajr) > nightDuration * 0.65) {
            hFajr = (hSunrise - (method.fajrAngle / 60.0) * nightDuration).coerceIn(0.05, hSunrise - 0.1)
        }
        if (method.ishaMinutesAfterMaghrib != null) {
            if (hIsha >= 23.98 || hIsha <= hMaghrib) {
                hIsha = (hMaghrib + (method.ishaMinutesAfterMaghrib / 60.0)).coerceAtMost(23.98)
            }
        } else if (hIsha >= 23.98 || hIsha <= hMaghrib || (hIsha - hMaghrib) > nightDuration * 0.65) {
            hIsha = (hMaghrib + (method.ishaAngle / 60.0) * nightDuration).coerceIn(hMaghrib + 0.1, 23.98)
        }

        val ordered = listOf(
            "Fajr" to fractionalHoursToLocalTime(hFajr),
            "Dhuhr" to fractionalHoursToLocalTime(hDhuhr),
            "Asr" to fractionalHoursToLocalTime(hAsr),
            "Maghrib" to fractionalHoursToLocalTime(hMaghrib),
            "Isha" to fractionalHoursToLocalTime(hIsha)
        )
        return DailyPrayerSchedule(
            date = date,
            timesByName = ordered.toMap(),
            orderedPrayers = ordered
        )
    }

    fun calculateForDate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
        method: PrayerCalculationMethod,
        hanafiAsr: Boolean
    ): DailyPrayerSchedule {
        val noon = ZonedDateTime.of(date, LocalTime.NOON, zoneId)
        val offsetHours = noon.offset.totalSeconds / 3600.0
        return calculateForDate(
            date = date,
            latitude = latitude,
            longitude = longitude,
            timeZoneOffsetHours = offsetHours,
            method = method,
            hanafiAsr = hanafiAsr
        )
    }

    fun findNextPrayer(
        now: LocalTime,
        todaySchedule: DailyPrayerSchedule,
        tomorrowSchedule: DailyPrayerSchedule
    ): NextPrayerInfo {
        for (name in PRAYER_ORDER) {
            val time = todaySchedule.timesByName[name] ?: continue
            if (!time.isBefore(now)) {
                val nowMin = now.hour * 60L + now.minute
                val targetMin = time.hour * 60L + time.minute
                return NextPrayerInfo(
                    prayerName = name,
                    prayerTime = time,
                    minutesRemaining = (targetMin - nowMin).coerceAtLeast(0L),
                    isTomorrow = false
                )
            }
        }
        val fajrTomorrow = tomorrowSchedule.timesByName["Fajr"] ?: LocalTime.of(5, 0)
        val nowMin = now.hour * 60L + now.minute
        val targetMin = fajrTomorrow.hour * 60L + fajrTomorrow.minute
        val minsLeft = (24L * 60L - nowMin) + targetMin
        return NextPrayerInfo(
            prayerName = "Fajr",
            prayerTime = fajrTomorrow,
            minutesRemaining = minsLeft.coerceAtLeast(0L),
            isTomorrow = true
        )
    }

    fun formatCompactTime(time: LocalTime): String {
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    private fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun solarDeclAndEqTime(jd: Double, longitude: Double): Pair<Double, Double> {
        val d = (jd - longitude / 360.0) - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val eqTime = (q / 15.0) - fixHour(ra)
        val wrappedEqTime = when {
            eqTime > 12.0 -> eqTime - 24.0
            eqTime < -12.0 -> eqTime + 24.0
            else -> eqTime
        }
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        return decl to wrappedEqTime
    }

    private fun computeDhuhrHour(jd: Double, longitude: Double, tzHours: Double): Double {
        val (_, eqTime) = solarDeclAndEqTime(jd, longitude)
        return fixHour(12.0 + tzHours - longitude / 15.0 - eqTime)
    }

    private fun computeSunDepressionHour(
        jd: Double,
        latitude: Double,
        longitude: Double,
        tzHours: Double,
        angleDegrees: Double,
        afterNoon: Boolean
    ): Double {
        val (decl, eqTime) = solarDeclAndEqTime(jd, longitude)
        val noon = 12.0 + tzHours - longitude / 15.0 - eqTime
        val numerator = -sinDeg(angleDegrees) - sinDeg(latitude) * sinDeg(decl)
        val denominator = cosDeg(latitude) * cosDeg(decl)
        val cosH = (numerator / denominator).coerceIn(-0.9999, 0.9999)
        val hourAngle = acosDeg(cosH) / 15.0
        return if (afterNoon) noon + hourAngle else noon - hourAngle
    }

    private fun computeAsrHour(
        jd: Double,
        latitude: Double,
        longitude: Double,
        tzHours: Double,
        shadowFactor: Double
    ): Double {
        val (decl, eqTime) = solarDeclAndEqTime(jd, longitude)
        val noon = 12.0 + tzHours - longitude / 15.0 - eqTime
        val asrAlt = atanDeg(1.0 / (shadowFactor + tanDeg(abs(latitude - decl))))
        val numerator = sinDeg(asrAlt) - sinDeg(latitude) * sinDeg(decl)
        val denominator = cosDeg(latitude) * cosDeg(decl)
        val cosH = (numerator / denominator).coerceIn(-0.9999, 0.9999)
        val hourAngle = acosDeg(cosH) / 15.0
        return noon + hourAngle
    }

    private fun fractionalHoursToLocalTime(rawHours: Double): LocalTime {
        val normalized = fixHour(rawHours)
        val totalMinutes = (normalized * 60.0).roundToInt().coerceIn(0, 24 * 60 - 1)
        val hour = (totalMinutes / 60).coerceIn(0, 23)
        val minute = (totalMinutes % 60).coerceIn(0, 59)
        return LocalTime.of(hour, minute)
    }

    private fun sinDeg(deg: Double) = sin(deg * PI / 180.0)
    private fun cosDeg(deg: Double) = cos(deg * PI / 180.0)
    private fun tanDeg(deg: Double) = tan(deg * PI / 180.0)
    private fun asinDeg(x: Double) = asin(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun acosDeg(x: Double) = acos(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun atanDeg(x: Double) = atan(x) * 180.0 / PI
    private fun atan2Deg(y: Double, x: Double) = atan2(y, x) * 180.0 / PI

    private fun fixAngle(deg: Double): Double {
        val a = deg % 360.0
        return if (a < 0) a + 360.0 else a
    }

    private fun fixHour(hour: Double): Double {
        val h = hour % 24.0
        return if (h < 0) h + 24.0 else h
    }
}
