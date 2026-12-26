package com.example.yourhour.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.yourhour.AppTab
import com.example.yourhour.FocusSnapshot
import com.example.yourhour.FocusSnapshotStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FocusWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.IO) {
            FocusSnapshotStore.load(context.applicationContext)
        }
        provideContent {
            FocusWidgetContent(context = context, snapshot = snapshot)
        }
    }
}

@Composable
private fun FocusWidgetContent(
    context: Context,
    snapshot: FocusSnapshot
) {
    val phaseAccent = if (snapshot.isWorkSession) WidgetPalette.terracotta else WidgetPalette.calmSage
    val buttonBg = if (snapshot.isRunning) WidgetPalette.warmSand else phaseAccent

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetPalette.background)
            .cornerRadius(22.dp)
            .clickable(
                actionStartActivity(
                    WidgetIntentFactory.launchTabIntent(
                        context = context,
                        tab = AppTab.FOCUS,
                        autoStartFocus = false
                    )
                )
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = if (snapshot.isRunning) "${snapshot.phaseTitle()} ENDS AT" else snapshot.phaseTitle(),
                style = TextStyle(
                    color = phaseAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                // Widgets cannot tick every second, so a running timer shows when it ends
                text = if (snapshot.isRunning) snapshot.formattedEndTime() else snapshot.formattedRemaining(),
                style = TextStyle(
                    color = WidgetPalette.warmCream,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = "Completed sessions: ${snapshot.sessionCount}",
                style = TextStyle(
                    color = WidgetPalette.warmTaupe,
                    fontSize = 11.sp
                )
            )
        }

        Spacer(modifier = GlanceModifier.width(10.dp))

        Box(
            modifier = GlanceModifier
                .background(buttonBg)
                .cornerRadius(18.dp)
                .clickable(
                    actionStartActivity(
                        WidgetIntentFactory.launchTabIntent(
                            context = context,
                            tab = AppTab.FOCUS,
                            autoStartFocus = !snapshot.isRunning
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (snapshot.isRunning) "Open" else "Start Focus",
                style = TextStyle(
                    color = WidgetPalette.background,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

class FocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncHelper.schedulePeriodicRefresh(context)
    }
}
