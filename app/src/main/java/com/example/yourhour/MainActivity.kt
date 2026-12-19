package com.example.yourhour

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.yourhour.ui.components.MonitoringStatusDialog
import com.example.yourhour.ui.components.SettingsDialog
import com.example.yourhour.ui.screens.*
import com.example.yourhour.ui.theme.YourHourTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[YourHourViewModel::class.java]
        setContent {
            YourHourTheme {
                YourHourApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun YourHourApp(viewModel: YourHourViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasUsagePermission by viewModel.hasUsagePermission.collectAsState()
    val hasNotifPermission by viewModel.hasNotificationPermission.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val lifeSection by viewModel.lifeSection.collectAsState()

    val usageState by viewModel.usageState.collectAsState()
    val savedGoalHours by viewModel.savedGoalHours.collectAsState()
    val draftGoalHours by viewModel.draftGoalHours.collectAsState()
    val appLimits by viewModel.appLimits.collectAsState()

    val customHabits by viewModel.customHabits.collectAsState()
    val habitDoneStates by viewModel.habitDoneStates.collectAsState()
    val habitStreaks by viewModel.habitStreaks.collectAsState()
    val currentDate by viewModel.currentDate.collectAsState()

    val focusState by viewModel.focusState.collectAsState()
    val todos by viewModel.todos.collectAsState()

    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }
    var showMonitoringDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    val goalsListState = rememberLazyListState()
    val habitsListState = rememberLazyListState()
    val todosListState = rememberLazyListState()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.updateNotificationPermission(granted)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(hasUsagePermission) {
        if (hasUsagePermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotifPermission &&
            !askedNotificationOnce
        ) {
            askedNotificationOnce = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (!hasUsagePermission) {
        PermissionScreen(
            onGrantPermission = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                val tabs = listOf(
                    Triple(AppTab.HOME, Icons.Default.Home, R.string.tab_home),
                    Triple(AppTab.STATS, Icons.Default.BarChart, R.string.tab_stats),
                    Triple(AppTab.GOALS, Icons.Default.Flag, R.string.tab_goals),
                    Triple(AppTab.FOCUS, Icons.Default.Timer, R.string.tab_focus),
                    Triple(AppTab.LIFE, Icons.Default.Favorite, R.string.tab_life)
                )
                tabs.forEach { (tab, icon, labelRes) ->
                    val label = stringResource(labelRes)
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.padding(innerPadding),
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 28 })
                    .togetherWith(fadeOut(tween(150)))
            },
            label = "mainTabTransition"
        ) { tab ->
            when (tab) {
                AppTab.HOME -> HomeScreen(
                    state = usageState,
                    listState = homeListState,
                    onSelectDay = viewModel::selectHomeDay,
                    onToggleShowAllApps = viewModel::toggleShowAllHomeApps,
                    onOpenNotifications = { showMonitoringDialog = true },
                    onOpenSettings = { showSettingsDialog = true }
                )
                AppTab.STATS -> StatsScreen(
                    state = usageState,
                    goalHours = savedGoalHours,
                    listState = statsListState,
                    onRefresh = viewModel::refreshUsageStats
                )
                AppTab.GOALS -> GoalsScreen(
                    appUsageList = usageState.appUsageList,
                    totalUsedMillis = usageState.totalTodayMillis,
                    savedGoalHours = savedGoalHours,
                    draftGoalHours = draftGoalHours,
                    appLimits = appLimits,
                    listState = goalsListState,
                    onDraftGoalChange = viewModel::updateDraftGoalHours,
                    onSaveGoal = viewModel::saveDailyGoal,
                    onSaveAppLimit = viewModel::saveAppLimit,
                    onClearAppLimit = viewModel::clearAppLimit
                )
                AppTab.FOCUS -> FocusScreen(
                    state = focusState,
                    onSelectSessionView = viewModel::setFocusSessionView,
                    onToggleRunning = viewModel::toggleFocusRunning,
                    onResetPhase = viewModel::resetFocusPhase,
                    onSkipPhase = viewModel::skipFocusPhase,
                    onResetCycle = viewModel::resetFocusCycle
                )
                AppTab.LIFE -> LifeScreen(
                    activeSection = lifeSection,
                    onSelectSection = viewModel::selectLifeSection,
                    morningHabits = viewModel.morningHabits,
                    customHabits = customHabits,
                    prayers = viewModel.prayers,
                    habitDoneStates = habitDoneStates,
                    habitStreaks = habitStreaks,
                    currentDate = currentDate,
                    habitsListState = habitsListState,
                    onToggleHabit = viewModel::toggleHabit,
                    onTogglePrayer = viewModel::togglePrayer,
                    onAddCustomHabit = viewModel::addCustomHabit,
                    onDeleteCustomHabit = viewModel::deleteCustomHabit,
                    todos = todos,
                    todosListState = todosListState,
                    onAddTodo = viewModel::addTodo,
                    onToggleTodoDone = viewModel::toggleTodoDone,
                    onDeleteTodo = viewModel::deleteTodo
                )
            }
        }
    }

    if (showMonitoringDialog) {
        MonitoringStatusDialog(
            hasNotificationPermission = hasNotifPermission,
            goalHours = savedGoalHours,
            activeLimitsCount = appLimits.size,
            onOpenNotificationSettings = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                context.startActivity(intent)
            },
            onResetAlertFlags = viewModel::resetTodayAlertFlags,
            onDismiss = { showMonitoringDialog = false }
        )
    }

    if (showSettingsDialog) {
        val openExactAlarm: (() -> Unit)? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            }
        } else {
            null
        }

        SettingsDialog(
            onOpenUsageAccess = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            onOpenExactAlarmSettings = openExactAlarm,
            onRefreshUsage = viewModel::refreshUsageStats,
            onDismiss = { showSettingsDialog = false }
        )
    }
}
