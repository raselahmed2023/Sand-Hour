package com.example.yourhour.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.yourhour.AppTab
import com.example.yourhour.DailyHistoryStore
import com.example.yourhour.GoalManager
import com.example.yourhour.MindfulBalanceCalculator
import com.example.yourhour.MindfulBalanceTier
import com.example.yourhour.PermissionUtils
import com.example.yourhour.PickupTracker
import com.example.yourhour.TimeMath
import com.example.yourhour.UsageStatsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

private data class ScreenTimeWidgetData(
    val usedMillis: Long,
    val goalHours: Long,
    val pickups: Int,
    val balanceTier: MindfulBalanceTier,
    val balanceScore: Int,
    val hasUsagePermission: Boolean
)

class ScreenTimeWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) {
            loadData(context.applicationContext)
        }

        provideContent {
            ScreenTimeWidgetContent(context = context, data = data)
        }
    }

    private suspend fun loadData(context: Context): ScreenTimeWidgetData {
        val goalHours = runCatching { GoalManager(context).dailyGoalFlow.first() }.getOrDefault(4L)
        val hasPerm = PermissionUtils.hasUsageStatsPermission(context)
        val today = LocalDate.now()
        val history = runCatching { DailyHistoryStore(context).getHistorySnapshot() }.getOrDefault(emptyMap())

        val usedMillis: Long
        val pickups: Int
        if (hasPerm) {
            usedMillis = UsageStatsCalculator.getTodayUsageMap(context).values.sum()
            pickups = UsageStatsCalculator.getPickupSummaryForDay(
                context = context,
                daysAgo = 0,
                broadcastUnlocksMs = PickupTracker.getUnlocksForDate(context, today)
            ).pickupCount
        } else {
            val todaySnap = history[today.toString()]
            usedMillis = todaySnap?.screenTimeMillis ?: 0L
            pickups = todaySnap?.pickupCount ?: 0
        }

        val last7Dates = (6L downTo 0L).map { today.minusDays(it).toString() }
        val dailyHours = last7Dates.mapIndexed { idx, d ->
            if (idx == 6) TimeMath.millisToFractionalHours(usedMillis)
            else TimeMath.millisToFractionalHours(history[d]?.screenTimeMillis ?: 0L)
        }
        val dailyPickups = last7Dates.mapIndexed { idx, d ->
            if (idx == 6) pickups
            else history[d]?.pickupCount ?: 0
        }
        val balance = MindfulBalanceCalculator.computeBalance(
            dailyHours = dailyHours,
            dailyPickups = dailyPickups,
            todayHours = TimeMath.millisToFractionalHours(usedMillis),
            todayPickups = pickups
        )

        return ScreenTimeWidgetData(
            usedMillis = usedMillis,
            goalHours = goalHours,
            pickups = pickups,
            balanceTier = balance.tier,
            balanceScore = balance.score,
            hasUsagePermission = hasPerm
        )
    }
}

@Composable
private fun ScreenTimeWidgetContent(
    context: Context,
    data: ScreenTimeWidgetData
) {
    val rawPct = TimeMath.rawGoalPercent(data.usedMillis, data.goalHours)
    val clampedPct = TimeMath.clampedGoalPercent(data.usedMillis, data.goalHours)
    val ringArgb = when {
        rawPct >= 100 -> 0xFFEF6F6C.toInt()
        rawPct >= 75 -> 0xFFF2CC8F.toInt()
        else -> 0xFFE07A5F.toInt()
    }
    val ringBitmap = WidgetRingBitmapFactory.createProgressRing(
        percentClamped = clampedPct,
        rawPercent = rawPct,
        ringColorArgb = ringArgb
    )
    val tierColor = when (data.balanceTier) {
        MindfulBalanceTier.GROUNDED, MindfulBalanceTier.MINDFUL -> WidgetPalette.calmSage
        MindfulBalanceTier.BALANCED -> WidgetPalette.warmSand
        MindfulBalanceTier.DRIFTING, MindfulBalanceTier.DISTRACTED -> WidgetPalette.terracotta
        MindfulBalanceTier.OVERLOADED -> WidgetPalette.danger
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetPalette.background)
            .cornerRadius(22.dp)
            .clickable(actionStartActivity(WidgetIntentFactory.launchTabIntent(context, AppTab.HOME)))
            .padding(14.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(ringBitmap),
                contentDescription = "Goal Progress",
                modifier = GlanceModifier.size(72.dp)
            )
            Spacer(modifier = GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "TODAY'S SCREEN TIME",
                    style = TextStyle(
                        color = WidgetPalette.warmTaupe,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = if (data.hasUsagePermission) TimeMath.formatDuration(data.usedMillis) else "Grant Access",
                    style = TextStyle(
                        color = WidgetPalette.warmCream,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Goal ${data.goalHours}h · ${data.pickups} pickups",
                    style = TextStyle(
                        color = WidgetPalette.warmTaupe,
                        fontSize = 11.sp
                    )
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Box(
                    modifier = GlanceModifier
                        .background(WidgetPalette.surfaceHigh)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${data.balanceTier.label} · ${data.balanceScore}/100",
                        style = TextStyle(
                            color = tierColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

class ScreenTimeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScreenTimeWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncHelper.schedulePeriodicRefresh(context)
    }
}
