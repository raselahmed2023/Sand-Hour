package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MindfulInsightsTest {

    @Test
    fun `mindful balance computes all six tiers accurately`() {
        val grounded = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(1.2f, 1.4f, 1.5f),
            dailyPickups = listOf(12, 16, 15),
            todayHours = 1.5f,
            todayPickups = 15
        )
        assertEquals(MindfulBalanceTier.GROUNDED, grounded.tier)
        assertTrue(grounded.score >= 80)

        val mindful = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(2.5f, 2.7f),
            dailyPickups = listOf(34, 36),
            todayHours = 2.5f,
            todayPickups = 35
        )
        assertEquals(MindfulBalanceTier.MINDFUL, mindful.tier)

        val balanced = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(4.0f, 4.0f),
            dailyPickups = listOf(50, 50),
            todayHours = 4.0f,
            todayPickups = 50
        )
        assertEquals(MindfulBalanceTier.BALANCED, balanced.tier)

        val drifting = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(5.5f),
            dailyPickups = listOf(75),
            todayHours = 5.5f,
            todayPickups = 75
        )
        assertEquals(MindfulBalanceTier.DRIFTING, drifting.tier)

        val distracted = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(6.8f),
            dailyPickups = listOf(92),
            todayHours = 6.8f,
            todayPickups = 92
        )
        assertEquals(MindfulBalanceTier.DISTRACTED, distracted.tier)

        val overloaded = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(8.5f),
            dailyPickups = listOf(125),
            todayHours = 8.5f,
            todayPickups = 125
        )
        assertEquals(MindfulBalanceTier.OVERLOADED, overloaded.tier)
    }

    @Test
    fun `mindful balance ignores empty zero days when user only has partial week history`() {
        val result = MindfulBalanceCalculator.computeBalance(
            dailyHours = listOf(0f, 0f, 0f, 0f, 0f, 0f, 4.0f),
            dailyPickups = listOf(0, 0, 0, 0, 0, 0, 50),
            todayHours = 4.0f,
            todayPickups = 50
        )
        assertEquals(1, result.daysEvaluated)
        assertEquals(4.0f, result.avgDailyHours, 0.01f)
        assertEquals(50f, result.avgDailyPickups, 0.01f)
        assertEquals(MindfulBalanceTier.BALANCED, result.tier)
    }

    @Test
    fun `timeline filters noise under 10s and merges micro-interruptions under 15s`() {
        val dayStart = 0L
        val dayEnd = 400_000L
        val events = listOf(
            // App A: 10s..110s (100s)
            UsageEventRecord("com.app.a", 10_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("com.app.a", 110_000L, UsageEventRecord.Kind.APP_BACKGROUND),
            // Micro-noise SystemUI: 110s..116s (6s -> filtered < 10s)
            UsageEventRecord("com.android.systemui", 110_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("com.android.systemui", 116_000L, UsageEventRecord.Kind.APP_BACKGROUND),
            // App A resumes: 116s..250s (134s), gap from 110s is 6s < 15s -> merges with first App A!
            UsageEventRecord("com.app.a", 116_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("com.app.a", 250_000L, UsageEventRecord.Kind.APP_BACKGROUND),
            // Gap of 40s, then App B: 290s..320s (30s)
            UsageEventRecord("com.app.b", 290_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("", 320_000L, UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED)
        )

        val sessions = TimelineBuilder.buildTimeline(events, dayStart, dayEnd) { pkg ->
            pkg.substringAfterLast('.')
        }

        assertEquals(2, sessions.size)
        assertEquals("com.app.a", sessions[0].packageName)
        assertEquals(10_000L, sessions[0].startTimeMs)
        assertEquals(250_000L, sessions[0].endTimeMs)
        assertEquals(234_000L, sessions[0].durationMillis)

        assertEquals("com.app.b", sessions[1].packageName)
        assertEquals(290_000L, sessions[1].startTimeMs)
        assertEquals(320_000L, sessions[1].endTimeMs)
        assertEquals(30_000L, sessions[1].durationMillis)
    }

    @Test
    fun `pickup analyzer deduplicates unlock sources and finds longest phone-free gap`() {
        val dayStart = 0L
        val dayEnd = 10_000_000L // ~2.77h
        val events = listOf(
            // Screen turns on at 1,000,000 (1,000s gap from midnight)
            UsageEventRecord("", 1_000_000L, UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED),
            UsageEventRecord("", 1_001_000L, UsageEventRecord.Kind.KEYGUARD_UNLOCKED),
            UsageEventRecord("com.app.a", 1_002_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("", 1_300_000L, UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED),
            // Longest gap: 1,300,000 to 6,300,000 = 5,000,000ms
            UsageEventRecord("", 6_300_000L, UsageEventRecord.Kind.SCREEN_ON_OR_UNLOCKED),
            UsageEventRecord("", 6_301_500L, UsageEventRecord.Kind.KEYGUARD_UNLOCKED),
            UsageEventRecord("com.app.b", 6_302_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("", 7_000_000L, UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED)
        )
        // Broadcast ACTION_USER_PRESENT fired right alongside KEYGUARD_HIDDEN -> should dedup!
        val broadcastUnlocks = listOf(1_001_200L, 6_301_700L)

        val summary = PickupAnalyzer.analyzeDay(events, broadcastUnlocks, dayStart, dayEnd)
        assertEquals(2, summary.pickupCount)
        assertEquals(5_000_000L, summary.longestBreakMillis)
    }

    @Test
    fun `challenge logic tracks streaks, completion count, and resets on miss`() {
        val day1 = LocalDate.of(2026, 12, 17)
        val day2 = LocalDate.of(2026, 12, 18)
        val day3 = LocalDate.of(2026, 12, 19)
        val day4 = LocalDate.of(2026, 12, 20)

        var state = ChallengeState(id = "under_3h_3days", isActive = true)
        state = ChallengeLogic.recordDayPassed(state, day1, targetDays = 3)
        assertEquals(1, state.currentStreak)
        assertEquals(0, state.completedCount)

        // Idempotent same day
        state = ChallengeLogic.recordDayPassed(state, day1, targetDays = 3)
        assertEquals(1, state.currentStreak)

        state = ChallengeLogic.recordDayPassed(state, day2, targetDays = 3)
        assertEquals(2, state.currentStreak)

        state = ChallengeLogic.recordDayPassed(state, day3, targetDays = 3)
        assertEquals(3, state.currentStreak)
        assertEquals(1, state.completedCount)

        state = ChallengeLogic.recordDayMissed(state, day4)
        assertEquals(0, state.currentStreak)
        assertEquals(3, state.bestStreak)
        assertEquals(ChallengeDayStatus.MISSED_TODAY, state.todayStatus)
    }
}
