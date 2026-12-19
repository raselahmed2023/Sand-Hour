package com.example.yourhour.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.MoodEntry
import com.example.yourhour.MoodLevel
import com.example.yourhour.R
import com.example.yourhour.TimeMath
import com.example.yourhour.UsageUiState
import com.example.yourhour.ui.components.AppUsageRowCard
import com.example.yourhour.ui.components.BedtimeWindDownCard
import com.example.yourhour.ui.components.DailyMoodCheckInCard
import com.example.yourhour.ui.components.MindfulBalanceBadge
import com.example.yourhour.ui.components.PickupAndBreakRow
import com.example.yourhour.ui.theme.CozyWarning
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UsageUiState,
    todayMood: MoodEntry?,
    isBedtimeActive: Boolean,
    bedtimeWindowLabel: String,
    listState: LazyListState,
    onSelectDay: (Int) -> Unit,
    onToggleShowAllApps: () -> Unit,
    onSaveMood: (MoodLevel, String) -> Unit,
    onPlanTomorrowTop3: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val totalTime = state.totalTodayMillis
    val top3 = state.appUsageList.take(3)
    val remainingApps = state.appUsageList.drop(3)
    val displayedRemaining = if (state.showAllApps) remainingApps else remainingApps.take(17)

    val last7 = state.weeklyData.takeLast(7)
    val avgHours = if (last7.isNotEmpty()) last7.map { it.hours }.average().toFloat() else 0f
    val todayHours = TimeMath.millisToFractionalHours(totalTime)
    val isAboveAverage = avgHours > 0f && todayHours > avgHours

    val bg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val primaryAccent = MaterialTheme.colorScheme.primary
    val warnAccent = CozyWarning
    val dangerAccent = MaterialTheme.colorScheme.error

    val selectedIndex = if (last7.isNotEmpty()) {
        state.selectedDayIndex.coerceIn(0, last7.lastIndex)
    } else {
        0
    }
    val selectedDayPoint = last7.getOrNull(selectedIndex)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = primaryAccent
                    )
                },
                actions = {
                    IconButton(onClick = onOpenNotifications) {
                        Icon(Icons.Default.Notifications, contentDescription = "Alerts & Monitoring")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)
            )
        },
        containerColor = bg
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "summary_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.home_today_label),
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            val hours = TimeUnit.MILLISECONDS.toHours(totalTime)
                            val minutes = TimeUnit.MILLISECONDS.toMinutes(totalTime) % 60
                            Text(
                                text = "${hours}h",
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = " ${minutes}m",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.tagline_quote),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = FontStyle.Italic
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MindfulBalanceBadge(
                                tier = state.mindfulBalance.tier,
                                score = state.mindfulBalance.score
                            )
                            if (avgHours > 0f) {
                                val badgeColor = if (isAboveAverage) dangerAccent else primaryAccent
                                Box(
                                    modifier = Modifier
                                        .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (isAboveAverage) {
                                            "Above avg · ${TimeMath.formatFractionalHours(avgHours)}"
                                        } else {
                                            "Below avg · ${TimeMath.formatFractionalHours(avgHours)}"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = badgeColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        if (last7.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = primaryAccent.copy(alpha = 0.14f)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedDayPoint?.label ?: "Today",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = TimeMath.formatFractionalHours(
                                            selectedDayPoint?.hours ?: todayHours
                                        ),
                                        fontSize = 13.sp,
                                        color = primaryAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                val maxHours = (last7.maxOfOrNull { it.hours } ?: 1f).coerceAtLeast(1f)
                                last7.forEachIndexed { index, point ->
                                    val shortLabel = when (point.label) {
                                        "Monday", "Mon" -> "Mo"
                                        "Tuesday", "Tue" -> "Tu"
                                        "Wednesday", "Wed" -> "We"
                                        "Thursday", "Thu" -> "Th"
                                        "Friday", "Fri" -> "Fr"
                                        "Saturday", "Sat" -> "Sa"
                                        "Sunday", "Sun" -> "Su"
                                        else -> point.label.take(2)
                                    }
                                    val isSelected = selectedIndex == index
                                    val isToday = index == last7.lastIndex
                                    val barHeight by animateDpAsState(
                                        targetValue = ((point.hours / maxHours) * 48f).dp.coerceAtLeast(4.dp),
                                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                                        label = "homeWeekBar_$index"
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onSelectDay(index) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        if (isSelected) {
                                            Text(
                                                text = TimeMath.formatFractionalHours(point.hours),
                                                fontSize = 9.sp,
                                                color = primaryAccent
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.height(13.dp))
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(28.dp)
                                                .height(barHeight)
                                                .background(
                                                    color = when {
                                                        isSelected -> primaryAccent
                                                        isToday -> warnAccent
                                                        else -> primaryAccent.copy(alpha = 0.35f)
                                                    },
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = shortLabel,
                                            fontSize = 10.sp,
                                            color = when {
                                                isSelected -> primaryAccent
                                                isToday -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "pickups_and_break") {
                PickupAndBreakRow(
                    pickupCount = state.pickupCount,
                    longestBreakMillis = state.longestBreakMillis,
                    avgDailyPickups = state.mindfulBalance.avgDailyPickups,
                    cardBg = cardBg
                )
            }

            if (isBedtimeActive) {
                item(key = "bedtime_winddown_home") {
                    BedtimeWindDownCard(
                        windowLabel = bedtimeWindowLabel,
                        cardBg = cardBg,
                        onPlanTomorrowTop3 = onPlanTomorrowTop3
                    )
                }
            }

            item(key = "daily_mood_checkin") {
                DailyMoodCheckInCard(
                    todayMood = todayMood,
                    cardBg = cardBg,
                    onSaveMood = onSaveMood
                )
            }

            if (top3.isNotEmpty()) {
                item(key = "top_apps_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_top_apps),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (remainingApps.size > 17) {
                            Text(
                                text = if (state.showAllApps) "Show fewer" else "See all (${state.appUsageList.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleShowAllApps() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                items(top3, key = { "top_${it.packageName}" }) { app ->
                    Box(modifier = Modifier.animateItem()) {
                        AppUsageRowCard(
                            app = app,
                            totalTime = totalTime,
                            cardBg = cardBg,
                            trackColor = trackColor,
                            defaultAccent = primaryAccent,
                            warningAccent = warnAccent,
                            dangerAccent = dangerAccent
                        )
                    }
                }
            }

            item(key = "pickups_and_break") {
                PickupAndBreakRow(
                    pickupCount = state.pickupCount,
                    longestBreakMillis = state.longestBreakMillis,
                    avgDailyPickups = state.mindfulBalance.avgDailyPickups,
                    cardBg = cardBg
                )
            }

            if (isBedtimeActive) {
                item(key = "bedtime_winddown_home") {
                    BedtimeWindDownCard(
                        windowLabel = bedtimeWindowLabel,
                        cardBg = cardBg,
                        onPlanTomorrowTop3 = onPlanTomorrowTop3
                    )
                }
            }

            item(key = "daily_mood_checkin") {
                DailyMoodCheckInCard(
                    todayMood = todayMood,
                    cardBg = cardBg,
                    onSaveMood = onSaveMood
                )
            }

            if (displayedRemaining.isNotEmpty()) {
                item(key = "other_apps_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_other_apps_fmt, remainingApps.size),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (remainingApps.size > 17) {
                            Text(
                                text = if (state.showAllApps) "Collapse" else "View all",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleShowAllApps() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                items(displayedRemaining, key = { "other_${it.packageName}" }) { app ->
                    Box(modifier = Modifier.animateItem()) {
                        AppUsageRowCard(
                            app = app,
                            totalTime = totalTime,
                            cardBg = cardBg,
                            trackColor = trackColor,
                            defaultAccent = primaryAccent,
                            warningAccent = warnAccent,
                            dangerAccent = dangerAccent
                        )
                    }
                }
            }

            item(key = "pickups_and_break") {
                PickupAndBreakRow(
                    pickupCount = state.pickupCount,
                    longestBreakMillis = state.longestBreakMillis,
                    avgDailyPickups = state.mindfulBalance.avgDailyPickups,
                    cardBg = cardBg
                )
            }

            if (isBedtimeActive) {
                item(key = "bedtime_winddown_home") {
                    BedtimeWindDownCard(
                        windowLabel = bedtimeWindowLabel,
                        cardBg = cardBg,
                        onPlanTomorrowTop3 = onPlanTomorrowTop3
                    )
                }
            }

            item(key = "daily_mood_checkin") {
                DailyMoodCheckInCard(
                    todayMood = todayMood,
                    cardBg = cardBg,
                    onSaveMood = onSaveMood
                )
            }

            if (state.appUsageList.isEmpty()) {
                item(key = "empty_usage") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (state.isLoading) {
                                stringResource(R.string.home_empty_loading)
                            } else {
                                stringResource(R.string.home_empty_none)
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            }

            item(key = "pickups_and_break") {
                PickupAndBreakRow(
                    pickupCount = state.pickupCount,
                    longestBreakMillis = state.longestBreakMillis,
                    avgDailyPickups = state.mindfulBalance.avgDailyPickups,
                    cardBg = cardBg
                )
            }

            if (isBedtimeActive) {
                item(key = "bedtime_winddown_home") {
                    BedtimeWindDownCard(
                        windowLabel = bedtimeWindowLabel,
                        cardBg = cardBg,
                        onPlanTomorrowTop3 = onPlanTomorrowTop3
                    )
                }
            }

            item(key = "daily_mood_checkin") {
                DailyMoodCheckInCard(
                    todayMood = todayMood,
                    cardBg = cardBg,
                    onSaveMood = onSaveMood
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
