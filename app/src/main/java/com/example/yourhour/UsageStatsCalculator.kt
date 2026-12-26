package com.example.yourhour

import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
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
        SCREEN_OFF_OR_LOCKED,
        SCREEN_ON_OR_UNLOCKED,
        KEYGUARD_UNLOCKED
    }
}

object UsageStatsCalculator {

    private val DAY_NAMES = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    /** How far before a window to read events, to catch an app that was already open when it began. */
    private const val LOOKBACK_MS = 6 * 3_600_000L

    /** Android keeps detailed events for about a week and only coarse buckets beyond that. */
    private const val EVENT_HISTORY_DAYS = 6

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

    /**
     * Splits each bucket's total by how much of it overlaps the range. Yearly buckets run for a year
     * from an arbitrary start date, so counting them whole or not at all is badly wrong.
     */
    internal fun prorateBucketTotal(
        entries: List<BucketUsageEntry>,
        rangeStartMs: Long,
        rangeEndMs: Long
    ): Long {
        if (rangeEndMs <= rangeStartMs) return 0L
        return entries
            .filter { it.totalTimeInForeground > 0L }
            .groupBy { it.packageName to it.firstTimeStamp }
            .values
            .sumOf { duplicates ->
                val bucket = duplicates.maxBy { it.totalTimeInForeground }
                val length = bucket.lastTimeStamp - bucket.firstTimeStamp
                if (length <= 0L) {
                    if (bucket.lastTimeUsed in rangeStartMs..rangeEndMs) bucket.totalTimeInForeground else 0L
                } else {
                    val overlap = (minOf(bucket.lastTimeStamp, rangeEndMs) - maxOf(bucket.firstTimeStamp, rangeStartMs))
                        .coerceAtLeast(0L)
                    (bucket.totalTimeInForeground * (overlap.toDouble() / length)).toLong()
                }
            }
    }

    internal fun computeWindowDuration(
        events: List<UsageEventRecord>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Long = computeAppDurations(events, windowStartMs, windowEndMs).values.sum()

    /** Foreground time per app inside the window, including any session that is still open. */
    internal fun computeAppDurations(
        events: List<UsageEventRecord>,
        windowStartMs: Long,
        windowEndMs: Long
    ): Map<String, Long> {
        if (windowEndMs <= windowStartMs) return emptyMap()

        val openApps = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        fun addSession(packageName: String, start: Long, end: Long) {
            if (end > start) totals[packageName] = (totals[packageName] ?: 0L) + (end - start)
        }

        events.sortedBy { it.timeStamp }.forEach { ev ->
            val ts = ev.timeStamp.coerceIn(windowStartMs, windowEndMs)
            when (ev.kind) {
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    if (ev.timeStamp <= windowEndMs) {
                        openApps.putIfAbsent(ev.packageName, ts)
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> {
                    openApps.remove(ev.packageName)?.let { start -> addSession(ev.packageName, start, ts) }
                }
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    openApps.forEach { (pkg, start) -> addSession(pkg, start, ts) }
                    openApps.clear()
                }
                UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED,
                UsageEventRecord.Kind.KEYGUARD_UNLOCKED -> Unit
            }
        }

        val closeAt = minOf(System.currentTimeMillis(), windowEndMs)
        openApps.forEach { (pkg, start) -> addSession(pkg, start, closeAt) }

        return totals
    }

    private fun queryDailyBuckets(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): List<BucketUsageEntry> {
        if (endMs <= startMs) return emptyList()
        val rawStats: List<UsageStats> = try {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startMs, endMs) ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        return rawStats.map { it.toBucketEntry() }
    }

    private fun UsageStats.toBucketEntry() = BucketUsageEntry(
        packageName = packageName,
        firstTimeStamp = firstTimeStamp,
        lastTimeStamp = lastTimeStamp,
        lastTimeUsed = lastTimeUsed,
        totalTimeInForeground = totalTimeInForeground
    )

    /**
     * Today's foreground time per app, built from events. Android's daily buckets are not aligned to
     * midnight and leave out the session in progress, so they are only a fallback.
     */
    fun getTodayUsageMap(context: Context): Map<String, Long> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val (startMs, endMs) = dayRange(daysAgo = 0)
        val until = minOf(endMs, System.currentTimeMillis())
        val fromEvents = computeAppDurations(
            events = queryEventRecords(usm, startMs - LOOKBACK_MS, until),
            windowStartMs = startMs,
            windowEndMs = until
        )
        return fromEvents.ifEmpty {
            aggregateBucketTotals(queryDailyBuckets(usm, startMs, until), startMs, until)
        }
    }

    /** Total foreground time per day; index 0 is today, index 1 yesterday, and so on. */
    fun getDailyTotalsMillis(context: Context, days: Int): List<Long> {
        if (days <= 0) return emptyList()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val buckets = queryDailyBuckets(usm, dayRange(daysAgo = days - 1).first, now)
        return (0 until days).map { daysAgo ->
            val (startMs, endMs) = dayRange(daysAgo)
            val until = minOf(endMs, now)
            val events = if (daysAgo <= EVENT_HISTORY_DAYS) {
                queryEventRecords(usm, startMs - LOOKBACK_MS, until)
            } else {
                emptyList()
            }
            val fromEvents = computeAppDurations(events, startMs, until).values.sum()
            // Events from before the day started show that the whole day is still on record
            val coversWholeDay = events.any { it.timeStamp < startMs }
            if (fromEvents > 0L && coversWholeDay) {
                fromEvents
            } else {
                maxOf(fromEvents, aggregateBucketTotals(buckets, startMs, until).values.sum())
            }
        }
    }

    /**
     * Android forgets detailed usage after about a week, so past days never drop below the total this
     * app saved at the time. Index 0 is today and is always taken as measured.
     */
    internal fun backfillFromHistory(
        totals: List<Long>,
        history: Map<String, DailyUsageSnapshot>,
        today: LocalDate
    ): List<Long> = totals.mapIndexed { daysAgo, millis ->
        if (daysAgo == 0) {
            millis
        } else {
            maxOf(millis, history[today.minusDays(daysAgo.toLong()).toString()]?.screenTimeMillis ?: 0L)
        }
    }

    /** Chart points for [count] days ending [endDaysAgo] days ago, oldest first. */
    internal fun toUsagePoints(
        totals: List<Long>,
        today: LocalDate,
        endDaysAgo: Int,
        count: Int
    ): List<DayUsagePoint> = (endDaysAgo + count - 1 downTo endDaysAgo).map { daysAgo ->
        DayUsagePoint(
            label = DAY_NAMES[today.minusDays(daysAgo.toLong()).dayOfWeek.value % 7],
            hours = TimeMath.millisToFractionalHours(totals.getOrElse(daysAgo) { 0L })
        )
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
        return prorateBucketTotal(stats.map { it.toBucketEntry() }, startCal.timeInMillis, now)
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

    fun getTodayTimeline(context: Context): List<TimelineSession> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = context.packageManager
        val (dayStart, dayEnd) = dayRange(daysAgo = 0)
        val now = minOf(dayEnd, System.currentTimeMillis())
        val records = queryEventRecords(usm, dayStart - LOOKBACK_MS, now)
        val labelCache = mutableMapOf<String, String>()
        return TimelineBuilder.buildTimeline(
            events = records,
            dayStartMs = dayStart,
            dayEndMs = now,
            appNameResolver = { pkg ->
                labelCache.getOrPut(pkg) { resolveAppLabel(pm, pkg) }
            }
        )
    }

    fun getPickupSummaryForDay(
        context: Context,
        daysAgo: Int = 0,
        broadcastUnlocksMs: List<Long> = emptyList()
    ): PickupSummary {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val (dayStart, dayEnd) = dayRange(daysAgo = daysAgo)
        val now = if (daysAgo == 0) minOf(dayEnd, System.currentTimeMillis()) else dayEnd
        val records = queryEventRecords(usm, dayStart - LOOKBACK_MS, now)
        return PickupAnalyzer.analyzeDay(
            events = records,
            broadcastUnlocksMs = broadcastUnlocksMs,
            dayStartMs = dayStart,
            dayEndMs = now
        )
    }

    fun getMorningSocialUsageMillis(context: Context): Long {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val morningStart = todayTimeMillis(4, 0)
        val morningEnd = minOf(todayTimeMillis(10, 0), now)
        if (morningEnd <= morningStart) return 0L

        val records = queryEventRecords(usm, morningStart - 3_600_000L, morningEnd)
        val socialRecords = records.filter { rec ->
            rec.kind != UsageEventRecord.Kind.APP_FOREGROUND && rec.kind != UsageEventRecord.Kind.APP_BACKGROUND ||
                isSocialApp(pm, rec.packageName)
        }
        return computeWindowDuration(socialRecords, morningStart, morningEnd)
    }

    private fun isSocialApp(pm: PackageManager, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        try {
            val info = pm.getApplicationInfo(packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && info.category == ApplicationInfo.CATEGORY_SOCIAL) {
                return true
            }
        } catch (_: Exception) {
            // Fall through to offline package heuristic
        }
        val lower = packageName.lowercase()
        return lower.contains("instagram") ||
            lower.contains("facebook") ||
            lower.contains("twitter") ||
            lower.contains("x.android") ||
            lower.contains("tiktok") ||
            lower.contains("musically") ||
            lower.contains("snapchat") ||
            lower.contains("reddit") ||
            lower.contains("threads") ||
            lower.contains("pinterest")
    }

    private fun queryExactWindowMillis(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): Long {
        if (endMs <= startMs) return 0L
        val records = queryEventRecords(usm, startMs - LOOKBACK_MS, endMs)
        return computeWindowDuration(records, startMs, endMs)
    }

    private fun queryEventRecords(
        usm: UsageStatsManager,
        startMs: Long,
        endMs: Long
    ): List<UsageEventRecord> {
        if (endMs <= startMs) return emptyList()
        val records = mutableListOf<UsageEventRecord>()
        try {
            val events = usm.queryEvents(startMs, endMs)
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
                    UsageEvents.Event.KEYGUARD_SHOWN,
                    UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED
                    UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED
                    UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventRecord.Kind.KEYGUARD_UNLOCKED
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
            return emptyList()
        }
        return records
    }

    internal data class ForegroundAppProbe(
        val packageName: String?,
        val sessionStartMs: Long,
        val screenLockedOrOff: Boolean
    )

    internal fun probeForegroundApp(
        context: Context,
        startMs: Long,
        endMs: Long,
        initialPkg: String? = null,
        initialStartMs: Long = endMs
    ): ForegroundAppProbe {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val records = queryEventRecords(usm, startMs, endMs).sortedBy { it.timeStamp }
        var activePkg: String? = initialPkg
        var activeStart = initialStartMs
        var screenOff = false

        records.forEach { ev ->
            when (ev.kind) {
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    screenOff = false
                    if (ev.packageName.isNotBlank() && activePkg != ev.packageName) {
                        activePkg = ev.packageName
                        activeStart = ev.timeStamp
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> {
                    if (activePkg == ev.packageName) {
                        activePkg = null
                    }
                }
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    activePkg = null
                    screenOff = true
                }
                UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED,
                UsageEventRecord.Kind.KEYGUARD_UNLOCKED -> {
                    screenOff = false
                }
            }
        }
        return ForegroundAppProbe(activePkg, activeStart, screenOff)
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
