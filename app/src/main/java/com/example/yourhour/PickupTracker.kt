package com.example.yourhour

import android.content.Context
import java.time.LocalDate

/**
 * Lightweight local store for real-time ACTION_USER_PRESENT unlock timestamps for the current day.
 */
object PickupTracker {

    private const val PREF_NAME = "pickup_tracker_prefs"
    private const val KEY_DATE = "unlock_date"
    private const val KEY_TIMESTAMPS = "unlock_timestamps"

    @Synchronized
    fun recordUnlock(context: Context, timestampMs: Long = System.currentTimeMillis(), date: LocalDate = LocalDate.now()) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val todayStr = date.toString()
        val savedDate = prefs.getString(KEY_DATE, null)
        val existing = if (savedDate == todayStr) {
            parseTimestamps(prefs.getString(KEY_TIMESTAMPS, null))
        } else {
            emptyList()
        }
        val last = existing.lastOrNull()
        // The lower bound keeps counting if the clock is moved back
        if (last != null && timestampMs - last in 0L until 2_000L) {
            return
        }
        val updated = (existing + timestampMs).takeLast(2000)
        prefs.edit()
            .putString(KEY_DATE, todayStr)
            .putString(KEY_TIMESTAMPS, updated.joinToString(","))
            .apply()
    }

    @Synchronized
    fun getUnlocksForDate(context: Context, date: LocalDate = LocalDate.now()): List<Long> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_DATE, null)
        if (savedDate != date.toString()) return emptyList()
        return parseTimestamps(prefs.getString(KEY_TIMESTAMPS, null))
    }

    @Synchronized
    fun resetForDate(context: Context, date: LocalDate = LocalDate.now()) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val todayStr = date.toString()
        if (prefs.getString(KEY_DATE, null) != todayStr) {
            prefs.edit()
                .putString(KEY_DATE, todayStr)
                .putString(KEY_TIMESTAMPS, "")
                .apply()
        }
    }

    internal fun parseTimestamps(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }
    }
}
