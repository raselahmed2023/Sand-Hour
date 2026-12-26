package com.example.yourhour

import java.util.Locale

enum class PillAccentState {
    WARM_SAND,
    AMBER,
    TERRACOTTA_RED
}

internal object OverlayDecisionLogic {

    const val SNOOZE_DURATION_MS = 5 * 60_000L

    /** Switching screens inside one app briefly reports no foreground app; that is not a new session. */
    const val SESSION_GAP_TOLERANCE_MS = 5_000L

    fun isSameSession(packageName: String?, lastPackage: String?, lastSeenMs: Long, nowMs: Long): Boolean {
        return packageName != null &&
            packageName == lastPackage &&
            nowMs - lastSeenMs in 0L..SESSION_GAP_TOLERANCE_MS
    }

    fun computePillAccent(usedMillis: Long, limitMinutes: Long): PillAccentState {
        if (limitMinutes <= 0L) return PillAccentState.WARM_SAND
        val limitMillis = limitMinutes * 60_000L
        val pct = (usedMillis.coerceAtLeast(0L) * 100L) / limitMillis
        return when {
            pct >= 100L -> PillAccentState.TERRACOTTA_RED
            pct >= 75L -> PillAccentState.AMBER
            else -> PillAccentState.WARM_SAND
        }
    }

    fun formatSessionClock(elapsedMillis: Long): String {
        val totalSeconds = (elapsedMillis.coerceAtLeast(0L) / 1_000L).toInt()
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun shouldShowMindfulPause(
        packageName: String,
        ownPackageName: String,
        usedMillis: Long,
        limitMinutes: Long?,
        nowMs: Long,
        snoozeUntilMs: Long,
        enabled: Boolean,
        hasOverlayPermission: Boolean
    ): Boolean {
        if (!enabled || !hasOverlayPermission) return false
        if (packageName.isBlank() || packageName == ownPackageName) return false
        if (limitMinutes == null || limitMinutes <= 0L) return false
        if (nowMs < snoozeUntilMs) return false
        val limitMillis = limitMinutes * 60_000L
        return usedMillis >= limitMillis
    }

    fun shouldShowFloatingPill(
        packageName: String,
        ownPackageName: String,
        limitMinutes: Long?,
        enabled: Boolean,
        hasOverlayPermission: Boolean,
        pauseShowing: Boolean
    ): Boolean {
        if (!enabled || !hasOverlayPermission || pauseShowing) return false
        if (packageName.isBlank() || packageName == ownPackageName) return false
        return limitMinutes != null && limitMinutes > 0L
    }
}
