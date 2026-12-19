package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HabitAndStoreTest {

    @Test
    fun `applyDone is idempotent on same day and increments consecutively`() {
        val day1 = LocalDate.of(2026, 12, 18)
        val day2 = LocalDate.of(2026, 12, 19)
        val day4 = LocalDate.of(2026, 12, 21)

        val first = HabitStreakLogic.applyDone(null, day1)
        assertEquals(1, first.count)
        assertEquals("2026-12-18", first.lastDate)

        // Rapid double-tap on the same day must not increment again
        val encodedFirst = HabitStreakLogic.encode(first)
        val duplicateTap = HabitStreakLogic.applyDone(encodedFirst, day1)
        assertEquals(1, duplicateTap.count)

        // Next consecutive day increments to 2 and stores previous snapshot
        val second = HabitStreakLogic.applyDone(encodedFirst, day2)
        assertEquals(2, second.count)
        assertEquals("2026-12-19", second.lastDate)
        assertEquals(1, second.prevCount)
        assertEquals("2026-12-18", second.prevDate)

        // Reverting on day2 restores count=1 on day1
        val reverted = HabitStreakLogic.revertDone(HabitStreakLogic.encode(second), day2)
        assertEquals(1, reverted.count)
        assertEquals("2026-12-18", reverted.lastDate)

        // Gap of 2+ days resets active streak to 0 and next done starts at 1
        assertEquals(0, HabitStreakLogic.activeStreakForDate(HabitStreakLogic.encode(second), day4))
        val restarted = HabitStreakLogic.applyDone(HabitStreakLogic.encode(second), day4)
        assertEquals(1, restarted.count)
    }

    @Test
    fun `custom habit JSON serialization preserves delimiters and empty lists`() {
        val tricky = listOf(
            CustomHabit("📚", "Read | Write\nNotes \"Daily\"", "custom_read_1"),
            CustomHabit("🏃", "Run 5km", "custom_run_2")
        )
        val json = CustomHabitStore.serialize(tricky)
        val parsed = CustomHabitStore.deserialize(json)
        assertEquals(tricky, parsed)

        val emptyJson = CustomHabitStore.serialize(emptyList())
        assertEquals("[]", emptyJson)
        assertEquals(emptyList<CustomHabit>(), CustomHabitStore.deserialize(emptyJson))
    }

    @Test
    fun `legacy pipe delimited habits migrate cleanly`() {
        val legacy = "🚶|Walk|walk\n📖|Read|read"
        val migrated = CustomHabitStore.deserializeLegacy(legacy)
        assertEquals(2, migrated.size)
        assertEquals(CustomHabit("🚶", "Walk", "walk"), migrated[0])
        assertEquals(CustomHabit("📖", "Read", "read"), migrated[1])
    }
}
