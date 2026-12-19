package com.example.yourhour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceAndUsageLogicTest {

    @Test
    fun `80 percent goal alert includes remaining hours and minutes`() {
        // 3h 45m used of 4h goal -> 0h 15m left
        val usedMillis = (3 * 60 + 45) * 60_000L
        val alert = ServiceAlertFormatter.formatGoalAlert(
            percent = 80,
            goalHours = 4L,
            usedMillis = usedMillis
        )
        assertTrue(alert.body.contains("0h 15m left"))
        assertTrue(alert.body.contains("4h goal"))
    }

    @Test
    fun `midnight reset detects missing or changed date including year rollover`() {
        assertTrue(ServiceAlertFormatter.shouldResetForDate(null, "2026-12-19"))
        assertTrue(ServiceAlertFormatter.shouldResetForDate("2025-12-19", "2026-12-19"))
        assertFalse(ServiceAlertFormatter.shouldResetForDate("2026-12-19", "2026-12-19"))
    }

    @Test
    fun `aggregateBucketTotals deduplicates buckets and excludes prior day overlap`() {
        val dayStart = 1_000_000L
        val dayEnd = 2_000_000L

        val entries = listOf(
            // Yesterday's bucket whose midpoint (250_000) is outside today -> excluded
            BucketUsageEntry("com.example.a", 0L, 500_000L, 450_000L, 900_000L),
            // Duplicate snapshots of today's bucket -> should take max, not sum
            BucketUsageEntry("com.example.a", 1_100_000L, 1_900_000L, 1_850_000L, 120_000L),
            BucketUsageEntry("com.example.a", 1_100_000L, 1_950_000L, 1_900_000L, 150_000L),
            // Another app today
            BucketUsageEntry("com.example.b", 1_200_000L, 1_800_000L, 1_750_000L, 60_000L)
        )

        val result = UsageStatsCalculator.aggregateBucketTotals(entries, dayStart, dayEnd)
        assertEquals(150_000L, result["com.example.a"])
        assertEquals(60_000L, result["com.example.b"])
    }

    @Test
    fun `computeWindowDuration handles multi-app switching and screen-off closeout`() {
        val start = 10_000L
        val end = 50_000L
        val events = listOf(
            // App A open from 12s to 20s (8s)
            UsageEventRecord("app.a", 12_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            // App B open from 18s until screen locks at 25s (7s)
            UsageEventRecord("app.b", 18_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("app.a", 20_000L, UsageEventRecord.Kind.APP_BACKGROUND),
            UsageEventRecord("", 25_000L, UsageEventRecord.Kind.SCREEN_OFF_OR_LOCKED),
            // App C open from 30s to 40s (10s)
            UsageEventRecord("app.c", 30_000L, UsageEventRecord.Kind.APP_FOREGROUND),
            UsageEventRecord("app.c", 40_000L, UsageEventRecord.Kind.APP_BACKGROUND)
        )

        val duration = UsageStatsCalculator.computeWindowDuration(events, start, end)
        assertEquals(8_000L + 7_000L + 10_000L, duration)
    }
}
