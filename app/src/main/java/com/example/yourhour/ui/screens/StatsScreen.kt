package com.example.yourhour.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.R
import com.example.yourhour.TimeMath
import com.example.yourhour.UsageUiState
import com.example.yourhour.ui.components.StatBarColumn
import com.example.yourhour.ui.components.StatCompareCard
import com.example.yourhour.ui.theme.CalmSage
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: UsageUiState,
    goalHours: Long,
    listState: LazyListState,
    onRefresh: () -> Unit
) {
    val totalTime = state.totalTodayMillis
    val mostUsedApp = state.appUsageList.firstOrNull()
    val yearlyHours = TimeUnit.MILLISECONDS.toHours(state.yearlyMillis)
    val yearlyDays = yearlyHours / 24
    val yearlyRemH = yearlyHours % 24

    val bg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val primaryAccent = MaterialTheme.colorScheme.primary
    val goodColor = CalmSage
    val warnColor = MaterialTheme.colorScheme.error
    val secondaryAccent = MaterialTheme.colorScheme.secondary

    val weeklyAvg = if (state.weeklyData.isNotEmpty()) {
        state.weeklyData.map { it.hours }.average().toFloat()
    } else 0f
    val prevWeekAvg = if (state.prevWeekData.isNotEmpty()) {
        state.prevWeekData.map { it.hours }.average().toFloat()
    } else 0f

    val monthlyAvg = if (state.monthlyData.isNotEmpty()) {
        state.monthlyData.map { it.hours }.average().toFloat()
    } else 0f
    val prevMonthAvg = if (state.prevMonthData.isNotEmpty()) {
        state.prevMonthData.map { it.hours }.average().toFloat()
    } else 0f

    val todayHours = TimeMath.millisToFractionalHours(totalTime)
    val yesterdayHours = state.yesterdayHours

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.stats_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Statistics",
                            tint = primaryAccent
                        )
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
            item(key = "today_summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.stats_today_summary),
                            fontSize = 10.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Total Time", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = TimeMath.formatDuration(totalTime),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Most Used", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = mostUsedApp?.appName?.take(12) ?: "N/A",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryAccent
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Apps Used", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "${state.appUsageList.size}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (TimeMath.isGoalExceeded(totalTime, goalHours)) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(warnColor.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Daily goal exceeded! Goal: ${goalHours}h",
                                    fontSize = 12.sp,
                                    color = warnColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            item(key = "weekly_compare") {
                StatCompareCard(
                    title = stringResource(R.string.stats_weekly_avg),
                    currentLabel = "This Week",
                    currentValue = weeklyAvg,
                    prevLabel = "Last Week",
                    prevValue = prevWeekAvg,
                    accentColor = primaryAccent,
                    goodColor = goodColor,
                    warnColor = warnColor,
                    cardBg = cardBg
                )
            }

            item(key = "today_vs_yesterday") {
                val hasYesterday = yesterdayHours > 0f
                val diffPct = if (hasYesterday) {
                    ((todayHours - yesterdayHours) / yesterdayHours * 100f).toInt()
                } else 0

                val (badgeText, badgeColor, subtitle) = when {
                    !hasYesterday -> Triple("No data", Color.Gray, "No yesterday baseline")
                    diffPct > 0 -> Triple("▲ ${diffPct}%", warnColor, "vs yesterday")
                    diffPct < 0 -> Triple("▼ ${-diffPct}%", goodColor, "vs yesterday")
                    else -> Triple("0%", primaryAccent, "Same as yesterday")
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.stats_today_vs_yesterday),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            val maxVal = maxOf(todayHours, yesterdayHours, 1f)
                            StatBarColumn(
                                label = "Today",
                                hours = todayHours,
                                maxHours = maxVal,
                                color = if (hasYesterday && diffPct > 0) warnColor else goodColor
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatBarColumn("Yesterday", yesterdayHours, maxVal, primaryAccent)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Today: ${TimeMath.formatFractionalHours(todayHours)}",
                                fontSize = 11.sp,
                                color = badgeColor
                            )
                            Text(
                                text = "Yesterday: ${TimeMath.formatFractionalHours(yesterdayHours)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "monthly_compare") {
                StatCompareCard(
                    title = stringResource(R.string.stats_monthly_avg),
                    currentLabel = "This Month",
                    currentValue = monthlyAvg,
                    prevLabel = "Last Month",
                    prevValue = prevMonthAvg,
                    accentColor = secondaryAccent,
                    goodColor = goodColor,
                    warnColor = warnColor,
                    cardBg = cardBg
                )
            }

            item(key = "yearly_summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = primaryAccent.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.stats_this_year),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("You spent", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            Text(
                                text = "$yearlyDays days & $yearlyRemH hours",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryAccent
                            )
                            Text(
                                text = " on your phone",
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Total: $yearlyHours hours",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "day_breakdown") {
                val breakdown = state.dayBreakdown
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(R.string.stats_breakdown),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            BreakdownColumn("🌅", "Morning", "4:45–11am", breakdown.morningMillis, primaryAccent)
                            BreakdownColumn("☀️", "Afternoon", "11am–6pm", breakdown.afternoonMillis, secondaryAccent)
                            BreakdownColumn("🌙", "Night", "6pm–4:45am", breakdown.nightMillis, goodColor)
                        }
                    }
                }
            }

            item(key = "stats_bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BreakdownColumn(
    emoji: String,
    label: String,
    timeRange: String,
    millis: Long,
    color: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 22.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = timeRange,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = TimeMath.formatDuration(millis),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = color
        )
    }
}
