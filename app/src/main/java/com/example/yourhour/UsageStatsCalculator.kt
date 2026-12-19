package com.example.yourhour

import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.util.Calendar

data class AppUsageInfo(
    val appName: String,
    val packageName: String,
    val usageTime: Long
)

data class DayUsagePoint(
    val label: String,
    val hours: Float
)

data class DayBreakdown(
    val morningMillis: Long,
    val afternoonMillis: Long,
    val nightMillis: Long
)

internal data class BucketUsageEntry(
    val packageName: String,
    val firstTimeStamp: Long,
    val lastTimeStamp: Long,
    val lastTimeUsed: Long,
    val totalTimeInForeground: Long
)

internal data class UsageEventRecord(
    val packageName: String,
    val timeStamp: Long,
    val kind: Kind
) {
    enum class Kind {
        APP_FOREGROUND,
        APP_BACKGROUND,
        SCREEN_OFF_OR_LOCKED
    }
}

object UsageStatsCalculator {

    private val DAY_NAMES = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    internal fun aggregateBucketTotals(
        entries: List<BucketUsageEntry>,
        rangeStartMs: Long,
        rangeEndMs: Long
    ): Map<String, Long> {
        if (rangeEndMs <= rangeStartMs) return emptyMap()
        // Deduplicate buckets by (packageName, firstTimeStamp) taking max foreground time
        // and filtering out buckets whose midpoint lies outside [rangeStartMs, rangeEndMs].
        val dedupedBuckets = mutableMapOf<Pair<String, Long>, Long>()
        entries.forEach { entry ->
            if (entry.totalTimeInForeground <= 0L) return@forEach
            val bucketMid = if (entry.lastTimeStamp >= entry.firstTimeStamp) {
                (entry.firstTimeStamp + entry.lastTimeStamp) / 2L
            } else {
                entry.lastTimeUsed
            }
            val inRange = bucketMid in rangeStartMs..rangeEndMs ||
                (entry.lastTimeStamp == entry.firstTimeStamp && entry.lastTimeUsed in rangeStartMs..rangeEndMs)
            if (!inRange) return@forEach

            val bucketKey = entry.packageName to entry.firstTimeStamp
            val existing = dedupedBuckets[bucketKey] ?: 0L
            if (entry.totalTimeInForeground > existing) {
                dedupedBuckets[bucketKey] = entry.totalTimeInForeground
            }
        }

        val totals = mutableMapOf<String, Long>()
        dedupedBuckets.forEach { (pkgAndStart, fgTime) ->
            val pkg = pkgAndStart.first
            totals[pkg] = (totals[pkg] ?: 0L) + fgTime
        }
        return totals
    }

    internal fun computeWindowDuration(
        events: List<UsageEventRecord>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Long {
        if (windowEndMs <= windowStartMs) return 0L

        val openApps = mutableMapOf<String, Long>()
        var total = 0L

        events.sortedBy { it.timeStamp }.forEach { ev ->
            val ts = ev.timeStamp.coerceIn(windowStartMs, windowEndMs)
            when (ev.kind) {
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    if (ev.timeStamp <= windowEndMs) {
                        openApps.putIfAbsent(ev.packageName, ts)
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> {
                    val start = openApps.remove(ev.packageName)
                    if (start != null && ts > start) {
                        total += (ts - start)
                    }
                }
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    openApps.values.forEach { start ->
                        if (ts > start) {
                            total += (ts - start)
                        }
                    }
                    openApps.clear()
                }
            }
        }

        if (openApps.isNotEmpty()) {
            val closeAt = minOf(System.currentTimeMillis(), windowEndMs)
            openApps.values.forEach { start ->
                if (closeAt > start) {
                    total += (closeAt - start)
                }
            }
        }

        return total.coerceAtLeast(0L)
    }

    private fun queryDailyTotals(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): Map<String, Long> {
        if (endMs <= startMs) return emptyMap()
        val rawStats: List<UsageStats> = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        val entries = rawStats.map { stat ->
            BucketUsageEntry(
                packageName = stat.packageName,
                firstTimeStamp = stat.firstTimeStamp,
                lastTimeStamp = stat.lastTimeStamp,
                lastTimeUsed = stat.lastTimeUsed,
                totalTimeInForeground = stat.totalTimeInForeground
            )
        }
        return aggregateBucketTotals(entries, startMs, endMs)
    }

    fun getTodayUsageMap(context: Context): Map<String, Long> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val (startMs, endMs) = dayRange(daysAgo = 0)
        val now = System.currentTimeMillis()
        return queryDailyTotals(usm, startMs, minOf(endMs, now))
    }

    fun getTodayAppUsageList(context: Context): List<AppUsageInfo> {
        val pm = context.packageManager
        val usageMap = getTodayUsageMap(context)
        return usageMap.entries
            .filter { it.value > 0L }
            .map { (pkg, millis) ->
                AppUsageInfo(
                    appName = resolveAppLabel(pm, pkg),
                    packageName = pkg,
                    usageTime = millis
                )
            }
            .sortedByDescending { it.usageTime }
    }

    fun resolveAppLabel(pm: PackageManager, packageName: String): String {
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    fun getWeeklyUsage(context: Context, daysBackOffset: Int = 0): List<DayUsagePoint> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        return (daysBackOffset + 6 downTo daysBackOffset).map { offset ->
            val (startMs, endMs) = dayRange(daysAgo = offset)
            val cal = Calendar.getInstance().apply { timeInMillis = startMs }
            val dayLabel = DAY_NAMES[cal.get(Calendar.DAY_OF_WEEK) - 1]
            val totalMillis = queryDailyTotals(usm, startMs, endMs).values.sum()
            DayUsagePoint(dayLabel, TimeMath.millisToFractionalHours(totalMillis))
        }
    }

    fun getMonthlyUsage(context: Context, daysBackOffset: Int = 0): List<DayUsagePoint> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        return (daysBackOffset + 29 downTo daysBackOffset).mapIndexed { idx, offset ->
            val (startMs, endMs) = dayRange(daysAgo = offset)
            val totalMillis = queryDailyTotals(usm, startMs, endMs).values.sum()
            DayUsagePoint("${idx + 1}", TimeMath.millisToFractionalHours(totalMillis))
        }
    }

    fun getYesterdayUsageHours(context: Context): Float {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val (startMs, endMs) = dayRange(daysAgo = 1)
        val totalMillis = queryDailyTotals(usm, startMs, endMs).values.sum()
        return TimeMath.millisToFractionalHours(totalMillis)
    }

    fun getYearlyUsageMillis(context: Context): Long {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val startCal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val stats = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, startCal.timeInMillis, now)
                ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        val entries = stats.map { stat ->
            BucketUsageEntry(
                packageName = stat.packageName,
                firstTimeStamp = stat.firstTimeStamp,
                lastTimeStamp = stat.lastTimeStamp,
                lastTimeUsed = stat.lastTimeUsed,
                totalTimeInForeground = stat.totalTimeInForeground
            )
        }
        return aggregateBucketTotals(entries, startCal.timeInMillis, now).values.sum()
    }

    fun getDayBreakdown(context: Context): DayBreakdown {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()

        val morningStart = todayTimeMillis(4, 45)
        val morningEnd = minOf(todayTimeMillis(11, 0), now)
        val afternoonStart = todayTimeMillis(11, 0)
        val afternoonEnd = minOf(todayTimeMillis(18, 0), now)
        val earlyNightStart = todayTimeMillis(0, 0)
        val earlyNightEnd = minOf(todayTimeMillis(4, 45), now)
        val eveningStart = todayTimeMillis(18, 0)
        val tomorrowStart = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val eveningEnd = minOf(tomorrowStart, now)

        val morning = queryExactWindowMillis(usm, morningStart, morningEnd)
        val afternoon = queryExactWindowMillis(usm, afternoonStart, afternoonEnd)
        val night = queryExactWindowMillis(usm, eveningStart, eveningEnd) +
            queryExactWindowMillis(usm, earlyNightStart, earlyNightEnd)

        return DayBreakdown(
            morningMillis = morning,
            afternoonMillis = afternoon,
            nightMillis = night
        )
    }

    private fun queryExactWindowMillis(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): Long {
        if (endMs <= startMs) return 0L
        val lookbackMs = startMs - 6 * 3_600_000L
        val records = mutableListOf<UsageEventRecord>()

        try {
            val events = usm.queryEvents(lookbackMs, endMs)
            val event = UsageEvents.Event()
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            val bgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_PAUSED
            } else {
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_BACKGROUND
            }

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val kind = when (event.eventType) {
                    fgType -> UsageEventRecord.Kind.APP_FOREGROUND
                    bgType -> UsageEventRecord.Kind.APP_BACKGROUND
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED
                    else -> null
                }
                if (kind != null) {
                    records.add(
                        UsageEventRecord(
                            packageName = event.packageName.orEmpty(),
                            timeStamp = event.timeStamp,
                            kind = kind
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return 0L
        }

        return computeWindowDuration(records, startMs, endMs)
    }

    private fun dayRange(daysAgo: Int): Pair<Long, Long> {
        val startCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    private fun todayTimeMillis(hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
