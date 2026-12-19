package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupAndExportTest {

    @Test
    fun `json backup round-trips all fields accurately`() {
        val original = BackupPayload(
            schemaVersion = 1,
            exportedAtEpochMs = 1766160000000L,
            dailyGoalHours = 3L,
            appLimits = mapOf("com.social.app" to 30L, "com.video.app" to 45L),
            customHabits = listOf(
                CustomHabit("📖", "Read \"Daily\"", "custom_read_1"),
                CustomHabit("🚶", "Walk", "walk")
            ),
            habitEntries = mapOf(
                "habit_wake_up_2026-12-19" to "done",
                "habit_prayer_Fajr_2026-12-19" to "done",
                "streak_wake_up" to "4|2026-12-19|3|2026-12-18"
            ),
            todos = listOf(
                TodoItem("id_1", "Plan tomorrow", "08:00 AM", isDone = false, requestCode = 12345)
            ),
            moodEntries = listOf(
                MoodEntry("2026-12-19", MoodLevel.CALM, "Deep focus, calm evening")
            ),
            challenges = mapOf(
                "under_3h_3days" to ChallengeState(
                    id = "under_3h_3days",
                    isActive = true,
                    currentStreak = 2,
                    bestStreak = 3,
                    completedCount = 1,
                    lastEvaluatedDate = "2026-12-18",
                    lastPassedDate = "2026-12-18",
                    todayStatus = ChallengeDayStatus.ON_TRACK
                )
            ),
            dailyHistory = listOf(
                DailyUsageSnapshot("2026-12-18", 9_000_000L, 32, 7_200_000L),
                DailyUsageSnapshot("2026-12-19", 7_200_000L, 25, 10_800_000L)
            ),
            settings = AppSettingsState(
                mindfulPauseEnabled = true,
                floatingPillEnabled = true,
                prayerCityName = "Makkah",
                prayerLatitude = 21.3891,
                prayerLongitude = 39.8579,
                prayerMethodName = "UMM_AL_QURA",
                prayerHanafiAsr = false,
                prayerRemindersEnabled = true,
                bedtimeEnabled = true,
                bedtimeStartHour = 23,
                bedtimeStartMinute = 0,
                bedtimeEndHour = 5,
                bedtimeEndMinute = 30
            )
        )

        val json = BackupSerializer.toJson(original)
        assertTrue(json.contains("\"app\": \"SandHour\""))
        val parsed = BackupSerializer.fromJsonValidated(json).getOrThrow()

        // Legacy v1.0 YourHour backup files should also restore cleanly
        val legacyJson = json.replace("\"app\": \"SandHour\"", "\"app\": \"YourHour\"")
        assertEquals(parsed.dailyGoalHours, BackupSerializer.fromJsonValidated(legacyJson).getOrThrow().dailyGoalHours)

        assertEquals(original.schemaVersion, parsed.schemaVersion)
        assertEquals(original.dailyGoalHours, parsed.dailyGoalHours)
        assertEquals(original.appLimits, parsed.appLimits)
        assertEquals(original.customHabits, parsed.customHabits)
        assertEquals(original.habitEntries, parsed.habitEntries)
        assertEquals(original.todos, parsed.todos)
        assertEquals(original.moodEntries, parsed.moodEntries)
        assertEquals(original.challenges, parsed.challenges)
        assertEquals(original.dailyHistory, parsed.dailyHistory)
        assertEquals(original.settings, parsed.settings)
    }

    @Test
    fun `json backup schema validation rejects invalid payloads cleanly`() {
        assertTrue(BackupSerializer.fromJsonValidated("").isFailure)
        assertTrue(BackupSerializer.fromJsonValidated("{not valid json").isFailure)
        assertTrue(
            BackupSerializer.fromJsonValidated(
                """{"app":"OtherApp","schemaVersion":1,"dailyGoalHours":4}"""
            ).isFailure
        )
        assertTrue(
            BackupSerializer.fromJsonValidated(
                """{"app":"SandHour","schemaVersion":99,"dailyGoalHours":4}"""
            ).isFailure
        )
        assertTrue(
            BackupSerializer.fromJsonValidated(
                """{"app":"SandHour","schemaVersion":1,"dailyGoalHours":25}"""
            ).isFailure
        )
        assertTrue(
            BackupSerializer.fromJsonValidated(
                """
                {
                  "app": "SandHour",
                  "schemaVersion": 1,
                  "dailyGoalHours": 4,
                  "appLimits": {},
                  "customHabits": [],
                  "habitEntries": {},
                  "todos": [],
                  "moodEntries": [],
                  "challenges": [],
                  "dailyHistory": [],
                  "settings": { "prayerLatitude": 120.0, "prayerLongitude": 90.0 }
                }
                """.trimIndent()
            ).isFailure
        )
    }

    @Test
    fun `csv exporter builds clean rows with escaped notes and daily habit counts`() {
        val csv = CsvExporter.buildStatsCsv(
            dailyHistory = listOf(
                DailyUsageSnapshot("2026-12-18", 90 * 60_000L, 28, 120 * 60_000L)
            ),
            moodEntries = listOf(
                MoodEntry("2026-12-18", MoodLevel.GOOD, "Focused, \"quiet\" day"),
                MoodEntry("2026-12-19", MoodLevel.CALM, "Morning walk")
            ),
            habitEntries = mapOf(
                "habit_wake_up_2026-12-18" to "done",
                "habit_read_2026-12-18" to "done",
                "habit_prayer_Fajr_2026-12-18" to "done",
                "habit_prayer_Dhuhr_2026-12-18" to "done",
                "habit_prayer_Asr_2026-12-19" to "done"
            )
        )

        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertEquals(
            "date,screen_time_minutes,screen_time_formatted,pickups,longest_break_minutes,mood,mood_note,habits_completed,prayers_completed",
            lines[0]
        )
        assertEquals(
            "2026-12-18,90,1h 30m,28,120,Good,\"Focused, \"\"quiet\"\" day\",2,2",
            lines[1]
        )
        assertEquals(
            "2026-12-19,0,0m,0,0,Calm,Morning walk,0,1",
            lines[2]
        )
    }
}
