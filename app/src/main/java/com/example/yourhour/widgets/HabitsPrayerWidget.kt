package com.example.yourhour.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.yourhour.AppSettingsManager
import com.example.yourhour.AppTab
import com.example.yourhour.CustomHabitStore
import com.example.yourhour.HabitManager
import com.example.yourhour.NextPrayerInfo
import com.example.yourhour.PrayerCalculationMethod
import com.example.yourhour.PrayerTimesCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

private val PRAYER_PARAM_KEY = ActionParameters.Key<String>("prayer_name")
private val WIDGET_PRAYERS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
private val MORNING_KEYS = listOf("wake_up", "morning_walk", "read_quran", "plan_day")

private data class HabitsPrayerWidgetData(
    val prayersDoneCount: Int,
    val habitsDoneCount: Int,
    val habitsTotalCount: Int,
    val prayerStates: Map<String, Boolean>,
    val prayerTimes: Map<String, String>,
    val nextPrayer: NextPrayerInfo,
    val cityName: String
)

class HabitsPrayerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) {
            loadData(context.applicationContext)
        }
        provideContent {
            HabitsPrayerWidgetContent(context = context, data = data)
        }
    }

    private suspend fun loadData(context: Context): HabitsPrayerWidgetData {
        val today = LocalDate.now()
        val habitManager = HabitManager(context)
        val customHabits = CustomHabitStore.load(context)
        val habitKeys = MORNING_KEYS + customHabits.map { it.key }
        val prayerKeys = WIDGET_PRAYERS.map { "prayer_$it" }

        val doneMap = runCatching {
            habitManager.getDoneStatesFlow(habitKeys + prayerKeys, today).first()
        }.getOrDefault(emptyMap())

        val settings = runCatching { AppSettingsManager(context).getSnapshot() }.getOrDefault(
            com.example.yourhour.AppSettingsState()
        )
        val method = PrayerCalculationMethod.fromName(settings.prayerMethodName)
        val todaySched = PrayerTimesCalculator.calculateForDate(
            date = today,
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )
        val tomorrowSched = PrayerTimesCalculator.calculateForDate(
            date = today.plusDays(1),
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )
        val nextPrayer = PrayerTimesCalculator.findNextPrayer(LocalTime.now(), todaySched, tomorrowSched)

        val prayerDoneMap = WIDGET_PRAYERS.associateWith { doneMap["prayer_$it"] == true }
        val prayerTimes = WIDGET_PRAYERS.associateWith { name ->
            todaySched.timesByName[name]?.let { PrayerTimesCalculator.formatCompactTime(it) } ?: "--"
        }

        return HabitsPrayerWidgetData(
            prayersDoneCount = prayerDoneMap.values.count { it },
            habitsDoneCount = habitKeys.count { doneMap[it] == true },
            habitsTotalCount = habitKeys.size,
            prayerStates = prayerDoneMap,
            prayerTimes = prayerTimes,
            nextPrayer = nextPrayer,
            cityName = settings.prayerCityName
        )
    }
}

@Composable
private fun HabitsPrayerWidgetContent(
    context: Context,
    data: HabitsPrayerWidgetData
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetPalette.background)
            .cornerRadius(22.dp)
            .padding(14.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(WidgetIntentFactory.launchTabIntent(context, AppTab.LIFE))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "PRAYERS ${data.prayersDoneCount}/5 · HABITS ${data.habitsDoneCount}/${data.habitsTotalCount}",
                    style = TextStyle(
                        color = WidgetPalette.warmSand,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "Next: ${data.nextPrayer.prayerName} · ${data.nextPrayer.formattedTime()} (${data.nextPrayer.formattedCountdown()})",
                    style = TextStyle(
                        color = WidgetPalette.warmCream,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Box(
                modifier = GlanceModifier
                    .background(WidgetPalette.terracottaSoft)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = data.cityName.take(9),
                    style = TextStyle(
                        color = WidgetPalette.terracotta,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(10.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WIDGET_PRAYERS.forEachIndexed { idx, prayer ->
                val done = data.prayerStates[prayer] == true
                val compactTime = data.prayerTimes[prayer]?.replace(" AM", "a")?.replace(" PM", "p") ?: ""
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(if (done) WidgetPalette.calmSageSoft else WidgetPalette.surfaceHigh)
                        .cornerRadius(12.dp)
                        .clickable(
                            actionRunCallback<TogglePrayerWidgetAction>(
                                actionParametersOf(PRAYER_PARAM_KEY to prayer)
                            )
                        )
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (done) "✓ ${prayer.take(3)}" else prayer.take(4),
                            style = TextStyle(
                                color = if (done) WidgetPalette.calmSage else WidgetPalette.warmCream,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = compactTime,
                            style = TextStyle(
                                color = if (done) WidgetPalette.calmSage else WidgetPalette.warmTaupe,
                                fontSize = 9.sp
                            )
                        )
                    }
                }
                if (idx < WIDGET_PRAYERS.lastIndex) {
                    Spacer(modifier = GlanceModifier.width(4.dp))
                }
            }
        }
    }
}

class TogglePrayerWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val prayerName = parameters[PRAYER_PARAM_KEY] ?: return
        val appContext = context.applicationContext
        val today = LocalDate.now()
        val habitManager = HabitManager(appContext)
        val currentlyDone = habitManager.getDoneStatesFlow(listOf("prayer_$prayerName"), today)
            .first()["prayer_$prayerName"] == true
        habitManager.togglePrayer(prayerName, done = !currentlyDone, date = today)
        HabitsPrayerWidget().update(appContext, glanceId)
    }
}

class HabitsPrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsPrayerWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncHelper.schedulePeriodicRefresh(context)
    }
}
