package com.example.yourhour

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class FocusSnapshot(
    val isWorkSession: Boolean = true,
    val isRunning: Boolean = false,
    val remainingSeconds: Int = FocusUiState.WORK_SECONDS,
    val totalSeconds: Int = FocusUiState.WORK_SECONDS,
    val sessionCount: Int = 0,
    /** Clock time at which the running phase ends, or 0 while paused. Also identifies that run. */
    val endAtEpochMs: Long = 0L
) {
    fun phaseTitle(): String = when {
        isWorkSession -> "FOCUS SESSION"
        sessionCount > 0 && sessionCount % 4 == 0 -> "LONG BREAK"
        else -> "SHORT BREAK"
    }

    fun formattedRemaining(): String {
        val m = (remainingSeconds / 60).coerceAtLeast(0)
        val s = (remainingSeconds % 60).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formattedEndTime(): String = Instant.ofEpochMilli(endAtEpochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
}

object FocusSnapshotStore {
    private const val PREF_NAME = "focus_widget_prefs"
    private const val KEY_WORK = "is_work"
    private const val KEY_RUNNING = "is_running"
    private const val KEY_REMAINING = "remaining_sec"
    private const val KEY_TOTAL = "total_sec"
    private const val KEY_SESSIONS = "session_count"
    private const val KEY_END_AT = "end_at_ms"

    fun save(context: Context, state: FocusSnapshot) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WORK, state.isWorkSession)
            .putBoolean(KEY_RUNNING, state.isRunning)
            .putInt(KEY_REMAINING, state.remainingSeconds)
            .putInt(KEY_TOTAL, state.totalSeconds)
            .putInt(KEY_SESSIONS, state.sessionCount)
            .putLong(KEY_END_AT, state.endAtEpochMs)
            .apply()
    }

    fun load(context: Context): FocusSnapshot {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val endAt = prefs.getLong(KEY_END_AT, 0L)
        return FocusSnapshot(
            isWorkSession = prefs.getBoolean(KEY_WORK, true),
            // Older versions saved "running" without an end time; such a timer cannot be resumed
            isRunning = prefs.getBoolean(KEY_RUNNING, false) && endAt > 0L,
            remainingSeconds = prefs.getInt(KEY_REMAINING, FocusUiState.WORK_SECONDS),
            totalSeconds = prefs.getInt(KEY_TOTAL, FocusUiState.WORK_SECONDS),
            sessionCount = prefs.getInt(KEY_SESSIONS, 0),
            endAtEpochMs = endAt
        )
    }
}
