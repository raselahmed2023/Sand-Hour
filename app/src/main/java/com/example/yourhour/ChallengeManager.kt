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

enum class ChallengeRuleType {
    NO_SOCIALS_BEFORE_10AM,
    BEDTIME_PHONE_FREE_HOUR,
    UNDER_3H_DAILY_DIET,
    UNDER_40_PICKUPS
}

enum class ChallengeDayStatus(val label: String) {
    IDLE("Not joined"),
    ON_TRACK("On track today"),
    PASSED_TODAY("Completed today"),
    MISSED_TODAY("Reset today")
}

data class MindfulChallenge(
    val id: String,
    val emoji: String,
    val title: String,
    val description: String,
    val targetDays: Int,
    val ruleType: ChallengeRuleType,
    val supportsManualCheckIn: Boolean = false
)

data class ChallengeState(
    val id: String,
    val isActive: Boolean = false,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val completedCount: Int = 0,
    val lastEvaluatedDate: String = "",
    val lastPassedDate: String = "",
    val todayStatus: ChallengeDayStatus = ChallengeDayStatus.IDLE
)

data class ChallengeUiItem(
    val definition: MindfulChallenge,
    val state: ChallengeState,
    val todayDetail: String
)

private val Context.challengesDataStore by preferencesDataStore(name = "challenges")

object PresetChallenges {
    val all: List<MindfulChallenge> = listOf(
        MindfulChallenge(
            id = "no_socials_before_10am",
            emoji = "🌅",
            title = "No Socials Before 10 AM",
            description = "Keep your morning clear — skip social apps between 4:00 AM and 10:00 AM.",
            targetDays = 7,
            ruleType = ChallengeRuleType.NO_SOCIALS_BEFORE_10AM
        ),
        MindfulChallenge(
            id = "bedtime_phone_free",
            emoji = "🌙",
            title = "Bedtime Phone-Free Hour",
            description = "Put your phone down at least 1 hour before sleep.",
            targetDays = 7,
            ruleType = ChallengeRuleType.BEDTIME_PHONE_FREE_HOUR,
            supportsManualCheckIn = true
        ),
        MindfulChallenge(
            id = "under_3h_3days",
            emoji = "⏳",
            title = "Under 3h Daily Goal",
            description = "Keep total daily screen time under 3 hours for 3 consecutive days.",
            targetDays = 3,
            ruleType = ChallengeRuleType.UNDER_3H_DAILY_DIET
        ),
        MindfulChallenge(
            id = "pickup_diet_40",
            emoji = "📵",
            title = "Under 40 Pickups Diet",
            description = "Stay below 40 phone unlocks a day for 5 consecutive days.",
            targetDays = 5,
            ruleType = ChallengeRuleType.UNDER_40_PICKUPS
        )
    )
}

internal object ChallengeLogic {

    fun encodeStates(states: Map<String, ChallengeState>): String {
        val array = JSONArray()
        states.values.forEach { st ->
            array.put(
                JSONObject().apply {
                    put("id", st.id)
                    put("isActive", st.isActive)
                    put("currentStreak", st.currentStreak)
                    put("bestStreak", st.bestStreak)
                    put("completedCount", st.completedCount)
                    put("lastEvaluatedDate", st.lastEvaluatedDate)
                    put("lastPassedDate", st.lastPassedDate)
                    put("todayStatus", st.todayStatus.name)
                }
            )
        }
        return array.toString()
    }

    fun decodeStates(raw: String?): Map<String, ChallengeState> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val array = JSONArray(raw)
            buildMap {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    if (id.isBlank()) continue
                    val statusName = obj.optString("todayStatus", ChallengeDayStatus.IDLE.name)
                    val status = runCatching { ChallengeDayStatus.valueOf(statusName) }
                        .getOrDefault(ChallengeDayStatus.IDLE)
                    put(
                        id,
                        ChallengeState(
                            id = id,
                            isActive = obj.optBoolean("isActive", false),
                            currentStreak = obj.optInt("currentStreak", 0).coerceAtLeast(0),
                            bestStreak = obj.optInt("bestStreak", 0).coerceAtLeast(0),
                            completedCount = obj.optInt("completedCount", 0).coerceAtLeast(0),
                            lastEvaluatedDate = obj.optString("lastEvaluatedDate", ""),
                            lastPassedDate = obj.optString("lastPassedDate", ""),
                            todayStatus = status
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun recordDayPassed(state: ChallengeState, date: LocalDate, targetDays: Int): ChallengeState {
        val dateStr = date.toString()
        if (state.lastPassedDate == dateStr) {
            return state.copy(todayStatus = ChallengeDayStatus.PASSED_TODAY)
        }
        val yesterdayStr = date.minusDays(1).toString()
        val nextStreak = if (state.lastPassedDate == yesterdayStr) {
            state.currentStreak + 1
        } else {
            1
        }
        val completedNow = nextStreak > 0 && nextStreak % targetDays == 0 && state.lastEvaluatedDate != dateStr
        return state.copy(
            currentStreak = nextStreak,
            bestStreak = maxOf(state.bestStreak, nextStreak),
            completedCount = if (completedNow) state.completedCount + 1 else state.completedCount,
            lastEvaluatedDate = dateStr,
            lastPassedDate = dateStr,
            todayStatus = ChallengeDayStatus.PASSED_TODAY
        )
    }

    fun recordDayMissed(state: ChallengeState, date: LocalDate): ChallengeState {
        val dateStr = date.toString()
        return state.copy(
            currentStreak = 0,
            lastEvaluatedDate = dateStr,
            todayStatus = ChallengeDayStatus.MISSED_TODAY
        )
    }

    /** Joining starts from today: earlier days earn no credit, and a lapsed streak is dropped. */
    fun join(state: ChallengeState, today: LocalDate): ChallengeState {
        val yesterday = today.minusDays(1).toString()
        return state.copy(
            isActive = true,
            currentStreak = if (state.lastPassedDate >= yesterday) state.currentStreak else 0,
            lastEvaluatedDate = maxOf(state.lastEvaluatedDate, yesterday),
            todayStatus = if (state.lastPassedDate == today.toString()) {
                ChallengeDayStatus.PASSED_TODAY
            } else {
                ChallengeDayStatus.ON_TRACK
            }
        )
    }

    /**
     * Scores every finished day after the last evaluated one, in order, so a streak survives days
     * on which the app was not opened. Days without data are skipped.
     */
    fun evaluateFinishedDays(
        state: ChallengeState,
        finishedDays: List<DailyUsageSnapshot>,
        today: LocalDate,
        targetDays: Int,
        hasData: (DailyUsageSnapshot) -> Boolean,
        passes: (DailyUsageSnapshot) -> Boolean
    ): ChallengeState {
        val evaluatedThrough = state.lastEvaluatedDate.ifBlank { today.minusDays(2).toString() }
        return finishedDays
            .filter { it.date > evaluatedThrough && it.date < today.toString() && hasData(it) }
            .sortedBy { it.date }
            .fold(state) { current, day ->
                val date = LocalDate.parse(day.date)
                if (passes(day)) recordDayPassed(current, date, targetDays) else recordDayMissed(current, date)
            }
    }

    fun evaluate(
        state: ChallengeState,
        definition: MindfulChallenge,
        today: LocalDate,
        hourOfDay: Int,
        todayTotalMillis: Long,
        todayPickups: Int,
        morningSocialMillis: Long,
        finishedDays: List<DailyUsageSnapshot>
    ): ChallengeState = when (definition.ruleType) {
        ChallengeRuleType.NO_SOCIALS_BEFORE_10AM -> when {
            morningSocialMillis >= 60_000L -> recordDayMissed(state, today)
            hourOfDay >= 10 -> recordDayPassed(state, today, definition.targetDays)
            else -> state.copy(todayStatus = ChallengeDayStatus.ON_TRACK)
        }
        ChallengeRuleType.UNDER_3H_DAILY_DIET -> evaluateFinishedDays(
            state, finishedDays, today, definition.targetDays,
            hasData = { it.screenTimeMillis > 0L },
            passes = { it.screenTimeMillis < DAILY_DIET_LIMIT_MS }
        ).withLiveStatus(today, overLimit = todayTotalMillis >= DAILY_DIET_LIMIT_MS)
        ChallengeRuleType.UNDER_40_PICKUPS -> evaluateFinishedDays(
            state, finishedDays, today, definition.targetDays,
            hasData = { it.pickupCount > 0 },
            passes = { it.pickupCount < PICKUP_DIET_LIMIT }
        ).withLiveStatus(today, overLimit = todayPickups >= PICKUP_DIET_LIMIT)
        ChallengeRuleType.BEDTIME_PHONE_FREE_HOUR -> state.withLiveStatus(today, overLimit = false)
    }

    private fun ChallengeState.withLiveStatus(today: LocalDate, overLimit: Boolean): ChallengeState = when {
        overLimit -> recordDayMissed(this, today)
        lastPassedDate == today.toString() -> copy(todayStatus = ChallengeDayStatus.PASSED_TODAY)
        else -> copy(todayStatus = ChallengeDayStatus.ON_TRACK)
    }

    private const val DAILY_DIET_LIMIT_MS = 3 * 3_600_000L
    private const val PICKUP_DIET_LIMIT = 40
}

class ChallengeManager(private val context: Context) {

    private val stateKey = stringPreferencesKey("challenge_states_json")

    val statesFlow: Flow<Map<String, ChallengeState>> = context.challengesDataStore.data.map { prefs ->
        ChallengeLogic.decodeStates(prefs[stateKey])
    }

    suspend fun getStatesSnapshot(): Map<String, ChallengeState> = statesFlow.first()

    suspend fun toggleChallengeActive(challengeId: String) {
        context.challengesDataStore.edit { prefs ->
            val current = ChallengeLogic.decodeStates(prefs[stateKey]).toMutableMap()
            val prev = current[challengeId] ?: ChallengeState(id = challengeId)
            val nextActive = !prev.isActive
            current[challengeId] = if (nextActive) {
                ChallengeLogic.join(prev, LocalDate.now())
            } else {
                prev.copy(isActive = false, todayStatus = ChallengeDayStatus.IDLE)
            }
            prefs[stateKey] = ChallengeLogic.encodeStates(current)
        }
    }

    suspend fun markChallengeCompletedToday(challengeId: String, date: LocalDate = LocalDate.now()) {
        val def = PresetChallenges.all.find { it.id == challengeId } ?: return
        context.challengesDataStore.edit { prefs ->
            val current = ChallengeLogic.decodeStates(prefs[stateKey]).toMutableMap()
            val prev = (current[challengeId] ?: ChallengeState(id = challengeId)).copy(isActive = true)
            current[challengeId] = ChallengeLogic.recordDayPassed(prev, date, def.targetDays)
            prefs[stateKey] = ChallengeLogic.encodeStates(current)
        }
    }

    suspend fun evaluateChallenges(
        today: LocalDate,
        hourOfDay: Int,
        todayTotalMillis: Long,
        todayPickups: Int,
        morningSocialMillis: Long,
        finishedDays: List<DailyUsageSnapshot>
    ) {
        context.challengesDataStore.edit { prefs ->
            val current = ChallengeLogic.decodeStates(prefs[stateKey]).toMutableMap()
            var changed = false

            PresetChallenges.all.forEach { def ->
                val state = current[def.id] ?: return@forEach
                if (!state.isActive) return@forEach

                val updated = ChallengeLogic.evaluate(
                    state = state,
                    definition = def,
                    today = today,
                    hourOfDay = hourOfDay,
                    todayTotalMillis = todayTotalMillis,
                    todayPickups = todayPickups,
                    morningSocialMillis = morningSocialMillis,
                    finishedDays = finishedDays
                )

                if (updated != state) {
                    current[def.id] = updated
                    changed = true
                }
            }

            if (changed) {
                prefs[stateKey] = ChallengeLogic.encodeStates(current)
            }
        }
    }

    suspend fun replaceAll(states: Map<String, ChallengeState>) {
        context.challengesDataStore.edit { prefs ->
            prefs[stateKey] = ChallengeLogic.encodeStates(states)
        }
    }
}
