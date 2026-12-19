package com.example.yourhour

import kotlin.math.roundToInt

enum class MindfulBalanceTier(
    val label: String,
    val summary: String,
    val guidance: String
) {
    GROUNDED(
        label = "Grounded",
        summary = "Deep focus & minimal checking",
        guidance = "Your screen time and pickup frequency are both low over the past 7 days. Keep protecting your long phone-free stretches."
    ),
    MINDFUL(
        label = "Mindful",
        summary = "Intentional habits & calm breaks",
        guidance = "You check your phone purposefully and leave generous breathing room between sessions."
    ),
    BALANCED(
        label = "Balanced",
        summary = "Steady usage with room to trim",
        guidance = "Daily usage is moderate. Adding one longer phone-free break or a morning diet can push you toward Mindful."
    ),
    DRIFTING(
        label = "Drifting",
        summary = "Rising screen time or frequent check-ins",
        guidance = "Attention is fragmenting across frequent pickups. Try per-app limits on your top distracting apps."
    ),
    DISTRACTED(
        label = "Distracted",
        summary = "High usage & frequent pickup loops",
        guidance = "Phone checks are interrupting your day often. A Mindful Challenge or Focus Pomodoro block can help reset your rhythm."
    ),
    OVERLOADED(
        label = "Overloaded",
        summary = "Heavy screen load over the past 7 days",
        guidance = "Screen time and unlock frequency are both elevated. Consider tightening app limits and taking an evening phone-free hour."
    )
}

data class MindfulBalanceResult(
    val tier: MindfulBalanceTier,
    val score: Int,
    val avgDailyHours: Float,
    val avgDailyPickups: Float,
    val daysEvaluated: Int
)

data class TimelineSession(
    val packageName: String,
    val appName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMillis: Long
)

data class PickupSummary(
    val pickupCount: Int,
    val longestBreakMillis: Long,
    val unlockTimestampsMs: List<Long>
)

data class DailyUsageSnapshot(
    val date: String,
    val screenTimeMillis: Long,
    val pickupCount: Int,
    val longestBreakMillis: Long
)

object MindfulBalanceCalculator {

    /**
     * Computes a 7-day rolling Mindful Balance tier from daily screen hours (60% weight)
     * and daily unlock frequency (40% weight).
     */
    fun computeBalance(
        dailyHours: List<Float>,
        dailyPickups: List<Int>,
        todayHours: Float,
        todayPickups: Int
    ): MindfulBalanceResult {
        val recentHours = dailyHours.takeLast(7)
        val activeHours = recentHours.filter { it > 0f }.ifEmpty {
            listOf(todayHours.coerceAtLeast(0f))
        }
        val avgHours = activeHours.average().toFloat().coerceAtLeast(0f)

        val recentPickups = dailyPickups.takeLast(7)
        val activePickups = recentPickups.filter { it > 0 }.ifEmpty {
            listOf(todayPickups.coerceAtLeast(0))
        }
        val avgPickups = activePickups.average().toFloat().coerceAtLeast(0f)

        val screenStrain = (avgHours / 8f).coerceIn(0f, 1.25f) * 60f
        val pickupStrain = (avgPickups / 120f).coerceIn(0f, 1.25f) * 40f
        val totalStrain = (screenStrain + pickupStrain).coerceIn(0f, 100f)
        val score = (100 - totalStrain.roundToInt()).coerceIn(0, 100)

        val tier = when {
            score >= 80 -> MindfulBalanceTier.GROUNDED
            score >= 65 -> MindfulBalanceTier.MINDFUL
            score >= 48 -> MindfulBalanceTier.BALANCED
            score >= 32 -> MindfulBalanceTier.DRIFTING
            score >= 16 -> MindfulBalanceTier.DISTRACTED
            else -> MindfulBalanceTier.OVERLOADED
        }

        return MindfulBalanceResult(
            tier = tier,
            score = score,
            avgDailyHours = avgHours,
            avgDailyPickups = avgPickups,
            daysEvaluated = activeHours.size.coerceIn(1, 7)
        )
    }
}

internal object TimelineBuilder {

    const val MIN_SESSION_DURATION_MS = 10_000L
    const val MICRO_INTERRUPTION_GAP_MS = 15_000L

    fun buildTimeline(
        events: List<UsageEventRecord>,
        dayStartMs: Long,
        dayEndMs: Long,
        appNameResolver: (String) -> String
    ): List<TimelineSession> {
        if (dayEndMs <= dayStartMs || events.isEmpty()) return emptyList()

        val openApps = mutableMapOf<String, Long>()
        val rawSegments = mutableListOf<TimelineSession>()

        events.sortedBy { it.timeStamp }.forEach { ev ->
            val ts = ev.timeStamp.coerceIn(dayStartMs, dayEndMs)
            when (ev.kind) {
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    if (ev.timeStamp <= dayEndMs && ev.packageName.isNotBlank()) {
                        openApps.putIfAbsent(ev.packageName, ts)
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> {
                    val start = openApps.remove(ev.packageName)
                    if (start != null && ts > start) {
                        val pkg = ev.packageName
                        rawSegments.add(
                            TimelineSession(
                                packageName = pkg,
                                appName = appNameResolver(pkg),
                                startTimeMs = start,
                                endTimeMs = ts,
                                durationMillis = ts - start
                            )
                        )
                    }
                }
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    openApps.forEach { (pkg, start) ->
                        if (ts > start) {
                            rawSegments.add(
                                TimelineSession(
                                    packageName = pkg,
                                    appName = appNameResolver(pkg),
                                    startTimeMs = start,
                                    endTimeMs = ts,
                                    durationMillis = ts - start
                                )
                            )
                        }
                    }
                    openApps.clear()
                }
                UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED,
                UsageEventRecord.Kind.KEYGUARD_UNLOCKED -> Unit
            }
        }

        if (openApps.isNotEmpty()) {
            openApps.forEach { (pkg, start) ->
                if (dayEndMs > start) {
                    rawSegments.add(
                        TimelineSession(
                            packageName = pkg,
                            appName = appNameResolver(pkg),
                            startTimeMs = start,
                            endTimeMs = dayEndMs,
                            durationMillis = dayEndMs - start
                        )
                    )
                }
            }
        }

        // Filter micro-noise (< 10s) first so brief system/launcher blips do not split real sessions
        val meaningful = rawSegments
            .filter { it.durationMillis >= MIN_SESSION_DURATION_MS }
            .sortedWith(compareBy<TimelineSession> { it.startTimeMs }.thenBy { it.endTimeMs })

        if (meaningful.isEmpty()) return emptyList()

        // Merge consecutive same-app sessions separated by < 15s micro-interruptions
        val merged = mutableListOf<TimelineSession>()
        meaningful.forEach { current ->
            val previous = merged.lastOrNull()
            if (previous != null &&
                previous.packageName == current.packageName &&
                (current.startTimeMs - previous.endTimeMs) < MICRO_INTERRUPTION_GAP_MS
            ) {
                val newEnd = maxOf(previous.endTimeMs, current.endTimeMs)
                val combinedDuration = if (current.startTimeMs < previous.endTimeMs) {
                    newEnd - previous.startTimeMs
                } else {
                    minOf(newEnd - previous.startTimeMs, previous.durationMillis + current.durationMillis)
                }
                merged[merged.lastIndex] = previous.copy(
                    endTimeMs = newEnd,
                    durationMillis = combinedDuration
                )
            } else {
                merged.add(current)
            }
        }
        return merged
    }
}

internal object PickupAnalyzer {

    private const val UNLOCK_DEDUP_WINDOW_MS = 5_000L
    private const val SCREEN_FALLBACK_WINDOW_MS = 15_000L

    fun analyzeDay(
        events: List<UsageEventRecord>,
        broadcastUnlocksMs: List<Long>,
        dayStartMs: Long,
        dayEndMs: Long
    ): PickupSummary {
        if (dayEndMs <= dayStartMs) {
            return PickupSummary(0, 0L, emptyList())
        }

        val sortedEvents = events.sortedBy { it.timeStamp }
        val explicitUnlocks = mutableListOf<Long>()
        sortedEvents.forEach { ev ->
            if (ev.kind == UsageEventRecord.Kind.KEYGUARD_UNLOCKED && ev.timeStamp in dayStartMs..dayEndMs) {
                explicitUnlocks.add(ev.timeStamp)
            }
        }
        broadcastUnlocksMs.forEach { ts ->
            if (ts in dayStartMs..dayEndMs) {
                explicitUnlocks.add(ts)
            }
        }

        // Fallback for devices without KEYGUARD_HIDDEN or without screen lock:
        // count screen-on transitions that lead to app activity when no explicit unlock matched nearby.
        val screenOnCandidates = mutableListOf<Long>()
        var screenCurrentlyOff = true
        var pendingScreenOnTs: Long? = null
        sortedEvents.forEach { ev ->
            when (ev.kind) {
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    screenCurrentlyOff = true
                    pendingScreenOnTs = null
                }
                UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED -> {
                    if (screenCurrentlyOff && ev.timeStamp in dayStartMs..dayEndMs) {
                        pendingScreenOnTs = ev.timeStamp
                    }
                    screenCurrentlyOff = false
                }
                UsageEventRecord.Kind.KEYGUARD_UNLOCKED -> {
                    screenCurrentlyOff = false
                    pendingScreenOnTs = null
                }
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    screenCurrentlyOff = false
                    val candidate = pendingScreenOnTs
                    if (candidate != null && ev.timeStamp - candidate <= 120_000L) {
                        screenOnCandidates.add(candidate)
                        pendingScreenOnTs = null
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> Unit
            }
        }

        val combinedUnlocks = explicitUnlocks.toMutableList()
        screenOnCandidates.forEach { candidate ->
            val hasExplicitNearby = explicitUnlocks.any { explicit ->
                kotlin.math.abs(explicit - candidate) <= SCREEN_FALLBACK_WINDOW_MS
            }
            if (!hasExplicitNearby) {
                combinedUnlocks.add(candidate)
            }
        }

        val dedupedUnlocks = mutableListOf<Long>()
        combinedUnlocks.sorted().forEach { ts ->
            val last = dedupedUnlocks.lastOrNull()
            if (last == null || ts - last >= UNLOCK_DEDUP_WINDOW_MS) {
                dedupedUnlocks.add(ts)
            }
        }

        val longestGap = computeLongestPhoneFreeGap(
            sortedEvents = sortedEvents,
            unlockTimestamps = dedupedUnlocks,
            dayStartMs = dayStartMs,
            dayEndMs = dayEndMs
        )

        return PickupSummary(
            pickupCount = dedupedUnlocks.size,
            longestBreakMillis = longestGap,
            unlockTimestampsMs = dedupedUnlocks
        )
    }

    private fun computeLongestPhoneFreeGap(
        sortedEvents: List<UsageEventRecord>,
        unlockTimestamps: List<Long>,
        dayStartMs: Long,
        dayEndMs: Long
    ): Long {
        val hasScreenEvents = sortedEvents.any {
            it.kind == UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED ||
                it.kind == UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED
        }

        if (!hasScreenEvents) {
            return computeGapFromForegroundFallback(sortedEvents, dayStartMs, dayEndMs)
        }

        // Merge UsageEvents with any broadcast unlock instants as wake transitions
        val statePoints = sortedEvents.map { it.timeStamp to it.kind }.toMutableList()
        unlockTimestamps.forEach { ts ->
            statePoints.add(ts to UsageEventRecord.Kind.KEYGUARD_UNLOCKED)
        }
        statePoints.sortBy { it.first }

        var isOff = true
        var offSinceMs = dayStartMs
        var maxGapMs = 0L

        statePoints.forEach { (ts, kind) ->
            when (kind) {
                UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED -> {
                    if (!isOff) {
                        isOff = true
                        offSinceMs = ts
                    }
                }
                UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED,
                UsageEventRecord.Kind.KEYGUARD_UNLOCKED,
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    if (isOff) {
                        if (ts > dayStartMs) {
                            val clampedStart = maxOf(offSinceMs, dayStartMs)
                            val clampedEnd = minOf(ts, dayEndMs)
                            if (clampedEnd > clampedStart) {
                                maxGapMs = maxOf(maxGapMs, clampedEnd - clampedStart)
                            }
                        }
                        isOff = false
                    }
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> Unit
            }
        }

        if (isOff && dayEndMs > maxOf(offSinceMs, dayStartMs)) {
            maxGapMs = maxOf(maxGapMs, dayEndMs - maxOf(offSinceMs, dayStartMs))
        }

        return maxGapMs.coerceAtLeast(0L)
    }

    private fun computeGapFromForegroundFallback(
        sortedEvents: List<UsageEventRecord>,
        dayStartMs: Long,
        dayEndMs: Long
    ): Long {
        val openApps = mutableSetOf<String>()
        var idleSince = dayStartMs
        var maxGap = 0L

        sortedEvents.forEach { ev ->
            val ts = ev.timeStamp.coerceIn(dayStartMs, dayEndMs)
            when (ev.kind) {
                UsageEventRecord.Kind.APP_FOREGROUND -> {
                    if (openApps.isEmpty() && ts > idleSince) {
                        maxGap = maxOf(maxGap, ts - idleSince)
                    }
                    if (ev.packageName.isNotBlank()) openApps.add(ev.packageName)
                }
                UsageEventRecord.Kind.APP_BACKGROUND -> {
                    openApps.remove(ev.packageName)
                    if (openApps.isEmpty()) {
                        idleSince = ts
                    }
                }
                else -> Unit
            }
        }
        if (openApps.isEmpty() && dayEndMs > idleSince) {
            maxGap = maxOf(maxGap, dayEndMs - idleSince)
        }
        return maxGap
    }
}
