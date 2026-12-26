package com.example.yourhour

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.habitDataStore by preferencesDataStore(name = "habits")

internal data class StreakRecord(
    val count: Int,
    val lastDate: String,
    val prevCount: Int = 0,
    val prevDate: String = ""
)

internal object HabitStreakLogic {

    fun encode(record: StreakRecord): String {
        return "${record.count}|${record.lastDate}|${record.prevCount}|${record.prevDate}"
    }

    fun decode(raw: String?): StreakRecord {
        if (raw.isNullOrBlank()) return StreakRecord(0, "")
        val parts = raw.split("|")
        return StreakRecord(
            count = parts.getOrNull(0)?.toIntOrNull() ?: 0,
            lastDate = parts.getOrNull(1).orEmpty(),
            prevCount = parts.getOrNull(2)?.toIntOrNull() ?: 0,
            prevDate = parts.getOrNull(3).orEmpty()
        )
    }

    fun activeStreakForDate(raw: String?, today: LocalDate): Int {
        val record = decode(raw)
        val todayStr = today.toString()
        val yesterdayStr = today.minusDays(1).toString()
        return if (record.lastDate == todayStr || record.lastDate == yesterdayStr) {
            record.count.coerceAtLeast(0)
        } else {
            0
        }
    }

    /**
     * Marks a habit done for [today]. Idempotent on the same day so rapid double-taps
     * cannot inflate a streak more than once per calendar day.
     */
    fun applyDone(raw: String?, today: LocalDate): StreakRecord {
        val current = decode(raw)
        val todayStr = today.toString()
        if (current.lastDate == todayStr) {
            return current
        }
        val yesterdayStr = today.minusDays(1).toString()
        val nextCount = if (current.lastDate == yesterdayStr) {
            current.count.coerceAtLeast(0) + 1
        } else {
            1
        }
        return StreakRecord(
            count = nextCount,
            lastDate = todayStr,
            prevCount = current.count.coerceAtLeast(0),
            prevDate = current.lastDate
        )
    }

    /**
     * True only for completion entries of exactly [habitKey]. A plain prefix check would also match
     * longer keys: "read" would hit "read_quran", and "prayer" would hit every "prayer_Fajr" entry.
     */
    fun isDoneEntryOf(entryName: String, habitKey: String): Boolean {
        val prefix = "habit_${habitKey}_"
        return entryName.startsWith(prefix) && DATE_REGEX.matches(entryName.removePrefix(prefix))
    }

    private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")

    /**
     * Reverts today's completion back to the prior streak snapshot if unchecked on the same day.
     */
    fun revertDone(raw: String?, today: LocalDate): StreakRecord {
        val current = decode(raw)
        val todayStr = today.toString()
        if (current.lastDate != todayStr) {
            return current
        }
        return StreakRecord(
            count = current.prevCount.coerceAtLeast(0),
            lastDate = current.prevDate,
            prevCount = 0,
            prevDate = ""
        )
    }
}

class HabitManager(private val context: Context) {

    fun getHabitFlow(habitName: String, date: LocalDate = LocalDate.now()): Flow<Boolean> {
        val key = habitDoneKey(habitName, date)
        return context.habitDataStore.data.map { preferences ->
            preferences[key] == "done"
        }
    }

    fun getDoneStatesFlow(habitKeys: List<String>, date: LocalDate = LocalDate.now()): Flow<Map<String, Boolean>> {
        val dateStr = date.toString()
        return context.habitDataStore.data.map { preferences ->
            habitKeys.associateWith { habitKey ->
                preferences[stringPreferencesKey("habit_${habitKey}_$dateStr")] == "done"
            }
        }
    }

    fun getStreaksFlow(habitKeys: List<String>, date: LocalDate = LocalDate.now()): Flow<Map<String, Int>> {
        return context.habitDataStore.data.map { preferences ->
            habitKeys.associateWith { habitKey ->
                HabitStreakLogic.activeStreakForDate(
                    preferences[streakKey(habitKey)],
                    date
                )
            }
        }
    }

    fun getStreakFlow(habitName: String, date: LocalDate = LocalDate.now()): Flow<Int> {
        val key = streakKey(habitName)
        return context.habitDataStore.data.map { preferences ->
            HabitStreakLogic.activeStreakForDate(preferences[key], date)
        }
    }

    suspend fun toggleHabitWithStreak(habitName: String, done: Boolean, date: LocalDate = LocalDate.now()) {
        val doneKey = habitDoneKey(habitName, date)
        val sKey = streakKey(habitName)
        context.habitDataStore.edit { preferences ->
            val currentStreakRaw = preferences[sKey]
            if (done) {
                preferences[doneKey] = "done"
                val next = HabitStreakLogic.applyDone(currentStreakRaw, date)
                preferences[sKey] = HabitStreakLogic.encode(next)
            } else {
                preferences.remove(doneKey)
                val reverted = HabitStreakLogic.revertDone(currentStreakRaw, date)
                if (reverted.count <= 0 && reverted.lastDate.isBlank()) {
                    preferences.remove(sKey)
                } else {
                    preferences[sKey] = HabitStreakLogic.encode(reverted)
                }
            }
        }
    }

    suspend fun togglePrayer(prayerName: String, done: Boolean, date: LocalDate = LocalDate.now()) {
        val doneKey = habitDoneKey("prayer_$prayerName", date)
        context.habitDataStore.edit { preferences ->
            if (done) preferences[doneKey] = "done" else preferences.remove(doneKey)
        }
    }

    suspend fun deleteHabitData(habitName: String) {
        val sKey = streakKey(habitName)
        context.habitDataStore.edit { preferences ->
            val keysToRemove = mutableListOf<Preferences.Key<*>>()
            preferences.asMap().keys.forEach { key ->
                if (key == sKey || HabitStreakLogic.isDoneEntryOf(key.name, habitName)) {
                    keysToRemove.add(key)
                }
            }
            keysToRemove.forEach { preferences.remove(it) }
        }
    }

    suspend fun exportAllEntries(): Map<String, String> {
        val prefs = context.habitDataStore.data.first()
        return buildMap {
            prefs.asMap().forEach { (key, value) ->
                if (value is String) {
                    put(key.name, value)
                }
            }
        }
    }

    suspend fun replaceAllEntries(entries: Map<String, String>) {
        context.habitDataStore.edit { preferences ->
            preferences.clear()
            entries.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    preferences[stringPreferencesKey(k)] = v
                }
            }
        }
    }

    private fun habitDoneKey(habitName: String, date: LocalDate) =
        stringPreferencesKey("habit_${habitName}_$date")

    private fun streakKey(habitName: String) =
        stringPreferencesKey("streak_$habitName")
}
