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
import java.time.LocalDate

enum class MoodLevel(
    val emoji: String,
    val label: String,
    val valence: Int
) {
    CALM("😌", "Calm", 5),
    GOOD("🙂", "Good", 4),
    STEADY("😐", "Steady", 3),
    RESTLESS("😕", "Restless", 2),
    DRAINED("😮‍💨", "Drained", 1);

    companion object {
        fun fromName(raw: String?): MoodLevel? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

data class MoodEntry(
    val date: String,
    val mood: MoodLevel,
    val note: String = ""
)

data class MoodInsightResult(
    val pairedDaysCount: Int,
    val hasEnoughData: Boolean,
    val calmGoodAvgMillis: Long?,
    val calmGoodDays: Int,
    val drainedRestlessAvgMillis: Long?,
    val drainedRestlessDays: Int,
    val steadyAvgMillis: Long?,
    val summaryText: String
)

internal object MoodInsightCalculator {

    const val MIN_DAYS_FOR_INSIGHT = 3

    fun computeInsight(
        entries: List<MoodEntry>,
        historyByDate: Map<String, DailyUsageSnapshot>
    ): MoodInsightResult {
        val paired = entries.mapNotNull { entry ->
            val snapshot = historyByDate[entry.date]
            if (snapshot != null && snapshot.screenTimeMillis > 0L) {
                entry to snapshot.screenTimeMillis
            } else {
                null
            }
        }

        val count = paired.size
        if (count < MIN_DAYS_FOR_INSIGHT) {
            val remaining = MIN_DAYS_FOR_INSIGHT - count
            return MoodInsightResult(
                pairedDaysCount = count,
                hasEnoughData = false,
                calmGoodAvgMillis = null,
                calmGoodDays = 0,
                drainedRestlessAvgMillis = null,
                drainedRestlessDays = 0,
                steadyAvgMillis = null,
                summaryText = "Check in for $remaining more day${if (remaining == 1) "" else "s"} to unlock your mood & screen-time insight."
            )
        }

        val positive = paired.filter { it.first.mood.valence >= 4 }
        val negative = paired.filter { it.first.mood.valence <= 2 }
        val steady = paired.filter { it.first.mood.valence == 3 }

        val posAvg = if (positive.isNotEmpty()) positive.map { it.second }.average().toLong() else null
        val negAvg = if (negative.isNotEmpty()) negative.map { it.second }.average().toLong() else null
        val steadyAvg = if (steady.isNotEmpty()) steady.map { it.second }.average().toLong() else null

        val summary = when {
            posAvg != null && negAvg != null -> {
                val posTxt = TimeMath.formatDuration(posAvg)
                val negTxt = TimeMath.formatDuration(negAvg)
                when {
                    negAvg > posAvg ->
                        "On Calm/Good days you averaged $posTxt vs. $negTxt on Restless/Drained days ($count days logged)."
                    posAvg > negAvg ->
                        "Calm/Good days averaged $posTxt vs. $negTxt on Restless/Drained days ($count days logged)."
                    else ->
                        "Both Calm/Good and Restless/Drained days averaged $posTxt ($count days logged)."
                }
            }
            posAvg != null && steadyAvg != null ->
                "On Calm/Good days you averaged ${TimeMath.formatDuration(posAvg)} vs. ${TimeMath.formatDuration(steadyAvg)} on Steady days ($count days)."
            negAvg != null && steadyAvg != null ->
                "On Steady days you averaged ${TimeMath.formatDuration(steadyAvg)} vs. ${TimeMath.formatDuration(negAvg)} on Restless/Drained days ($count days)."
            posAvg != null ->
                "Across $count Calm/Good days, your average screen time was ${TimeMath.formatDuration(posAvg)}."
            negAvg != null ->
                "Across $count Restless/Drained days, your average screen time was ${TimeMath.formatDuration(negAvg)}."
            else ->
                "Across $count Steady days, your average screen time was ${TimeMath.formatDuration(steadyAvg ?: 0L)}."
        }

        return MoodInsightResult(
            pairedDaysCount = count,
            hasEnoughData = true,
            calmGoodAvgMillis = posAvg,
            calmGoodDays = positive.size,
            drainedRestlessAvgMillis = negAvg,
            drainedRestlessDays = negative.size,
            steadyAvgMillis = steadyAvg,
            summaryText = summary
        )
    }
}

private val Context.moodDataStore by preferencesDataStore(name = "mood_logs")

class MoodManager(private val context: Context) {

    private val entriesKey = stringPreferencesKey("mood_entries_json")

    val entriesFlow: Flow<List<MoodEntry>> = context.moodDataStore.data.map { prefs ->
        decodeEntries(prefs[entriesKey])
    }

    suspend fun getSnapshot(): List<MoodEntry> = entriesFlow.first()

    suspend fun saveMood(
        mood: MoodLevel,
        note: String,
        date: LocalDate = LocalDate.now()
    ) {
        val dateStr = date.toString()
        val cleanNote = note.trim().take(120)
        context.moodDataStore.edit { prefs ->
            val map = decodeEntries(prefs[entriesKey]).associateBy { it.date }.toMutableMap()
            map[dateStr] = MoodEntry(date = dateStr, mood = mood, note = cleanNote)
            val sorted = map.values.sortedBy { it.date }.takeLast(180)
            prefs[entriesKey] = encodeEntries(sorted)
        }
    }

    suspend fun replaceAll(entries: List<MoodEntry>) {
        context.moodDataStore.edit { prefs ->
            val sorted = entries.distinctBy { it.date }.sortedBy { it.date }.takeLast(180)
            prefs[entriesKey] = encodeEntries(sorted)
        }
    }

    companion object {
        fun encodeEntries(entries: List<MoodEntry>): String {
            val array = JSONArray()
            entries.forEach { entry ->
                array.put(
                    JSONObject().apply {
                        put("date", entry.date)
                        put("mood", entry.mood.name)
                        put("note", entry.note)
                    }
                )
            }
            return array.toString()
        }

        fun decodeEntries(raw: String?): List<MoodEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val date = obj.optString("date", "").trim()
                        val mood = MoodLevel.fromName(obj.optString("mood", "")) ?: continue
                        if (date.isNotBlank()) {
                            add(
                                MoodEntry(
                                    date = date,
                                    mood = mood,
                                    note = obj.optString("note", "").trim()
                                )
                            )
                        }
                    }
                }.sortedBy { it.date }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
