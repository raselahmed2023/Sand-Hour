package com.example.yourhour.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.AppSettingsState
import com.example.yourhour.AppUsageInfo
import com.example.yourhour.ChallengeDayStatus
import com.example.yourhour.ChallengeUiItem
import com.example.yourhour.R
import com.example.yourhour.TimeMath
import com.example.yourhour.ui.components.AppIconAvatar
import com.example.yourhour.ui.theme.CalmSage
import com.example.yourhour.ui.theme.CozyWarning
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    appUsageList: List<AppUsageInfo>,
    totalUsedMillis: Long,
    savedGoalHours: Long,
    draftGoalHours: Long,
    appLimits: Map<String, Long>,
    challenges: List<ChallengeUiItem>,
    appSettings: AppSettingsState,
    hasOverlayPermission: Boolean,
    listState: LazyListState,
    onDraftGoalChange: (Long) -> Unit,
    onSaveGoal: () -> Unit,
    onSaveAppLimit: (packageName: String, appName: String, minutes: Long) -> Unit,
    onClearAppLimit: (packageName: String, appName: String) -> Unit,
    onToggleChallenge: (String) -> Unit,
    onCheckInChallenge: (String) -> Unit,
    onToggleMindfulPause: (Boolean) -> Unit,
    onToggleFloatingPill: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val primaryAccent = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    val warnOrange = CozyWarning
    val dangerRed = MaterialTheme.colorScheme.error

    val hasUnsavedChanges = draftGoalHours != savedGoalHours
    val remainMillis = TimeMath.remainingMillis(totalUsedMillis, draftGoalHours)
    val pctOfGoal = TimeMath.clampedGoalPercent(totalUsedMillis, draftGoalHours)
    val animatedArcSweep by animateFloatAsState(
        targetValue = (180f * (pctOfGoal / 100f)).coerceIn(0f, 180f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "goalArcSweep"
    )

    var showChallenges by remember { mutableStateOf(true) }
    val activeChallengesCount = challenges.count { it.state.isActive }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.goals_title),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = primaryAccent
                    )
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "daily_goal_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    primaryAccent.copy(alpha = 0.16f),
                                    cardBg
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = primaryAccent.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.goals_daily_label),
                                fontSize = 10.sp,
                                letterSpacing = 2.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                            if (hasUnsavedChanges) {
                                Text(
                                    text = "Unsaved (Saved: ${savedGoalHours}h)",
                                    fontSize = 10.sp,
                                    color = warnOrange,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "$draftGoalHours",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 46.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    letterSpacing = (-1).sp
                                )
                                Text(
                                    text = "h",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = primaryAccent,
                                    modifier = Modifier.padding(bottom = 10.dp, start = 2.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(54.dp)
                                    .drawBehind {
                                        val arcSize = Size(
                                            size.width - 8.dp.toPx(),
                                            (size.height - 2.dp.toPx()) * 2
                                        )
                                        drawArc(
                                            color = primaryAccent.copy(alpha = 0.16f),
                                            startAngle = 180f,
                                            sweepAngle = 180f,
                                            useCenter = false,
                                            topLeft = Offset(4.dp.toPx(), 2.dp.toPx()),
                                            size = arcSize,
                                            style = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            brush = Brush.linearGradient(listOf(primaryAccent, secondaryAccent)),
                                            startAngle = 180f,
                                            sweepAngle = animatedArcSweep,
                                            useCenter = false,
                                            topLeft = Offset(4.dp.toPx(), 2.dp.toPx()),
                                            size = arcSize,
                                            style = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                ) {
                                    Text(
                                        text = "${draftGoalHours}h",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = primaryAccent
                                    )
                                    Text(
                                        text = "$pctOfGoal%",
                                        fontSize = 10.sp,
                                        color = if (pctOfGoal >= 100) dangerRed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                Triple(TimeMath.formatDuration(totalUsedMillis), "Used Today", primaryAccent),
                                Triple(TimeMath.formatDuration(remainMillis), "Remaining", dangerRed),
                                Triple("$pctOfGoal%", "Of Goal", secondaryAccent)
                            ).forEachIndexed { idx, (value, label, color) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = color)
                                    Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (idx < 2) {
                                    VerticalDivider(
                                        modifier = Modifier.height(28.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        GoalSlider(
                            goalHours = draftGoalHours,
                            onGoalChange = onDraftGoalChange,
                            accentPrimary = primaryAccent,
                            accentSecondary = secondaryAccent
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = onSaveGoal,
                            enabled = hasUnsavedChanges,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                text = if (hasUnsavedChanges) "Save Goal" else "Goal Saved (${savedGoalHours}h)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            item(key = "challenges_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.goals_challenges),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (activeChallengesCount > 0) {
                                "$activeChallengesCount active screen-time diet(s)"
                            } else {
                                stringResource(R.string.goals_challenges_subtitle)
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (showChallenges) "Hide" else "Show (${challenges.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showChallenges = !showChallenges }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (showChallenges) {
                items(challenges, key = { "challenge_${it.definition.id}" }) { item ->
                    Box(modifier = Modifier.animateItem()) {
                        ChallengeCard(
                            item = item,
                            cardBg = cardBg,
                            primaryAccent = primaryAccent,
                            secondaryAccent = secondaryAccent,
                            sageColor = CalmSage,
                            dangerColor = dangerRed,
                            onToggle = { onToggleChallenge(item.definition.id) },
                            onCheckIn = { onCheckInChallenge(item.definition.id) }
                        )
                    }
                }
            }

            item(key = "overlay_controls_card") {
                OverlayControlsCard(
                    appSettings = appSettings,
                    hasOverlayPermission = hasOverlayPermission,
                    cardBg = cardBg,
                    primaryAccent = primaryAccent,
                    secondaryAccent = secondaryAccent,
                    warnColor = warnOrange,
                    onToggleMindfulPause = onToggleMindfulPause,
                    onToggleFloatingPill = onToggleFloatingPill,
                    onRequestOverlayPermission = onRequestOverlayPermission
                )
            }

            item(key = "app_limits_header") {
                Column(modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
                    Text(
                        text = stringResource(R.string.goals_app_limits),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.goals_app_limits_subtitle),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(appUsageList, key = { "limit_${it.packageName}" }) { app ->
                Box(modifier = Modifier.animateItem()) {
                    AppLimitRow(
                        app = app,
                        limitMinutes = appLimits[app.packageName] ?: 0L,
                        cardBg = cardBg,
                        defaultAccent = primaryAccent,
                        nearColor = warnOrange,
                        overColor = dangerRed,
                        onSaveLimit = { minutes -> onSaveAppLimit(app.packageName, app.appName, minutes) },
                        onClearLimit = { onClearAppLimit(app.packageName, app.appName) }
                    )
                }
            }

            item(key = "goals_bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GoalSlider(
    goalHours: Long,
    onGoalChange: (Long) -> Unit,
    accentPrimary: Color,
    accentSecondary: Color
) {
    val hours = (1L..10L).toList()
    val currentIdx = hours.indexOfFirst { it == goalHours }.coerceAtLeast(0)
    val pct = currentIdx.toFloat() / (hours.size - 1)

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(pct)
                    .height(6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(accentPrimary, accentSecondary)))
            )
            Slider(
                value = currentIdx.toFloat(),
                onValueChange = { value ->
                    val index = value.roundToInt().coerceIn(0, hours.lastIndex)
                    onGoalChange(hours[index])
                },
                valueRange = 0f..(hours.size - 1).toFloat(),
                steps = hours.size - 2,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onPrimary,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            hours.forEachIndexed { idx, h ->
                Text(
                    text = "${h}h",
                    fontSize = 9.sp,
                    color = if (idx <= currentIdx) accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppLimitRow(
    app: AppUsageInfo,
    limitMinutes: Long,
    cardBg: Color,
    defaultAccent: Color,
    nearColor: Color,
    overColor: Color,
    onSaveLimit: (Long) -> Unit,
    onClearLimit: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }

    val usedMin = TimeUnit.MILLISECONDS.toMinutes(app.usageTime)
    val isOver = limitMinutes > 0L && usedMin >= limitMinutes
    val isNear = limitMinutes > 0L && !isOver && usedMin * 100L >= limitMinutes * 80L
    val progress = if (limitMinutes > 0L) (usedMin.toFloat() / limitMinutes).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "limitBarProgress"
    )

    val accentStatus = when {
        isOver -> overColor
        isNear -> nearColor
        else -> defaultAccent
    }
    val rowBorder = if (isOver || isNear) {
        accentStatus.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(if (isOver) overColor.copy(alpha = 0.08f) else cardBg)
            .border(1.dp, rowBorder, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isOver || isNear) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .background(accentStatus, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        AppIconAvatar(
            packageName = app.packageName,
            appName = app.appName,
            accentColor = defaultAccent,
            size = 38.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = buildString {
                    append("Used: ")
                    append(TimeMath.formatDuration(app.usageTime))
                    if (limitMinutes > 0L) append(" · Limit: ${limitMinutes}m")
                },
                fontSize = 10.sp,
                color = if (isOver || isNear) accentStatus else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (limitMinutes > 0L) {
                Spacer(modifier = Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = accentStatus,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, accentStatus.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .background(accentStatus.copy(alpha = 0.1f))
                .clickable {
                    inputText = if (limitMinutes > 0L) limitMinutes.toString() else ""
                    showDialog = true
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (limitMinutes > 0L) "Edit" else "Set Limit",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentStatus
            )
        }
    }

    if (showDialog) {
        val parsedMinutes = inputText.toLongOrNull() ?: 0L
        AlertDialog(
            onDismissRequest = {
                inputText = ""
                showDialog = false
            },
            title = { Text("Limit for ${app.appName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Daily usage limit in minutes:")
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { raw -> inputText = raw.filter { it.isDigit() }.take(4) },
                        label = { Text("Minutes (e.g. 45)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedMinutes > 0L,
                    onClick = {
                        onSaveLimit(parsedMinutes)
                        inputText = ""
                        showDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (limitMinutes > 0L) {
                        TextButton(onClick = {
                            onClearLimit()
                            inputText = ""
                            showDialog = false
                        }) {
                            Text("Remove", color = overColor)
                        }
                    }
                    TextButton(onClick = {
                        inputText = ""
                        showDialog = false
                    }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun ChallengeCard(
    item: ChallengeUiItem,
    cardBg: Color,
    primaryAccent: Color,
    secondaryAccent: Color,
    sageColor: Color,
    dangerColor: Color,
    onToggle: () -> Unit,
    onCheckIn: () -> Unit
) {
    val def = item.definition
    val st = item.state
    val statusColor = when (st.todayStatus) {
        ChallengeDayStatus.PASSED_TODAY -> sageColor
        ChallengeDayStatus.ON_TRACK -> secondaryAccent
        ChallengeDayStatus.MISSED_TODAY -> dangerColor
        ChallengeDayStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val progress = if (def.targetDays > 0) {
        (st.currentStreak.coerceAtMost(def.targetDays).toFloat() / def.targetDays).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "challengeProgress_${def.id}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(if (st.isActive) statusColor.copy(alpha = 0.08f) else cardBg)
            .border(
                width = 1.dp,
                color = if (st.isActive) statusColor.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(15.dp)
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(def.emoji, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = def.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = def.description,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (st.isActive) statusColor.copy(alpha = 0.18f) else primaryAccent.copy(alpha = 0.16f)
                    )
                    .border(
                        1.dp,
                        if (st.isActive) statusColor.copy(alpha = 0.45f) else primaryAccent.copy(alpha = 0.35f),
                        RoundedCornerShape(18.dp)
                    )
                    .clickable { onToggle() }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (st.isActive) "Active" else "Join",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (st.isActive) statusColor else primaryAccent
                )
            }
        }

        if (st.isActive || st.completedCount > 0 || st.bestStreak > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.todayDetail,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = statusColor
                    )
                    val meta = buildString {
                        append("Streak: ${st.currentStreak}/${def.targetDays}d")
                        if (st.bestStreak > 0) append(" · Best: ${st.bestStreak}d")
                        if (st.completedCount > 0) append(" · Completed: ${st.completedCount}×")
                    }
                    Text(
                        text = meta,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (st.isActive && def.supportsManualCheckIn && st.todayStatus != ChallengeDayStatus.PASSED_TODAY) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(sageColor.copy(alpha = 0.18f))
                            .border(1.dp, sageColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .clickable { onCheckIn() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Check In",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = sageColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayControlsCard(
    appSettings: AppSettingsState,
    hasOverlayPermission: Boolean,
    cardBg: Color,
    primaryAccent: Color,
    secondaryAccent: Color,
    warnColor: Color,
    onToggleMindfulPause: (Boolean) -> Unit,
    onToggleFloatingPill: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MINDFUL BOUNDARIES",
                        fontSize = 10.sp,
                        letterSpacing = 1.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Breathing Pause & Floating Pill",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!hasOverlayPermission) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(warnColor.copy(alpha = 0.16f))
                            .clickable { onRequestOverlayPermission() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Enable Overlay",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = warnColor
                        )
                    }
                }
            }

            if (!hasOverlayPermission && (appSettings.mindfulPauseEnabled || appSettings.floatingPillEnabled)) {
                Text(
                    text = "Display over other apps isn't granted yet — falling back to gentle notification alerts.",
                    fontSize = 11.sp,
                    color = warnColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Take a Breath Pause",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Calm breathing ring when a limited app exceeds its limit",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = appSettings.mindfulPauseEnabled && hasOverlayPermission,
                    onCheckedChange = onToggleMindfulPause,
                    colors = SwitchDefaults.colors(checkedTrackColor = primaryAccent)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Floating Timer Pill",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Draggable session pill (sand → amber → terracotta red)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = appSettings.floatingPillEnabled && hasOverlayPermission,
                    onCheckedChange = onToggleFloatingPill,
                    colors = SwitchDefaults.colors(checkedTrackColor = secondaryAccent)
                )
            }
        }
    }
}
