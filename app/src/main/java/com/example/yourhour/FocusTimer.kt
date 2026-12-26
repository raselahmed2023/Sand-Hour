package com.example.yourhour

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.yourhour.widgets.WidgetSyncHelper

/** Pomodoro phase rules, free of Android dependencies. */
internal object FocusLogic {

    fun remainingSeconds(endAtEpochMs: Long, nowMs: Long): Int =
        ((endAtEpochMs - nowMs + 999L) / 1_000L).toInt().coerceAtLeast(0)

    fun afterCompletion(current: FocusSnapshot): FocusSnapshot = nextPhase(
        current,
        sessionCount = if (current.isWorkSession) current.sessionCount + 1 else current.sessionCount
    )

    /** Skipping moves on without counting the session as completed. */
    fun afterSkip(current: FocusSnapshot): FocusSnapshot = nextPhase(current, current.sessionCount)

    private fun nextPhase(current: FocusSnapshot, sessionCount: Int): FocusSnapshot {
        val nextIsWork = !current.isWorkSession
        val duration = when {
            nextIsWork -> FocusUiState.WORK_SECONDS
            sessionCount > 0 && sessionCount % 4 == 0 -> FocusUiState.LONG_BREAK_SECONDS
            else -> FocusUiState.SHORT_BREAK_SECONDS
        }
        return FocusSnapshot(
            isWorkSession = nextIsWork,
            isRunning = false,
            remainingSeconds = duration,
            totalSeconds = duration,
            sessionCount = sessionCount
        )
    }
}

/**
 * Keeps the focus timer correct while the phone sleeps or the app is closed. The end time is saved
 * and backed by an alarm; the screen only displays it.
 */
object FocusTimer {
    private const val REQUEST_CODE = 7801
    private const val EXTRA_END_AT = "focus_end_at"

    @Synchronized
    fun start(context: Context, snapshot: FocusSnapshot): FocusSnapshot {
        val running = snapshot.copy(
            isRunning = true,
            endAtEpochMs = System.currentTimeMillis() + snapshot.remainingSeconds * 1_000L
        )
        save(context, running)
        scheduleAlarm(context, running.endAtEpochMs)
        return running
    }

    /** Saves a paused state and drops the pending alarm. */
    @Synchronized
    fun stop(context: Context, snapshot: FocusSnapshot): FocusSnapshot {
        val stopped = snapshot.copy(isRunning = false, endAtEpochMs = 0L)
        cancelAlarm(context)
        save(context, stopped)
        return stopped
    }

    /**
     * Finishes the run that was due at [endAtEpochMs]. The alarm and the open screen can both get
     * here; only the first call acts, so there is a single notification.
     */
    @Synchronized
    fun complete(context: Context, endAtEpochMs: Long): Boolean {
        val current = FocusSnapshotStore.load(context)
        if (!current.isRunning || current.endAtEpochMs != endAtEpochMs) return false
        val next = FocusLogic.afterCompletion(current)
        cancelAlarm(context)
        save(context, next)
        NotificationHelper.sendFocusCompleteAlert(
            context = context,
            completedWorkSession = current.isWorkSession,
            sessionCount = next.sessionCount
        )
        return true
    }

    /** Sets the alarm again after a reboot, or finishes a run that ended while the phone was off. */
    @Synchronized
    fun rearm(context: Context) {
        val current = FocusSnapshotStore.load(context)
        if (!current.isRunning) return
        if (current.endAtEpochMs <= System.currentTimeMillis()) {
            complete(context, current.endAtEpochMs)
        } else {
            scheduleAlarm(context, current.endAtEpochMs)
        }
    }

    internal fun onAlarm(context: Context, intent: Intent) {
        complete(context, intent.getLongExtra(EXTRA_END_AT, 0L))
    }

    private fun save(context: Context, snapshot: FocusSnapshot) {
        FocusSnapshotStore.save(context, snapshot)
        WidgetSyncHelper.requestImmediateRefresh(context)
    }

    private fun scheduleAlarm(context: Context, endAtEpochMs: Long) {
        val intent = Intent(context, FocusAlarmReceiver::class.java).putExtra(EXTRA_END_AT, endAtEpochMs)
        AlarmHelper.schedule(context, REQUEST_CODE, intent, endAtEpochMs)
    }

    private fun cancelAlarm(context: Context) {
        AlarmHelper.cancel(context, REQUEST_CODE, Intent(context, FocusAlarmReceiver::class.java))
    }
}

class FocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FocusTimer.onAlarm(context.applicationContext, intent)
    }
}
