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
import java.time.LocalDate
import com.example.yourhour.ui.components.BedtimeSettingsDialog
import com.example.yourhour.ui.components.MonitoringStatusDialog
import com.example.yourhour.ui.components.OverlayPrivacyDialog
import com.example.yourhour.ui.components.PrayerSettingsDialog
import com.example.yourhour.ui.components.SettingsDialog
import com.example.yourhour.ui.screens.*
import com.example.yourhour.ui.theme.SandHourTheme
import com.example.yourhour.widgets.WidgetIntentFactory

class MainActivity : ComponentActivity() {
    private var viewModelRef: SandHourViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[SandHourViewModel::class.java]
        viewModelRef = viewModel
        // Skip a recreated activity and a relaunch from Recents: both replay the original intent, which
        // would jump tabs or start a focus session again.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) {
            handleIntentAction(intent, viewModel)
        }
        setContent {
            SandHourTheme {
                SandHourApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModelRef?.let { handleIntentAction(intent, it) }
    }

    private fun handleIntentAction(intent: Intent?, viewModel: SandHourViewModel) {
        if (intent == null) return
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_TOMORROW_TOP3, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_TOMORROW_TOP3)
            viewModel.openTomorrowTop3Planner()
            return
        }
        val tabName = intent.getStringExtra(WidgetIntentFactory.EXTRA_OPEN_TAB)
        val autoStartFocus = intent.getBooleanExtra(WidgetIntentFactory.EXTRA_AUTO_START_FOCUS, false)
        val lifeSection = intent.getStringExtra(WidgetIntentFactory.EXTRA_LIFE_SECTION)
        if (tabName != null || autoStartFocus) {
            intent.removeExtra(WidgetIntentFactory.EXTRA_OPEN_TAB)
            intent.removeExtra(WidgetIntentFactory.EXTRA_AUTO_START_FOCUS)
            intent.removeExtra(WidgetIntentFactory.EXTRA_LIFE_SECTION)
            viewModel.handleWidgetNavigation(tabName, autoStartFocus, lifeSection)
        }
    }
}

@Composable
fun SandHourApp(viewModel: SandHourViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasUsagePermission by viewModel.hasUsagePermission.collectAsState()
    val hasNotifPermission by viewModel.hasNotificationPermission.collectAsState()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val lifeSection by viewModel.lifeSection.collectAsState()

    val usageState by viewModel.usageState.collectAsState()
    val savedGoalHours by viewModel.savedGoalHours.collectAsState()
    val draftGoalHours by viewModel.draftGoalHours.collectAsState()
    val appLimits by viewModel.appLimits.collectAsState()
    val limitableApps by viewModel.limitableApps.collectAsState()

    val customHabits by viewModel.customHabits.collectAsState()
    val habitDoneStates by viewModel.habitDoneStates.collectAsState()
    val habitStreaks by viewModel.habitStreaks.collectAsState()
    val currentDate by viewModel.currentDate.collectAsState()

    val focusState by viewModel.focusState.collectAsState()
    val todos by viewModel.todos.collectAsState()
    val challenges by viewModel.challenges.collectAsState()
    val todayMood by viewModel.todayMood.collectAsState()
    val moodInsight by viewModel.moodInsight.collectAsState()
    val prayerUiState by viewModel.prayerUiState.collectAsState()
    val isBedtimeActive by viewModel.isBedtimeActive.collectAsState()
    val showTomorrowTop3Dialog by viewModel.showTomorrowTop3Dialog.collectAsState()

    val bedtimeWindowLabel = remember(appSettings) {
        BedtimeLogic.formatWindow(
            appSettings.bedtimeStartHour,
            appSettings.bedtimeStartMinute,
            appSettings.bedtimeEndHour,
            appSettings.bedtimeEndMinute
        )
    }

    var askedNotificationOnce by rememberSaveable { mutableStateOf(false) }
    var showMonitoringDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showOverlayPrivacyDialog by remember { mutableStateOf(false) }
    var showPrayerSettingsDialog by remember { mutableStateOf(false) }
    var showBedtimeSettingsDialog by remember { mutableStateOf(false) }

    val handleMindfulPauseToggle: (Boolean) -> Unit = { enabled ->
        if (enabled && !hasOverlayPermission) {
            viewModel.setPendingOverlayFeature("pause")
            showOverlayPrivacyDialog = true
        } else {
            viewModel.setMindfulPauseEnabled(enabled)
        }
    }

    val handleFloatingPillToggle: (Boolean) -> Unit = { enabled ->
        if (enabled && !hasOverlayPermission) {
            viewModel.setPendingOverlayFeature("pill")
            showOverlayPrivacyDialog = true
        } else {
            viewModel.setFloatingPillEnabled(enabled)
        }
    }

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

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreBackup(uri)
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsvStats(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                Lifecycle.Event.ON_STOP -> viewModel.onAppStopped()
                else -> Unit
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
                PermissionUtils.openSettingsSafely(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            onOpenAppInfo = {
                PermissionUtils.openSettingsSafely(context, PermissionUtils.createAppInfoIntent(context))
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
                    todayMood = todayMood,
                    isBedtimeActive = isBedtimeActive,
                    bedtimeWindowLabel = bedtimeWindowLabel,
                    listState = homeListState,
                    onSelectDay = viewModel::selectHomeDay,
                    onToggleShowAllApps = viewModel::toggleShowAllHomeApps,
                    onSaveMood = viewModel::saveTodayMood,
                    onPlanTomorrowTop3 = viewModel::openTomorrowTop3Planner,
                    onOpenNotifications = { showMonitoringDialog = true },
                    onOpenSettings = { showSettingsDialog = true }
                )
                AppTab.STATS -> StatsScreen(
                    state = usageState,
                    goalHours = savedGoalHours,
                    todayMood = todayMood,
                    moodInsight = moodInsight,
                    listState = statsListState,
                    onRefresh = viewModel::refreshUsageStats,
                    onToggleFullTimeline = viewModel::toggleShowFullTimeline,
                    onSaveMood = viewModel::saveTodayMood
                )
                AppTab.GOALS -> GoalsScreen(
                    appUsageList = limitableApps,
                    totalUsedMillis = usageState.totalTodayMillis,
                    savedGoalHours = savedGoalHours,
                    draftGoalHours = draftGoalHours,
                    appLimits = appLimits,
                    challenges = challenges,
                    appSettings = appSettings,
                    hasOverlayPermission = hasOverlayPermission,
                    listState = goalsListState,
                    onDraftGoalChange = viewModel::updateDraftGoalHours,
                    onSaveGoal = viewModel::saveDailyGoal,
                    onSaveAppLimit = viewModel::saveAppLimit,
                    onClearAppLimit = viewModel::clearAppLimit,
                    onToggleChallenge = viewModel::toggleChallenge,
                    onCheckInChallenge = viewModel::markChallengeTodayDone,
                    onToggleMindfulPause = handleMindfulPauseToggle,
                    onToggleFloatingPill = handleFloatingPillToggle,
                    onRequestOverlayPermission = {
                        viewModel.setPendingOverlayFeature(null)
                        showOverlayPrivacyDialog = true
                    }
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
                    prayerUiState = prayerUiState,
                    habitDoneStates = habitDoneStates,
                    habitStreaks = habitStreaks,
                    currentDate = currentDate,
                    habitsListState = habitsListState,
                    onToggleHabit = viewModel::toggleHabit,
                    onTogglePrayer = viewModel::togglePrayer,
                    onOpenPrayerSettings = { showPrayerSettingsDialog = true },
                    onAddCustomHabit = viewModel::addCustomHabit,
                    onDeleteCustomHabit = viewModel::deleteCustomHabit,
                    todos = todos,
                    todosListState = todosListState,
                    isBedtimeActive = isBedtimeActive,
                    bedtimeWindowLabel = bedtimeWindowLabel,
                    showTomorrowTop3Dialog = showTomorrowTop3Dialog,
                    onOpenTomorrowTop3Dialog = viewModel::openTomorrowTop3Planner,
                    onDismissTomorrowTop3Dialog = viewModel::dismissTomorrowTop3Planner,
                    onAddTomorrowTop3 = viewModel::addTomorrowTop3Todos,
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
                PermissionUtils.openSettingsSafely(context, intent)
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
                PermissionUtils.openSettingsSafely(context, intent)
            }
        } else {
            null
        }

        SettingsDialog(
            appSettings = appSettings,
            hasOverlayPermission = hasOverlayPermission,
            onToggleMindfulPause = handleMindfulPauseToggle,
            onToggleFloatingPill = handleFloatingPillToggle,
            onOpenOverlaySettings = {
                viewModel.setPendingOverlayFeature(null)
                showOverlayPrivacyDialog = true
            },
            onOpenPrayerSettings = { showPrayerSettingsDialog = true },
            onOpenBedtimeSettings = { showBedtimeSettingsDialog = true },
            onExportJsonBackup = {
                backupExportLauncher.launch("sandhour-backup-${LocalDate.now()}.json")
            },
            onRestoreJsonBackup = {
                backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onExportCsvStats = {
                csvExportLauncher.launch("sandhour-stats-${LocalDate.now()}.csv")
            },
            onOpenUsageAccess = {
                PermissionUtils.openSettingsSafely(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
            onOpenExactAlarmSettings = openExactAlarm,
            onRefreshUsage = viewModel::refreshUsageStats,
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showPrayerSettingsDialog) {
        PrayerSettingsDialog(
            appSettings = appSettings,
            onSave = viewModel::updatePrayerSettings,
            onDismiss = { showPrayerSettingsDialog = false }
        )
    }

    if (showBedtimeSettingsDialog) {
        BedtimeSettingsDialog(
            appSettings = appSettings,
            onSave = viewModel::updateBedtimeSettings,
            onDismiss = { showBedtimeSettingsDialog = false }
        )
    }

    if (showOverlayPrivacyDialog) {
        OverlayPrivacyDialog(
            onOpenOverlaySettings = {
                showOverlayPrivacyDialog = false
                PermissionUtils.openSettingsSafely(context, PermissionUtils.createOverlaySettingsIntent(context))
            },
            onContinueWithoutOverlay = {
                viewModel.setPendingOverlayFeature(null)
                showOverlayPrivacyDialog = false
            }
        )
    }
}
