package com.example.yourhour

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dailyHistoryDataStore by preferencesDataStore(name = "daily_history")

class DailyHistoryStore(private val context: Context) {

    private val historyKey = stringPreferencesKey("history_json")

    val historyFlow: Flow<Map<String, DailyUsageSnapshot>> = context.dailyHistoryDataStore.data.map { prefs ->
        decodeHistory(prefs[historyKey])
    }

    suspend fun getHistorySnapshot(): Map<String, DailyUsageSnapshot> = historyFlow.first()

    suspend fun upsertDays(snapshots: List<DailyUsageSnapshot>) {
        if (snapshots.isEmpty()) return
        context.dailyHistoryDataStore.edit { prefs ->
            val current = decodeHistory(prefs[historyKey]).toMutableMap()
            snapshots.forEach { snap ->
                val existing = current[snap.date]
                val mergedPickups = maxOf(existing?.pickupCount ?: 0, snap.pickupCount)
                val mergedBreak = maxOf(existing?.longestBreakMillis ?: 0L, snap.longestBreakMillis)
                val mergedScreen = if (snap.screenTimeMillis > 0L) snap.screenTimeMillis else (existing?.screenTimeMillis ?: 0L)
                current[snap.date] = DailyUsageSnapshot(
                    date = snap.date,
                    screenTimeMillis = mergedScreen,
                    pickupCount = mergedPickups,
                    longestBreakMillis = mergedBreak
                )
            }
            // Keep up to 180 most recent days to stay compact and offline-fast
            val trimmed = current.values
                .sortedBy { it.date }
                .takeLast(180)
            prefs[historyKey] = encodeHistory(trimmed)
        }
    }

    suspend fun replaceAll(snapshots: List<DailyUsageSnapshot>) {
        context.dailyHistoryDataStore.edit { prefs ->
            val trimmed = snapshots
                .distinctBy { it.date }
                .sortedBy { it.date }
                .takeLast(180)
            prefs[historyKey] = encodeHistory(trimmed)
        }
    }

    companion object {
        fun encodeHistory(items: List<DailyUsageSnapshot>): String {
            val array = JSONArray()
            items.forEach { snap ->
                array.put(
                    JSONObject().apply {
                        put("date", snap.date)
                        put("screenTimeMillis", snap.screenTimeMillis)
                        put("pickupCount", snap.pickupCount)
                        put("longestBreakMillis", snap.longestBreakMillis)
                    }
                )
            }
            return array.toString()
        }

        fun decodeHistory(raw: String?): Map<String, DailyUsageSnapshot> {
            if (raw.isNullOrBlank()) return emptyMap()
            return try {
                val array = JSONArray(raw)
                buildMap {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val date = obj.optString("date", "").trim()
                        if (date.isBlank()) continue
                        put(
                            date,
                            DailyUsageSnapshot(
                                date = date,
                                screenTimeMillis = obj.optLong("screenTimeMillis", 0L).coerceAtLeast(0L),
                                pickupCount = obj.optInt("pickupCount", 0).coerceAtLeast(0),
                                longestBreakMillis = obj.optLong("longestBreakMillis", 0L).coerceAtLeast(0L)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyMap()
            }
        }
    }
}
