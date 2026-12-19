package com.example.yourhour

import android.content.Context
import java.util.Locale

data class FocusSnapshot(
    val isWorkSession: Boolean = true,
    val isRunning: Boolean = false,
    val remainingSeconds: Int = FocusUiState.WORK_SECONDS,
    val totalSeconds: Int = FocusUiState.WORK_SECONDS,
    val sessionCount: Int = 0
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
}

object FocusSnapshotStore {
    private const val PREF_NAME = "focus_widget_prefs"
    private const val KEY_WORK = "is_work"
    private const val KEY_RUNNING = "is_running"
    private const val KEY_REMAINING = "remaining_sec"
    private const val KEY_TOTAL = "total_sec"
    private const val KEY_SESSIONS = "session_count"

    fun save(context: Context, state: FocusUiState) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_WORK, state.isWorkSession)
            .putBoolean(KEY_RUNNING, state.isRunning)
            .putInt(KEY_REMAINING, state.remainingSeconds)
            .putInt(KEY_TOTAL, state.totalSeconds)
            .putInt(KEY_SESSIONS, state.sessionCount)
            .apply()
    }

    fun load(context: Context): FocusSnapshot {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return FocusSnapshot(
            isWorkSession = prefs.getBoolean(KEY_WORK, true),
            isRunning = prefs.getBoolean(KEY_RUNNING, false),
            remainingSeconds = prefs.getInt(KEY_REMAINING, FocusUiState.WORK_SECONDS),
            totalSeconds = prefs.getInt(KEY_TOTAL, FocusUiState.WORK_SECONDS),
            sessionCount = prefs.getInt(KEY_SESSIONS, 0)
        )
    }
}
