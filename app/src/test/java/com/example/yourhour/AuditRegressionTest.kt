package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

private const val HOUR = 3_600_000L

class UsageAggregationTest {

    private fun fg(pkg: String, at: Long) = UsageEventRecord(pkg, at, UsageEventRecord.Kind.APP_FOREGROUND)
    private fun bg(pkg: String, at: Long) = UsageEventRecord(pkg, at, UsageEventRecord.Kind.APP_BACKGROUND)

    @Test
    fun `app durations are split per app and clipped to the window`() {
        val events = listOf(
            // Open since before midnight: only the part inside the window counts
            fg("app.a", 5_000L), bg("app.a", 15_000L),
            fg("app.b", 20_000L), bg("app.b", 26_000L),
            // Entirely before the window
            fg("app.c", 1_000L), bg("app.c", 4_000L)
        )
        val result = UsageStatsCalculator.computeAppDurations(events, windowStartMs = 10_000L, windowEndMs = 50_000L)
        assertEquals(mapOf("app.a" to 5_000L, "app.b" to 6_000L), result)
    }

    @Test
    fun `a session still open at the end of the window is counted`() {
        val result = UsageStatsCalculator.computeAppDurations(listOf(fg("app.a", 30_000L)), 10_000L, 50_000L)
        assertEquals(20_000L, result["app.a"])
    }

    @Test
    fun `yearly buckets are prorated by overlap instead of counted whole or dropped`() {
        // Bucket covers 0..100, the requested range is 75..100
        val bucket = BucketUsageEntry("app.a", 0L, 100L, 100L, 1_000L)
        assertEquals(250L, UsageStatsCalculator.prorateBucketTotal(listOf(bucket), 75L, 100L))
        // The same bucket reported twice must not be added up
        assertEquals(250L, UsageStatsCalculator.prorateBucketTotal(listOf(bucket, bucket), 75L, 100L))
    }

    @Test
    fun `past days never drop below the saved total while today is taken as measured`() {
        val today = LocalDate.of(2026, 12, 26)
        val history = mapOf(
            "2026-12-26" to DailyUsageSnapshot("2026-12-26", 9 * HOUR, 0, 0L),
            "2026-12-25" to DailyUsageSnapshot("2026-12-25", 3 * HOUR, 0, 0L),
            "2026-12-24" to DailyUsageSnapshot("2026-12-24", 2 * HOUR, 0, 0L)
        )
        val result = UsageStatsCalculator.backfillFromHistory(listOf(HOUR, 0L, 5 * HOUR, 0L), history, today)
        assertEquals(listOf(HOUR, 3 * HOUR, 5 * HOUR, 0L), result)
    }

    @Test
    fun `usage points run oldest to newest with matching weekday labels`() {
        val saturday = LocalDate.of(2026, 12, 26)
        val points = UsageStatsCalculator.toUsagePoints(listOf(HOUR, 2 * HOUR, 3 * HOUR), saturday, 0, 3)
        assertEquals(listOf("Thu", "Fri", "Sat"), points.map { it.label })
        assertEquals(listOf(3f, 2f, 1f), points.map { it.hours })
    }

    @Test
    fun `average ignores days without data`() {
        assertEquals(3f, TimeMath.averageRecordedHours(listOf(0f, 2f, 4f, 0f)), 0.001f)
        assertEquals(0f, TimeMath.averageRecordedHours(listOf(0f, 0f)), 0.001f)
    }
}

class GoalAlertThresholdTest {

    @Test
    fun `reaching 100 percent does not send the lower alerts afterwards`() {
        assertEquals(100, ServiceAlertFormatter.nextGoalThreshold(5 * HOUR, 4L, highestSent = 0))
        assertNull(ServiceAlertFormatter.nextGoalThreshold(5 * HOUR, 4L, highestSent = 100))
    }

    @Test
    fun `alerts step up in order and never fire early`() {
        assertNull(ServiceAlertFormatter.nextGoalThreshold(2 * HOUR - 1L, 4L, highestSent = 0))
        assertEquals(50, ServiceAlertFormatter.nextGoalThreshold(2 * HOUR, 4L, highestSent = 0))
        assertNull(ServiceAlertFormatter.nextGoalThreshold(3 * HOUR, 4L, highestSent = 50))
        assertEquals(80, ServiceAlertFormatter.nextGoalThreshold(4 * HOUR - 60_000L, 4L, highestSent = 50))
        assertNull(ServiceAlertFormatter.nextGoalThreshold(9 * HOUR, 0L, highestSent = 0))
    }
}

class BedtimeNightTest {

    private fun night(now: LocalDateTime) = BedtimeLogic.windowStartDate(now, 23, 0, 6, 0)

    @Test
    fun `an overnight window keeps one identity across midnight`() {
        val expected = LocalDate.of(2026, 12, 26)
        assertEquals(expected, night(LocalDateTime.of(2026, 12, 26, 23, 5)))
        assertEquals(expected, night(LocalDateTime.of(2026, 12, 27, 0, 1)))
        assertNull(night(LocalDateTime.of(2026, 12, 27, 6, 0)))
    }

    @Test
    fun `planning after midnight targets the coming morning`() {
        fun planned(now: LocalDateTime, startHour: Int = 23) =
            BedtimeLogic.planningDate(now, true, startHour, 0, 6, 0)

        val morning = LocalDate.of(2026, 12, 27)
        assertEquals(morning, planned(LocalDateTime.of(2026, 12, 26, 23, 30)))
        assertEquals(morning, planned(LocalDateTime.of(2026, 12, 27, 0, 30)))
        // A window that itself begins after midnight
        assertEquals(morning, planned(LocalDateTime.of(2026, 12, 27, 1, 30), startHour = 1))
        // Daytime planning means the next calendar day
        assertEquals(morning, planned(LocalDateTime.of(2026, 12, 26, 7, 0)))
        assertEquals(
            morning,
            BedtimeLogic.planningDate(LocalDateTime.of(2026, 12, 26, 23, 30), false, 23, 0, 6, 0)
        )
    }
}

class ChallengeEvaluationTest {

    private val today = LocalDate.of(2026, 12, 26)
    private val under3h = PresetChallenges.all.first { it.ruleType == ChallengeRuleType.UNDER_3H_DAILY_DIET }

    private fun day(daysAgo: Long, hours: Long) =
        DailyUsageSnapshot(today.minusDays(daysAgo).toString(), hours * HOUR, 10, 0L)

    private fun evaluate(state: ChallengeState, days: List<DailyUsageSnapshot>, todayMillis: Long = HOUR) =
        ChallengeLogic.evaluate(state, under3h, today, 12, todayMillis, 5, 0L, days)

    @Test
    fun `joining gives no credit for days before the join date`() {
        val joined = ChallengeLogic.join(ChallengeState(id = under3h.id), today)
        val result = evaluate(joined, listOf(day(2, 1), day(1, 1)))
        assertEquals(0, result.currentStreak)
        assertEquals(ChallengeDayStatus.ON_TRACK, result.todayStatus)
    }

    @Test
    fun `days on which the app was not opened are still scored once`() {
        val joined = ChallengeLogic.join(ChallengeState(id = under3h.id), today.minusDays(3))
        val days = listOf(day(3, 1), day(2, 2), day(1, 1))
        val first = evaluate(joined, days)
        assertEquals(3, first.currentStreak)
        assertEquals(1, first.completedCount)
        assertEquals(first, evaluate(first, days))
    }

    @Test
    fun `a day over the limit resets the streak`() {
        val joined = ChallengeLogic.join(ChallengeState(id = under3h.id), today.minusDays(3))
        val result = evaluate(joined, listOf(day(3, 1), day(2, 5), day(1, 1)))
        assertEquals(1, result.currentStreak)
        assertEquals(ChallengeDayStatus.MISSED_TODAY, evaluate(result, emptyList(), 4 * HOUR).todayStatus)
    }
}

class FocusPhaseTest {

    @Test
    fun `completing work counts the session and every fourth break is long`() {
        val first = FocusLogic.afterCompletion(FocusSnapshot(isRunning = true, endAtEpochMs = 5L))
        assertEquals(1, first.sessionCount)
        assertEquals(FocusUiState.SHORT_BREAK_SECONDS, first.remainingSeconds)
        assertFalse(first.isRunning)
        assertEquals(0L, first.endAtEpochMs)

        val fourth = FocusLogic.afterCompletion(FocusSnapshot(sessionCount = 3))
        assertEquals(4, fourth.sessionCount)
        assertEquals(FocusUiState.LONG_BREAK_SECONDS, fourth.totalSeconds)
        assertTrue(FocusLogic.afterCompletion(fourth).isWorkSession)
    }

    @Test
    fun `skipping work does not count a session`() {
        val skipped = FocusLogic.afterSkip(FocusSnapshot(sessionCount = 0))
        assertEquals(0, skipped.sessionCount)
        assertEquals(FocusUiState.SHORT_BREAK_SECONDS, skipped.totalSeconds)
    }

    @Test
    fun `remaining seconds round up and stop at zero`() {
        assertEquals(1, FocusLogic.remainingSeconds(1_001L, 1_000L))
        assertEquals(0, FocusLogic.remainingSeconds(1_000L, 1_000L))
        assertEquals(0, FocusLogic.remainingSeconds(1_000L, 90_000L))
    }
}

class ReminderRearmTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(day: Int, hour: Int, zone: String = "UTC") =
        LocalDateTime.of(2026, 12, day, hour, 0).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()

    private fun todo(reminderAt: Long, done: Boolean = false) =
        TodoItem("id", "Task", "08:00 AM", isDone = done, requestCode = 7, reminderAtMillis = reminderAt)

    private fun next(todo: TodoItem, reason: ReminderRefresh, now: Long, tz: TimeZone = utc) =
        ReminderScheduler.nextTriggerFor(todo, reason, now, tz)

    @Test
    fun `a delivered or completed reminder does not ring again after a reboot`() {
        assertNull(next(todo(TodoItem.REMINDER_DELIVERED), ReminderRefresh.REBOOT, at(26, 9)))
        assertNull(next(todo(at(27, 8), done = true), ReminderRefresh.REBOOT, at(26, 9)))
    }

    @Test
    fun `a pending reminder keeps its date and one missed while off rings at once`() {
        assertEquals(at(28, 8), next(todo(at(28, 8)), ReminderRefresh.REBOOT, at(26, 9)))
        assertEquals(at(25, 8), next(todo(at(25, 8)), ReminderRefresh.REBOOT, at(26, 9)))
    }

    @Test
    fun `reminders from older versions are armed after a reboot only`() {
        assertEquals(at(27, 8), next(todo(0L), ReminderRefresh.REBOOT, at(26, 9)))
        assertNull(next(todo(0L), ReminderRefresh.ALARMS_KEPT, at(26, 9)))
    }

    @Test
    fun `a time zone change keeps the clock time and the day`() {
        val dhaka = "Asia/Dhaka"
        val planned = todo(at(28, 8, dhaka))
        val london = TimeZone.getTimeZone("Europe/London")
        assertEquals(
            at(28, 8, "Europe/London"),
            next(planned, ReminderRefresh.TIME_ZONE_CHANGED, at(26, 9), london)
        )
    }

    @Test
    fun `restoring an old backup does not ring past reminders immediately`() {
        assertEquals(at(27, 8), next(todo(at(20, 8)), ReminderRefresh.BACKUP_RESTORED, at(26, 9)))
        assertEquals(at(28, 8), next(todo(at(28, 8)), ReminderRefresh.BACKUP_RESTORED, at(26, 9)))
    }

    @Test
    fun `out of range display times are rejected`() {
        assertNull(ReminderScheduler.parseDisplayTime("13:00 AM"))
        assertNull(ReminderScheduler.parseDisplayTime("00:30 PM"))
        assertNull(ReminderScheduler.parseDisplayTime("08:75 AM"))
    }
}

class HabitKeyAndExportTest {

    @Test
    fun `deleting a habit matches only its own entries`() {
        assertTrue(HabitStreakLogic.isDoneEntryOf("habit_read_2026-12-26", "read"))
        assertFalse(HabitStreakLogic.isDoneEntryOf("habit_read_quran_2026-12-26", "read"))
        assertFalse(HabitStreakLogic.isDoneEntryOf("habit_prayer_Fajr_2026-12-26", "prayer"))
    }

    @Test
    fun `csv counts the prayer check-in habit as a habit`() {
        val csv = CsvExporter.buildStatsCsv(
            dailyHistory = emptyList(),
            moodEntries = emptyList(),
            habitEntries = mapOf(
                "habit_prayer_2026-12-26" to "done",
                "habit_prayer_Fajr_2026-12-26" to "done",
                "habit_prayer_Isha_2026-12-26" to "done"
            )
        )
        assertTrue(csv, csv.lines()[1].endsWith(",1,2"))
    }

    @Test
    fun `restore drops repeated ids and keeps reminder times`() {
        val todo = TodoItem("same", "First", "08:00 AM", requestCode = 9, reminderAtMillis = 123L)
        val payload = BackupPayload(
            dailyGoalHours = 4L,
            appLimits = emptyMap(),
            customHabits = listOf(CustomHabit("📖", "Read", "read"), CustomHabit("📖", "Read again", "read")),
            habitEntries = emptyMap(),
            todos = listOf(todo, todo.copy(title = "Second")),
            moodEntries = emptyList(),
            challenges = emptyMap(),
            dailyHistory = emptyList(),
            settings = AppSettingsState()
        )
        val restored = BackupSerializer.fromJsonValidated(BackupSerializer.toJson(payload)).getOrThrow()
        assertEquals(listOf(todo), restored.todos)
        assertEquals(listOf("read"), restored.customHabits.map { it.key })
    }
}

class OverlaySessionTest {

    @Test
    fun `a brief gap inside one app does not restart the session clock`() {
        assertTrue(OverlayDecisionLogic.isSameSession("app.a", "app.a", lastSeenMs = 1_000L, nowMs = 3_000L))
        assertFalse(OverlayDecisionLogic.isSameSession("app.a", "app.a", lastSeenMs = 1_000L, nowMs = 60_000L))
        assertFalse(OverlayDecisionLogic.isSameSession("app.b", "app.a", lastSeenMs = 1_000L, nowMs = 2_000L))
        assertFalse(OverlayDecisionLogic.isSameSession(null, null, lastSeenMs = 1_000L, nowMs = 2_000L))
    }
}
