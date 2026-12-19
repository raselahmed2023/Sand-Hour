package com.example.yourhour.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.CustomHabit
import com.example.yourhour.LifeSection
import com.example.yourhour.PrayerUiState
import com.example.yourhour.R
import com.example.yourhour.TodoItem
import com.example.yourhour.ui.components.BedtimeWindDownCard
import com.example.yourhour.ui.components.TimePickerColumn
import com.example.yourhour.ui.theme.CalmSage
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeScreen(
    activeSection: LifeSection,
    onSelectSection: (LifeSection) -> Unit,
    morningHabits: List<CustomHabit>,
    customHabits: List<CustomHabit>,
    prayers: List<String>,
    prayerUiState: PrayerUiState,
    habitDoneStates: Map<String, Boolean>,
    habitStreaks: Map<String, Int>,
    currentDate: LocalDate,
    habitsListState: LazyListState,
    onToggleHabit: (String) -> Unit,
    onTogglePrayer: (String) -> Unit,
    onOpenPrayerSettings: () -> Unit,
    onAddCustomHabit: (emoji: String, name: String) -> Unit,
    onDeleteCustomHabit: (String) -> Unit,
    todos: List<TodoItem>,
    todosListState: LazyListState,
    isBedtimeActive: Boolean,
    bedtimeWindowLabel: String,
    showTomorrowTop3Dialog: Boolean,
    onOpenTomorrowTop3Dialog: () -> Unit,
    onDismissTomorrowTop3Dialog: () -> Unit,
    onAddTomorrowTop3: (List<String>) -> Unit,
    onAddTodo: (title: String, hour12: Int, minute: Int, amPm: String) -> Unit,
    onToggleTodoDone: (TodoItem) -> Unit,
    onDeleteTodo: (TodoItem) -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val primaryAccent = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.secondary

    var showAddHabitDialog by remember { mutableStateOf(false) }
    var showAddTodoDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.life_overline),
                            fontSize = 10.sp,
                            letterSpacing = 2.sp,
                            color = primaryAccent
                        )
                        Text(
                            text = stringResource(R.string.life_title),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)
            )
        },
        containerColor = bg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    .padding(4.dp)
            ) {
                LifeSection.entries.forEach { section ->
                    val selected = activeSection == section
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) primaryAccent else Color.Transparent)
                            .clickable { onSelectSection(section) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = section.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = activeSection,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    fadeIn(tween(200)).togetherWith(fadeOut(tween(150)))
                },
                label = "lifeSectionSwitch"
            ) { section ->
                when (section) {
                    LifeSection.HABITS -> HabitsContent(
                        morningHabits = morningHabits,
                        customHabits = customHabits,
                        prayers = prayers,
                        prayerUiState = prayerUiState,
                        doneStates = habitDoneStates,
                        streaks = habitStreaks,
                        currentDate = currentDate,
                        listState = habitsListState,
                        showAddDialog = showAddHabitDialog,
                        onShowAddDialog = { showAddHabitDialog = it },
                        onToggleHabit = onToggleHabit,
                        onTogglePrayer = onTogglePrayer,
                        onOpenPrayerSettings = onOpenPrayerSettings,
                        onAddCustomHabit = onAddCustomHabit,
                        onDeleteCustomHabit = onDeleteCustomHabit
                    )
                    LifeSection.TODOS -> TodosContent(
                        todos = todos,
                        listState = todosListState,
                        primaryAccent = primaryAccent,
                        secondaryAccent = secondaryAccent,
                        cardBg = cardBg,
                        isBedtimeActive = isBedtimeActive,
                        bedtimeWindowLabel = bedtimeWindowLabel,
                        onOpenTomorrowTop3 = onOpenTomorrowTop3Dialog,
                        showAddDialog = showAddTodoDialog,
                        onShowAddDialog = { showAddTodoDialog = it },
                        onAddTodo = onAddTodo,
                        onToggleTodoDone = onToggleTodoDone,
                        onDeleteTodo = onDeleteTodo
                    )
                }
            }
        }
    }

    if (showTomorrowTop3Dialog) {
        TomorrowTop3Dialog(
            onSaveTop3 = onAddTomorrowTop3,
            onDismiss = onDismissTomorrowTop3Dialog
        )
    }
}

@Composable
private fun TodosContent(
    todos: List<TodoItem>,
    listState: LazyListState,
    primaryAccent: Color,
    secondaryAccent: Color,
    cardBg: Color,
    isBedtimeActive: Boolean,
    bedtimeWindowLabel: String,
    onOpenTomorrowTop3: () -> Unit,
    showAddDialog: Boolean,
    onShowAddDialog: (Boolean) -> Unit,
    onAddTodo: (title: String, hour12: Int, minute: Int, amPm: String) -> Unit,
    onToggleTodoDone: (TodoItem) -> Unit,
    onDeleteTodo: (TodoItem) -> Unit
) {
    val doneColor = CalmSage
    val dangerColor = MaterialTheme.colorScheme.error

    var todoInput by remember { mutableStateOf("") }
    var selectedHour by remember { mutableStateOf(8) }
    var selectedMinute by remember { mutableStateOf(0) }
    var selectedAmPm by remember { mutableStateOf("AM") }

    fun resetTodoDialog() {
        todoInput = ""
        selectedHour = 8
        selectedMinute = 0
        selectedAmPm = "AM"
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isBedtimeActive) {
            item(key = "bedtime_winddown_life") {
                BedtimeWindDownCard(
                    windowLabel = bedtimeWindowLabel,
                    cardBg = cardBg,
                    onPlanTomorrowTop3 = onOpenTomorrowTop3
                )
            }
        }

        item(key = "todo_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Todo & Reminders",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(primaryAccent.copy(alpha = 0.16f))
                        .border(1.dp, primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .clickable {
                            resetTodoDialog()
                            onShowAddDialog(true)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "+ Add Task",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryAccent
                    )
                }
            }
        }

        if (todos.isEmpty()) {
            item(key = "todo_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("📋", fontSize = 32.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Text(
                        text = stringResource(R.string.life_empty_todos),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(todos, key = { it.id }) { todo ->
                val animatedTodoBg by animateColorAsState(
                    targetValue = if (todo.isDone) doneColor.copy(alpha = 0.09f) else cardBg,
                    animationSpec = tween(240),
                    label = "todoCardBg_${todo.id}"
                )
                val checkScale by animateFloatAsState(
                    targetValue = if (todo.isDone) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "todoCheckScale_${todo.id}"
                )
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(animatedTodoBg)
                        .border(
                            1.dp,
                            if (todo.isDone) doneColor.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(start = 0.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .background(
                                Brush.verticalGradient(
                                    if (todo.isDone) listOf(doneColor, doneColor)
                                    else listOf(primaryAccent, secondaryAccent)
                                ),
                                RoundedCornerShape(2.dp)
                            )
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("⏰", fontSize = 15.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todo.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (todo.isDone) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (todo.reminderTime.isNotBlank()) {
                            Text(
                                text = "🔔 ${todo.reminderTime}",
                                fontSize = 10.sp,
                                color = if (todo.isDone) doneColor else primaryAccent
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .graphicsLayer {
                                scaleX = checkScale
                                scaleY = checkScale
                            }
                            .clip(CircleShape)
                            .background(
                                if (todo.isDone) doneColor.copy(alpha = 0.24f)
                                else doneColor.copy(alpha = 0.1f)
                            )
                            .border(1.dp, doneColor.copy(alpha = 0.35f), CircleShape)
                            .clickable { onToggleTodoDone(todo) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (todo.isDone) "↺" else "✓", fontSize = 13.sp, color = doneColor)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(dangerColor.copy(alpha = 0.1f))
                            .border(1.dp, dangerColor.copy(alpha = 0.25f), CircleShape)
                            .clickable { onDeleteTodo(todo) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🗑", fontSize = 13.sp)
                    }
                }
            }
        }

        item(key = "todo_bottom_spacer") {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = {
                resetTodoDialog()
                onShowAddDialog(false)
            },
            shape = RoundedCornerShape(24.dp),
            title = { Text("New Task & Reminder", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = todoInput,
                        onValueChange = { todoInput = it },
                        label = { Text("What do you want to do?") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Text("Set Reminder", fontWeight = FontWeight.Bold, fontSize = 13.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimePickerColumn(
                            label = "Hour",
                            onUp = { selectedHour = if (selectedHour >= 12) 1 else selectedHour + 1 },
                            onDown = { selectedHour = if (selectedHour <= 1) 12 else selectedHour - 1 },
                            display = String.format(Locale.US, "%02d", selectedHour),
                            accent = primaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryAccent,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        TimePickerColumn(
                            label = "Min",
                            onUp = { selectedMinute = (selectedMinute + 1) % 60 },
                            onDown = { selectedMinute = if (selectedMinute <= 0) 59 else selectedMinute - 1 },
                            display = String.format(Locale.US, "%02d", selectedMinute),
                            accent = primaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("AM/PM", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(primaryAccent.copy(alpha = 0.16f))
                                    .border(1.dp, primaryAccent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .clickable { selectedAmPm = if (selectedAmPm == "AM") "PM" else "AM" }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = selectedAmPm,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = primaryAccent
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(primaryAccent.copy(alpha = 0.12f))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Reminder at %02d:%02d %s",
                                selectedHour,
                                selectedMinute,
                                selectedAmPm
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = todoInput.isNotBlank(),
                    onClick = {
                        onAddTodo(todoInput, selectedHour, selectedMinute, selectedAmPm)
                        resetTodoDialog()
                        onShowAddDialog(false)
                    }
                ) {
                    Text("Add Task")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    resetTodoDialog()
                    onShowAddDialog(false)
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TomorrowTop3Dialog(
    onSaveTop3: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var task1 by remember { mutableStateOf("") }
    var task2 by remember { mutableStateOf("") }
    var task3 by remember { mutableStateOf("") }
    val hasAny = task1.isNotBlank() || task2.isNotBlank() || task3.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("🌙 Tomorrow's Top 3", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Write up to 3 priorities for tomorrow so your mind can rest tonight. Morning reminders are scheduled at 8 AM, 10 AM, and 1 PM.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = task1,
                    onValueChange = { task1 = it },
                    label = { Text("Priority #1 (8:00 AM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = task2,
                    onValueChange = { task2 = it },
                    label = { Text("Priority #2 (10:00 AM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = task3,
                    onValueChange = { task3 = it },
                    label = { Text("Priority #3 (1:00 PM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = hasAny,
                onClick = { onSaveTop3(listOf(task1, task2, task3)) }
            ) {
                Text("Save Top 3")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
