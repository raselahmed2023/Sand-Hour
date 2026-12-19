package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayDecisionLogicTest {

    @Test
    fun `pill accent transitions from warm sand to amber to terracotta red`() {
        // Limit = 100 minutes (6,000,000 ms)
        assertEquals(PillAccentState.WARM_SAND, OverlayDecisionLogic.computePillAccent(74 * 60_000L, 100L))
        assertEquals(PillAccentState.AMBER, OverlayDecisionLogic.computePillAccent(75 * 60_000L, 100L))
        assertEquals(PillAccentState.AMBER, OverlayDecisionLogic.computePillAccent(99 * 60_000L, 100L))
        assertEquals(PillAccentState.TERRACOTTA_RED, OverlayDecisionLogic.computePillAccent(100 * 60_000L, 100L))
        assertEquals(PillAccentState.TERRACOTTA_RED, OverlayDecisionLogic.computePillAccent(125 * 60_000L, 100L))
    }

    @Test
    fun `formatSessionClock formats mm_ss and h_mm_ss cleanly`() {
        assertEquals("00:00", OverlayDecisionLogic.formatSessionClock(0L))
        assertEquals("04:12", OverlayDecisionLogic.formatSessionClock((4 * 60 + 12) * 1000L))
        assertEquals("1:05:09", OverlayDecisionLogic.formatSessionClock((3600 + 5 * 60 + 9) * 1000L))
    }

    @Test
    fun `mindful pause respects snooze window, own package, and overlay permission`() {
        val own = "com.example.yourhour"
        val target = "com.social.app"
        val now = 1_000_000L

        assertTrue(
            OverlayDecisionLogic.shouldShowMindfulPause(
                packageName = target,
                ownPackageName = own,
                usedMillis = 31 * 60_000L,
                limitMinutes = 30L,
                nowMs = now,
                snoozeUntilMs = 0L,
                enabled = true,
                hasOverlayPermission = true
            )
        )

        // Snoozed -> suppressed until snooze expires
        assertFalse(
            OverlayDecisionLogic.shouldShowMindfulPause(
                packageName = target,
                ownPackageName = own,
                usedMillis = 31 * 60_000L,
                limitMinutes = 30L,
                nowMs = now,
                snoozeUntilMs = now + 60_000L,
                enabled = true,
                hasOverlayPermission = true
            )
        )

        // Own package -> never paused
        assertFalse(
            OverlayDecisionLogic.shouldShowMindfulPause(
                packageName = own,
                ownPackageName = own,
                usedMillis = 60 * 60_000L,
                limitMinutes = 30L,
                nowMs = now,
                snoozeUntilMs = 0L,
                enabled = true,
                hasOverlayPermission = true
            )
        )

        // Missing overlay permission -> graceful fallback (do not attempt overlay)
        assertFalse(
            OverlayDecisionLogic.shouldShowMindfulPause(
                packageName = target,
                ownPackageName = own,
                usedMillis = 35 * 60_000L,
                limitMinutes = 30L,
                nowMs = now,
                snoozeUntilMs = 0L,
                enabled = true,
                hasOverlayPermission = false
            )
        )
    }

    @Test
    fun `floating pill shows only for limited apps when pause is not covering screen`() {
        val own = "com.example.yourhour"
        assertTrue(
            OverlayDecisionLogic.shouldShowFloatingPill(
                packageName = "com.social.app",
                ownPackageName = own,
                limitMinutes = 30L,
                enabled = true,
                hasOverlayPermission = true,
                pauseShowing = false
            )
        )
        assertFalse(
            OverlayDecisionLogic.shouldShowFloatingPill(
                packageName = "com.social.app",
                ownPackageName = own,
                limitMinutes = 30L,
                enabled = true,
                hasOverlayPermission = true,
                pauseShowing = true
            )
        )
        assertFalse(
            OverlayDecisionLogic.shouldShowFloatingPill(
                packageName = "com.untracked.app",
                ownPackageName = own,
                limitMinutes = null,
                enabled = true,
                hasOverlayPermission = true,
                pauseShowing = false
            )
        )
    }
}
