package com.example.yourhour

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

enum class AppTab(val label: String) {
    HOME("Home"),
    STATS("Stats"),
    GOALS("Goals"),
    FOCUS("Focus"),
    LIFE("Life")
}

enum class LifeSection(val label: String) {
    HABITS("Habits & Prayer"),
    TODOS("To-Do & Reminders")
}

data class UsageUiState(
    val isLoading: Boolean = false,
    val appUsageList: List<AppUsageInfo> = emptyList(),
    val totalTodayMillis: Long = 0L,
    val weeklyData: List<DayUsagePoint> = emptyList(),
    val prevWeekData: List<DayUsagePoint> = emptyList(),
    val monthlyData: List<DayUsagePoint> = emptyList(),
    val prevMonthData: List<DayUsagePoint> = emptyList(),
    val yesterdayHours: Float = 0f,
    val yearlyMillis: Long = 0L,
    val dayBreakdown: DayBreakdown = DayBreakdown(0L, 0L, 0L),
    val selectedDayIndex: Int = 6,
    val showAllApps: Boolean = false
)

data class FocusUiState(
    val isSessionView: Boolean = true,
    val isWorkSession: Boolean = true,
    val isRunning: Boolean = false,
    val totalSeconds: Int = WORK_SECONDS,
    val remainingSeconds: Int = WORK_SECONDS,
    val sessionCount: Int = 0,
    val clockHours: String = "00",
    val clockMinutes: String = "00",
    val clockSeconds: String = "00",
    val dateLabel: String = ""
) {
    companion object {
        const val WORK_SECONDS = 25 * 60
        const val SHORT_BREAK_SECONDS = 5 * 60
        const val LONG_BREAK_SECONDS = 15 * 60
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class YourHourViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val goalManager = GoalManager(appContext)
    private val limitManager = AppLimitManager(appContext)
    private val habitManager = HabitManager(appContext)
    private val todoManager = TodoManager(appContext)

    // ── Permissions & Navigation ───────────────────────────────────
    private val _hasUsagePermission = MutableStateFlow(PermissionUtils.hasUsageStatsPermission(appContext))
    val hasUsagePermission: StateFlow<Boolean> = _hasUsagePermission.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(PermissionUtils.hasNotificationPermission(appContext))
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _lifeSection = MutableStateFlow(LifeSection.HABITS)
    val lifeSection: StateFlow<LifeSection> = _lifeSection.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    // ── Screen Time & Stats ────────────────────────────────────────
    private val _usageState = MutableStateFlow(UsageUiState())
    val usageState: StateFlow<UsageUiState> = _usageState.asStateFlow()

    // ── Goals & App Limits ─────────────────────────────────────────
    val savedGoalHours: StateFlow<Long> = goalManager.dailyGoalFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 4L)

    private val _draftGoalHours = MutableStateFlow(4L)
    val draftGoalHours: StateFlow<Long> = _draftGoalHours.asStateFlow()
    private var hasUserEditedDraftGoal = false

    val appLimits: StateFlow<Map<String, Long>> = limitManager.allLimitsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // ── Habits & Prayers ───────────────────────────────────────────
    val morningHabits: List<CustomHabit> = listOf(
        CustomHabit("🌅", "Wake up early", "wake_up"),
        CustomHabit("🚶", "Morning walk", "morning_walk"),
        CustomHabit("📖", "Read Quran", "read_quran"),
        CustomHabit("📋", "Plan the day", "plan_day")
    )
    val prayers: List<String> = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

    private val _customHabits = MutableStateFlow(CustomHabitStore.load(appContext))
    val customHabits: StateFlow<List<CustomHabit>> = _customHabits.asStateFlow()

    private val _currentDate = MutableStateFlow(LocalDate.now())
    val currentDate: StateFlow<LocalDate> = _currentDate.asStateFlow()

    val habitDoneStates: StateFlow<Map<String, Boolean>> = combine(_currentDate, _customHabits) { date, custom ->
        val keys = morningHabits.map { it.key } + custom.map { it.key } + prayers.map { "prayer_$it" }
        date to keys
    }.flatMapLatest { (date, keys) ->
        habitManager.getDoneStatesFlow(keys, date)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val habitStreaks: StateFlow<Map<String, Int>> = combine(_currentDate, _customHabits) { date, custom ->
        val keys = morningHabits.map { it.key } + custom.map { it.key }
        date to keys
    }.flatMapLatest { (date, keys) ->
        habitManager.getStreaksFlow(keys, date)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // ── Focus Timer & Clock ────────────────────────────────────────
    private val _focusState = MutableStateFlow(FocusUiState())
    val focusState: StateFlow<FocusUiState> = _focusState.asStateFlow()
    private var timerJob: Job? = null

    // ── Life / To-Do ───────────────────────────────────────────────
    val todos: StateFlow<List<TodoItem>> = todoManager.todosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            savedGoalHours.collect { saved ->
                if (!hasUserEditedDraftGoal) {
                    _draftGoalHours.value = saved
                }
            }
        }
        startClockAndDateTicker()
        if (_hasUsagePermission.value) {
            refreshUsageStats()
        }
    }

    private fun startClockAndDateTicker() {
        viewModelScope.launch {
            val dateFormatter = DateTimeFormatter.ofPattern("EEEE · MMM d, yyyy", Locale.getDefault())
            while (true) {
                val now = LocalDate.now()
                if (_currentDate.value != now) {
                    _currentDate.value = now
                }
                val cal = Calendar.getInstance()
                _focusState.update { state ->
                    state.copy(
                        clockHours = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY)),
                        clockMinutes = String.format(Locale.US, "%02d", cal.get(Calendar.MINUTE)),
                        clockSeconds = String.format(Locale.US, "%02d", cal.get(Calendar.SECOND)),
                        dateLabel = now.format(dateFormatter)
                    )
                }
                delay(1_000L)
            }
        }
    }

    fun onAppResumed() {
        val usageGranted = PermissionUtils.hasUsageStatsPermission(appContext)
        val notifGranted = PermissionUtils.hasNotificationPermission(appContext)
        val newlyGrantedUsage = !_hasUsagePermission.value && usageGranted
        _hasUsagePermission.value = usageGranted
        _hasNotificationPermission.value = notifGranted

        val today = LocalDate.now()
        if (_currentDate.value != today) {
            _currentDate.value = today
        }
        if (usageGranted) {
            PermissionUtils.startMonitoringServiceSafely(appContext)
            if (newlyGrantedUsage || _usageState.value.appUsageList.isEmpty()) {
                refreshUsageStats()
            }
        }
    }

    fun updateNotificationPermission(granted: Boolean) {
        _hasNotificationPermission.value = granted
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectLifeSection(section: LifeSection) {
        _lifeSection.value = section
    }

    fun refreshUsageStats() {
        if (!PermissionUtils.hasUsageStatsPermission(appContext)) return
        _usageState.update { it.copy(isLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val todayApps = UsageStatsCalculator.getTodayAppUsageList(appContext)
            val totalToday = todayApps.sumOf { it.usageTime }
            val weekly = UsageStatsCalculator.getWeeklyUsage(appContext)
            val prevWeek = UsageStatsCalculator.getWeeklyUsage(appContext, daysBackOffset = 7)
            val monthly = UsageStatsCalculator.getMonthlyUsage(appContext)
            val prevMonth = UsageStatsCalculator.getMonthlyUsage(appContext, daysBackOffset = 30)
            val yesterday = UsageStatsCalculator.getYesterdayUsageHours(appContext)
            val yearly = UsageStatsCalculator.getYearlyUsageMillis(appContext)
            val breakdown = UsageStatsCalculator.getDayBreakdown(appContext)

            _usageState.update { prev ->
                val last7Count = weekly.takeLast(7).size
                val clampedSelection = if (last7Count > 0) {
                    if (prev.selectedDayIndex in 0 until last7Count) prev.selectedDayIndex else last7Count - 1
                } else {
                    0
                }
                prev.copy(
                    isLoading = false,
                    appUsageList = todayApps,
                    totalTodayMillis = totalToday,
                    weeklyData = weekly,
                    prevWeekData = prevWeek,
                    monthlyData = monthly,
                    prevMonthData = prevMonth,
                    yesterdayHours = yesterday,
                    yearlyMillis = yearly,
                    dayBreakdown = breakdown,
                    selectedDayIndex = clampedSelection
                )
            }
        }
    }

    fun selectHomeDay(index: Int) {
        _usageState.update { it.copy(selectedDayIndex = index) }
    }

    fun toggleShowAllHomeApps() {
        _usageState.update { it.copy(showAllApps = !it.showAllApps) }
    }

    // ── Goals & App Limits Actions ─────────────────────────────────
    fun updateDraftGoalHours(hours: Long) {
        hasUserEditedDraftGoal = true
        _draftGoalHours.value = hours.coerceIn(1L, 10L)
    }

    fun saveDailyGoal() {
        val target = _draftGoalHours.value
        viewModelScope.launch {
            goalManager.saveDailyGoal(target)
            hasUserEditedDraftGoal = false
            _snackbarMessages.emit("Daily screen time goal saved (${target}h)")
        }
    }

    fun saveAppLimit(packageName: String, appName: String, minutes: Long) {
        viewModelScope.launch {
            limitManager.saveLimit(packageName, minutes)
            _snackbarMessages.emit("Limit set for $appName: ${minutes}m/day")
        }
    }

    fun clearAppLimit(packageName: String, appName: String) {
        viewModelScope.launch {
            limitManager.clearLimit(packageName)
            _snackbarMessages.emit("Removed limit for $appName")
        }
    }

    fun resetTodayAlertFlags() {
        NotificationHelper.resetDailyAlerts(appContext)
        appContext.getSharedPreferences("goal_alert_prefs", Application.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        viewModelScope.launch {
            _snackbarMessages.emit("Today's notification alert history cleared")
        }
    }

    // ── Habits & Prayers Actions ───────────────────────────────────
    fun toggleHabit(habitKey: String) {
        val currentlyDone = habitDoneStates.value[habitKey] == true
        val date = LocalDate.now()
        _currentDate.value = date
        viewModelScope.launch {
            habitManager.toggleHabitWithStreak(habitKey, done = !currentlyDone, date = date)
        }
    }

    fun togglePrayer(prayer: String) {
        val currentlyDone = habitDoneStates.value["prayer_$prayer"] == true
        val date = LocalDate.now()
        _currentDate.value = date
        viewModelScope.launch {
            habitManager.togglePrayer(prayer, done = !currentlyDone, date = date)
        }
    }

    fun addCustomHabit(emoji: String, rawName: String) {
        val cleanName = rawName.trim()
        if (cleanName.isBlank()) return
        val slug = cleanName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "habit" }
        val key = "custom_${slug}_${System.currentTimeMillis()}"
        val updated = _customHabits.value + CustomHabit(emoji = emoji, name = cleanName, key = key)
        _customHabits.value = updated
        CustomHabitStore.save(appContext, updated)
    }

    fun deleteCustomHabit(habitKey: String) {
        val updated = _customHabits.value.filterNot { it.key == habitKey }
        _customHabits.value = updated
        CustomHabitStore.save(appContext, updated)
        viewModelScope.launch {
            habitManager.deleteHabitData(habitKey)
        }
    }

    // ── Focus Pomodoro Actions ─────────────────────────────────────
    fun setFocusSessionView(isSession: Boolean) {
        _focusState.update { it.copy(isSessionView = isSession) }
    }

    fun toggleFocusRunning() {
        val current = _focusState.value
        if (current.isRunning) {
            pauseFocusTimer()
        } else {
            startFocusTimer()
        }
    }

    private fun startFocusTimer() {
        timerJob?.cancel()
        val startRemaining = _focusState.value.remainingSeconds
        if (startRemaining <= 0) return

        val endElapsedMs = SystemClock.elapsedRealtime() + startRemaining * 1_000L
        _focusState.update { it.copy(isRunning = true) }

        timerJob = viewModelScope.launch {
            while (true) {
                val leftMs = endElapsedMs - SystemClock.elapsedRealtime()
                val leftSec = ((leftMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
                if (leftSec != _focusState.value.remainingSeconds) {
                    _focusState.update { it.copy(remainingSeconds = leftSec) }
                }
                if (leftSec <= 0) {
                    onFocusPhaseFinished()
                    break
                }
                delay(250L)
            }
        }
    }

    private fun pauseFocusTimer() {
        timerJob?.cancel()
        timerJob = null
        _focusState.update { it.copy(isRunning = false) }
    }

    private fun onFocusPhaseFinished() {
        timerJob = null
        val prev = _focusState.value
        val wasWork = prev.isWorkSession
        val nextCount = if (wasWork) prev.sessionCount + 1 else prev.sessionCount
        val nextWork = !wasWork
        val nextDuration = when {
            nextWork -> FocusUiState.WORK_SECONDS
            nextCount % 4 == 0 -> FocusUiState.LONG_BREAK_SECONDS
            else -> FocusUiState.SHORT_BREAK_SECONDS
        }
        _focusState.update {
            it.copy(
                isRunning = false,
                isWorkSession = nextWork,
                sessionCount = nextCount,
                totalSeconds = nextDuration,
                remainingSeconds = nextDuration
            )
        }
        NotificationHelper.sendFocusCompleteAlert(
            context = appContext,
            completedWorkSession = wasWork,
            sessionCount = nextCount
        )
        viewModelScope.launch {
            val msg = if (wasWork) {
                "Focus session #$nextCount complete!"
            } else {
                "Break complete — ready for Focus!"
            }
            _snackbarMessages.emit(msg)
        }
    }

    fun resetFocusPhase() {
        pauseFocusTimer()
        _focusState.update { it.copy(remainingSeconds = it.totalSeconds) }
    }

    fun skipFocusPhase() {
        pauseFocusTimer()
        val prev = _focusState.value
        val nextWork = !prev.isWorkSession
        val nextDuration = when {
            nextWork -> FocusUiState.WORK_SECONDS
            (prev.sessionCount.coerceAtLeast(1)) % 4 == 0 -> FocusUiState.LONG_BREAK_SECONDS
            else -> FocusUiState.SHORT_BREAK_SECONDS
        }
        _focusState.update {
            it.copy(
                isRunning = false,
                isWorkSession = nextWork,
                totalSeconds = nextDuration,
                remainingSeconds = nextDuration
            )
        }
    }

    fun resetFocusCycle() {
        pauseFocusTimer()
        _focusState.update {
            it.copy(
                isWorkSession = true,
                isRunning = false,
                totalSeconds = FocusUiState.WORK_SECONDS,
                remainingSeconds = FocusUiState.WORK_SECONDS,
                sessionCount = 0
            )
        }
    }

    // ── Life / To-Do Actions ───────────────────────────────────────
    fun addTodo(title: String, hour12: Int, minute: Int, amPm: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val timeStr = String.format(Locale.US, "%02d:%02d %s", hour12, minute, amPm)
        viewModelScope.launch {
            val created = todoManager.addTodo(cleanTitle, timeStr)
            val result = ReminderScheduler.scheduleReminder(
                context = appContext,
                title = created.title,
                hour12 = hour12,
                minute = minute,
                isPm = amPm == "PM",
                requestCode = created.requestCode
            )
            when (result) {
                AlarmScheduleResult.EXACT ->
                    _snackbarMessages.emit("Reminder set for $timeStr")
                AlarmScheduleResult.INEXACT ->
                    _snackbarMessages.emit("Reminder set for $timeStr (approximate; enable exact alarms in Settings)")
                AlarmScheduleResult.FAILED ->
                    _snackbarMessages.emit("Task saved, but reminder alarm could not be scheduled")
            }
        }
    }

    fun toggleTodoDone(todo: TodoItem) {
        val nextDone = !todo.isDone
        viewModelScope.launch {
            todoManager.setDone(todo.id, nextDone)
            if (nextDone) {
                ReminderScheduler.cancelReminder(appContext, todo.requestCode)
            } else if (todo.reminderTime.isNotBlank()) {
                val parsed = ReminderScheduler.parseDisplayTime(todo.reminderTime)
                if (parsed != null) {
                    ReminderScheduler.scheduleReminder(
                        context = appContext,
                        title = todo.title,
                        hour12 = parsed.first,
                        minute = parsed.second,
                        isPm = parsed.third,
                        requestCode = todo.requestCode
                    )
                }
            }
        }
    }

    fun deleteTodo(todo: TodoItem) {
        viewModelScope.launch {
            ReminderScheduler.cancelReminder(appContext, todo.requestCode)
            todoManager.deleteTodo(todo.id)
        }
    }
}
