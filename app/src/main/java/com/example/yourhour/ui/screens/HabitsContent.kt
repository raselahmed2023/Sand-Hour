package com.example.yourhour.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.CustomHabit
import com.example.yourhour.PrayerTimesCalculator
import com.example.yourhour.PrayerUiState
import com.example.yourhour.R
import com.example.yourhour.ui.theme.CalmSage
import com.example.yourhour.ui.theme.WarmSand
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

@Composable
fun HabitsContent(
    morningHabits: List<CustomHabit>,
    customHabits: List<CustomHabit>,
    prayers: List<String>,
    prayerUiState: PrayerUiState,
    doneStates: Map<String, Boolean>,
    streaks: Map<String, Int>,
    currentDate: LocalDate,
    listState: LazyListState,
    showAddDialog: Boolean,
    onShowAddDialog: (Boolean) -> Unit,
    onToggleHabit: (String) -> Unit,
    onTogglePrayer: (String) -> Unit,
    onOpenPrayerSettings: () -> Unit,
    onAddCustomHabit: (emoji: String, name: String) -> Unit,
    onDeleteCustomHabit: (String) -> Unit
) {
    val primaryAccent = MaterialTheme.colorScheme.primary
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val doneColor = CalmSage
    val dangerColor = MaterialTheme.colorScheme.error

    val allTrackedKeys = morningHabits.map { it.key } +
        customHabits.map { it.key } +
        prayers.map { "prayer_$it" }
    val completedCount = allTrackedKeys.count { doneStates[it] == true }
    val totalCount = allTrackedKeys.size
    val overallProgress = if (totalCount > 0) completedCount / totalCount.toFloat() else 0f
    val animatedOverallProgress by animateFloatAsState(
        targetValue = overallProgress,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "overallHabitsProgress"
    )

    val prayerDoneCount = prayers.count { doneStates["prayer_$it"] == true }
    val prayerProgress = if (prayers.isNotEmpty()) prayerDoneCount / prayers.size.toFloat() else 0f
    val animatedPrayerProgress by animateFloatAsState(
        targetValue = prayerProgress,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "prayerProgress"
    )

    var newHabitEmoji by remember { mutableStateOf("⭐") }
    var newHabitName by remember { mutableStateOf("") }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "habits_progress_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(64.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { animatedOverallProgress },
                            modifier = Modifier.size(64.dp),
                            strokeWidth = 5.dp,
                            color = primaryAccent,
                            trackColor = trackColor
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$completedCount/$totalCount",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryAccent
                            )
                            Text("done", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Today's Discipline",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { animatedOverallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = primaryAccent,
                            trackColor = trackColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val dayName = currentDate.dayOfWeek.getDisplayName(
                            DateTextStyle.FULL,
                            Locale.getDefault()
                        )
                        val pct = if (totalCount > 0) (completedCount * 100 / totalCount) else 0
                        Text(
                            text = "$pct% completed (Habits & Prayers) · $dayName",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "prayer_tracker_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🕌 Prayer Tracker",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$prayerDoneCount / ${prayers.size}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { animatedPrayerProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = primaryAccent,
                        trackColor = trackColor
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        prayers.forEach { prayer ->
                            val isDone = doneStates["prayer_$prayer"] == true
                            val prayerTime = prayerUiState.schedule?.timesByName?.get(prayer)
                            val isNext = prayerUiState.nextPrayer?.prayerName == prayer &&
                                prayerUiState.nextPrayer?.isTomorrow == false
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = { onTogglePrayer(prayer) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(
                                            color = when {
                                                isDone -> primaryAccent.copy(alpha = 0.25f)
                                                isNext -> WarmSand.copy(alpha = 0.16f)
                                                else -> trackColor
                                            },
                                            shape = CircleShape
                                        )
                                ) {
                                    Text(if (isDone) "✅" else "🕌", fontSize = 20.sp)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = prayer,
                                    fontSize = 10.sp,
                                    color = when {
                                        isDone -> primaryAccent
                                        isNext -> WarmSand
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (isDone || isNext) FontWeight.Bold else FontWeight.Normal
                                )
                                if (prayerTime != null) {
                                    Text(
                                        text = PrayerTimesCalculator.formatCompactTime(prayerTime),
                                        fontSize = 9.sp,
                                        color = if (isNext) WarmSand else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }

                    prayerUiState.nextPrayer?.let { next ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(WarmSand.copy(alpha = 0.12f))
                                .clickable { onOpenPrayerSettings() }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Next: ${next.prayerName} · ${next.formattedTime()} (in ${next.formattedCountdown()})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WarmSand
                                )
                                val madhab = if (prayerUiState.hanafiAsr) "Hanafi" else "Shafi"
                                Text(
                                    text = if (prayerUiState.cityChosen) {
                                        "${prayerUiState.cityName} · ${prayerUiState.methodName} · $madhab"
                                    } else {
                                        "Times for ${prayerUiState.cityName} · tap to set your city"
                                    },
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "City",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryAccent
                            )
                        }
                    }
                }
            }
        }

        item(key = "morning_header") {
            Text(
                text = "Morning Routine",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(morningHabits, key = { "morning_${it.key}" }) { habit ->
            Box(modifier = Modifier.animateItem()) {
                HabitRowCard(
                    habit = habit,
                    isDone = doneStates[habit.key] == true,
                    streak = streaks[habit.key] ?: 0,
                    canDelete = false,
                    cardBg = cardBg,
                    trackColor = trackColor,
                    accentColor = primaryAccent,
                    doneColor = doneColor,
                    dangerColor = dangerColor,
                    onToggle = { onToggleHabit(habit.key) },
                    onDelete = {}
                )
            }
        }

        item(key = "custom_habits_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daily Habits",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(primaryAccent.copy(alpha = 0.16f))
                        .border(1.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .clickable { onShowAddDialog(true) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "+ Add Habit",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryAccent
                    )
                }
            }
        }

        if (customHabits.isEmpty()) {
            item(key = "empty_custom_habits") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.life_empty_habits),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(customHabits, key = { "custom_${it.key}" }) { habit ->
                Box(modifier = Modifier.animateItem()) {
                    HabitRowCard(
                        habit = habit,
                        isDone = doneStates[habit.key] == true,
                        streak = streaks[habit.key] ?: 0,
                        canDelete = true,
                        cardBg = cardBg,
                        trackColor = trackColor,
                        accentColor = primaryAccent,
                        doneColor = doneColor,
                        dangerColor = dangerColor,
                        onToggle = { onToggleHabit(habit.key) },
                        onDelete = { onDeleteCustomHabit(habit.key) }
                    )
                }
            }
        }

        item(key = "habits_bottom_spacer") {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAddDialog) {
        val emojiOptions = listOf("⭐", "🏃", "💧", "🎯", "🧘", "📚", "🎵", "🍎", "💊", "🛌", "✏️", "🌿")
        AlertDialog(
            onDismissRequest = {
                newHabitName = ""
                newHabitEmoji = "⭐"
                onShowAddDialog(false)
            },
            title = { Text("Add New Habit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Choose emoji:")
                    emojiOptions.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (newHabitEmoji == emoji) {
                                                primaryAccent.copy(alpha = 0.28f)
                                            } else {
                                                trackColor
                                            }
                                        )
                                        .clickable { newHabitEmoji = emoji },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(emoji, fontSize = 18.sp)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newHabitName,
                        onValueChange = { newHabitName = it },
                        label = { Text("Habit name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newHabitName.isNotBlank(),
                    onClick = {
                        onAddCustomHabit(newHabitEmoji, newHabitName)
                        newHabitName = ""
                        newHabitEmoji = "⭐"
                        onShowAddDialog(false)
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    newHabitName = ""
                    newHabitEmoji = "⭐"
                    onShowAddDialog(false)
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HabitRowCard(
    habit: CustomHabit,
    isDone: Boolean,
    streak: Int,
    canDelete: Boolean,
    cardBg: Color,
    trackColor: Color,
    accentColor: Color,
    doneColor: Color,
    dangerColor: Color,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val animatedBg by animateColorAsState(
        targetValue = if (isDone) doneColor.copy(alpha = 0.12f) else cardBg,
        animationSpec = tween(250),
        label = "habitCardBg"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (isDone) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "habitCheckScale"
    )
    val animatedStreakProgress by animateFloatAsState(
        targetValue = (streak / 30f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "habitStreakBar"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = animatedBg),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(14.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = if (isDone) doneColor.copy(alpha = 0.22f) else trackColor,
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isDone) "✅" else habit.emoji, fontSize = 20.sp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = habit.name,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        style = TextStyle(
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "🔥 $streak day streak",
                        fontSize = 11.sp,
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { animatedStreakProgress },
                        modifier = Modifier
                            .width(120.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = if (isDone) doneColor else accentColor.copy(alpha = 0.7f),
                        trackColor = trackColor
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canDelete) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(dangerColor.copy(alpha = 0.14f))
                            .clickable { onDelete() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🗑", fontSize = 14.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isDone) doneColor.copy(alpha = 0.28f) else trackColor)
                        .border(
                            1.dp,
                            if (isDone) doneColor else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onToggle() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isDone) "✓" else "",
                        fontSize = 17.sp,
                        color = doneColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
