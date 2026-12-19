package com.example.yourhour

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.yourhour.widgets.WidgetSyncHelper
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
import java.time.LocalTime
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
    val showAllApps: Boolean = false,
    val pickupCount: Int = 0,
    val longestBreakMillis: Long = 0L,
    val timelineSessions: List<TimelineSession> = emptyList(),
    val showFullTimeline: Boolean = false,
    val mindfulBalance: MindfulBalanceResult = MindfulBalanceResult(
        tier = MindfulBalanceTier.BALANCED,
        score = 60,
        avgDailyHours = 0f,
        avgDailyPickups = 0f,
        daysEvaluated = 1
    ),
    val morningSocialMillis: Long = 0L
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

data class PrayerUiState(
    val schedule: DailyPrayerSchedule? = null,
    val nextPrayer: NextPrayerInfo? = null,
    val cityName: String = "Dhaka",
    val methodName: String = "KARACHI",
    val hanafiAsr: Boolean = true,
    val remindersEnabled: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class SandHourViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val goalManager = GoalManager(appContext)
    private val limitManager = AppLimitManager(appContext)
    private val habitManager = HabitManager(appContext)
    private val todoManager = TodoManager(appContext)
    private val dailyHistoryStore = DailyHistoryStore(appContext)
    private val challengeManager = ChallengeManager(appContext)
    private val appSettingsManager = AppSettingsManager(appContext)
    private val moodManager = MoodManager(appContext)
    private val backupRepository = BackupRepository(appContext)

    // ── Permissions & Navigation ───────────────────────────────────
    private val _hasUsagePermission = MutableStateFlow(PermissionUtils.hasUsageStatsPermission(appContext))
    val hasUsagePermission: StateFlow<Boolean> = _hasUsagePermission.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(PermissionUtils.hasNotificationPermission(appContext))
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _hasOverlayPermission = MutableStateFlow(PermissionUtils.hasOverlayPermission(appContext))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    val appSettings: StateFlow<AppSettingsState> = appSettingsManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettingsState())

    private var pendingOverlayToggle: String? = null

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

    private val _currentMinuteTick = MutableStateFlow(LocalTime.now().let { it.hour * 60 + it.minute })

    val prayerUiState: StateFlow<PrayerUiState> = combine(
        appSettings,
        _currentDate,
        _currentMinuteTick
    ) { settings, date, _ ->
        val method = PrayerCalculationMethod.fromName(settings.prayerMethodName)
        val todaySched = PrayerTimesCalculator.calculateForDate(
            date = date,
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )
        val tomorrowSched = PrayerTimesCalculator.calculateForDate(
            date = date.plusDays(1),
            latitude = settings.prayerLatitude,
            longitude = settings.prayerLongitude,
            method = method,
            hanafiAsr = settings.prayerHanafiAsr
        )
        val next = PrayerTimesCalculator.findNextPrayer(
            now = LocalTime.now(),
            todaySchedule = todaySched,
            tomorrowSchedule = tomorrowSched
        )
        PrayerUiState(
            schedule = todaySched,
            nextPrayer = next,
            cityName = settings.prayerCityName,
            methodName = method.displayName,
            hanafiAsr = settings.prayerHanafiAsr,
            remindersEnabled = settings.prayerRemindersEnabled
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerUiState())

    val isBedtimeActive: StateFlow<Boolean> = combine(
        appSettings,
        _currentMinuteTick
    ) { settings, minuteOfDay ->
        if (!settings.bedtimeEnabled) {
            false
        } else {
            BedtimeLogic.isWithinBedtime(
                nowHour = minuteOfDay / 60,
                nowMinute = minuteOfDay % 60,
                startHour = settings.bedtimeStartHour,
                startMinute = settings.bedtimeStartMinute,
                endHour = settings.bedtimeEndHour,
                endMinute = settings.bedtimeEndMinute
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _showTomorrowTop3Dialog = MutableStateFlow(false)
    val showTomorrowTop3Dialog: StateFlow<Boolean> = _showTomorrowTop3Dialog.asStateFlow()

    val todayMood: StateFlow<MoodEntry?> = combine(
        moodManager.entriesFlow,
        _currentDate
    ) { entries, date ->
        val dateStr = date.toString()
        entries.firstOrNull { it.date == dateStr }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val moodInsight: StateFlow<MoodInsightResult> = combine(
        moodManager.entriesFlow,
        dailyHistoryStore.historyFlow
    ) { entries, history ->
        MoodInsightCalculator.computeInsight(entries, history)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MoodInsightCalculator.computeInsight(emptyList(), emptyMap())
    )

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
    private val _focusState = MutableStateFlow(
        FocusSnapshotStore.load(appContext).let { snap ->
            FocusUiState(
                isWorkSession = snap.isWorkSession,
                isRunning = false,
                totalSeconds = snap.totalSeconds,
                remainingSeconds = snap.remainingSeconds,
                sessionCount = snap.sessionCount
            )
        }
    )
    val focusState: StateFlow<FocusUiState> = _focusState.asStateFlow()
    private var timerJob: Job? = null

    // ── Life / To-Do ───────────────────────────────────────────────
    val todos: StateFlow<List<TodoItem>> = todoManager.todosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ── Mindful Challenges ─────────────────────────────────────────
    val challenges: StateFlow<List<ChallengeUiItem>> = combine(
        challengeManager.statesFlow,
        _usageState,
        _currentDate
    ) { stateMap, usage, _ ->
        PresetChallenges.all.map { def ->
            val st = stateMap[def.id] ?: ChallengeState(id = def.id)
            val detail = when (def.ruleType) {
                ChallengeRuleType.NO_SOCIALS_BEFORE_10AM -> {
                    val cal = Calendar.getInstance()
                    val hour = cal.get(Calendar.HOUR_OF_DAY)
                    when {
                        !st.isActive -> "Target: ${def.targetDays} days"
                        usage.morningSocialMillis >= 60_000L ->
                            "Social usage before 10 AM: ${TimeMath.formatDuration(usage.morningSocialMillis)}"
                        hour >= 10 -> "Clean morning passed today!"
                        else -> "0m social use before 10 AM so far"
                    }
                }
                ChallengeRuleType.UNDER_3H_DAILY_DIET -> {
                    if (!st.isActive) "Target: ${def.targetDays} days"
                    else "${TimeMath.formatDuration(usage.totalTodayMillis)} / 3h 0m today"
                }
                ChallengeRuleType.UNDER_40_PICKUPS -> {
                    if (!st.isActive) "Target: ${def.targetDays} days"
                    else "${usage.pickupCount} / 40 pickups today"
                }
                ChallengeRuleType.BEDTIME_PHONE_FREE_HOUR -> {
                    if (!st.isActive) "Target: ${def.targetDays} days"
                    else if (st.todayStatus == ChallengeDayStatus.PASSED_TODAY) "Logged phone-free tonight!"
                    else "Tap Check In when putting phone away"
                }
            }
            ChallengeUiItem(definition = def, state = st, todayDetail = detail)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            savedGoalHours.collect { saved ->
                if (!hasUserEditedDraftGoal) {
                    _draftGoalHours.value = saved
                }
            }
        }
        startClockAndDateTicker()
        WidgetSyncHelper.schedulePeriodicRefresh(appContext)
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
                val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                if (_currentMinuteTick.value != minuteOfDay) {
                    _currentMinuteTick.value = minuteOfDay
                }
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
        val overlayGranted = PermissionUtils.hasOverlayPermission(appContext)
        val newlyGrantedUsage = !_hasUsagePermission.value && usageGranted
        _hasUsagePermission.value = usageGranted
        _hasNotificationPermission.value = notifGranted
        _hasOverlayPermission.value = overlayGranted

        if (overlayGranted && pendingOverlayToggle != null) {
            val target = pendingOverlayToggle
            pendingOverlayToggle = null
            when (target) {
                "pause" -> setMindfulPauseEnabled(true)
                "pill" -> setFloatingPillEnabled(true)
            }
        }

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

            val todayDate = LocalDate.now()
            val todayPickupSummary = UsageStatsCalculator.getPickupSummaryForDay(
                context = appContext,
                daysAgo = 0,
                broadcastUnlocksMs = PickupTracker.getUnlocksForDate(appContext, todayDate)
            )
            val timeline = UsageStatsCalculator.getTodayTimeline(appContext)
            val morningSocialMillis = UsageStatsCalculator.getMorningSocialUsageMillis(appContext)

            val existingHistory = dailyHistoryStore.getHistorySnapshot()
            val last7Snapshots = (6 downTo 0).mapIndexed { idx, daysAgo ->
                val d = todayDate.minusDays(daysAgo.toLong())
                val dStr = d.toString()
                val existing = existingHistory[dStr]
                if (daysAgo == 0) {
                    DailyUsageSnapshot(
                        date = dStr,
                        screenTimeMillis = totalToday,
                        pickupCount = todayPickupSummary.pickupCount,
                        longestBreakMillis = todayPickupSummary.longestBreakMillis
                    )
                } else {
                    val weeklyHours = weekly.getOrNull(idx)?.hours ?: 0f
                    val screenMs = (weeklyHours * 3_600_000f).toLong().coerceAtLeast(existing?.screenTimeMillis ?: 0L)
                    val pickupSummary = if ((existing?.pickupCount ?: 0) > 0) {
                        null
                    } else {
                        UsageStatsCalculator.getPickupSummaryForDay(appContext, daysAgo = daysAgo)
                    }
                    DailyUsageSnapshot(
                        date = dStr,
                        screenTimeMillis = screenMs,
                        pickupCount = maxOf(existing?.pickupCount ?: 0, pickupSummary?.pickupCount ?: 0),
                        longestBreakMillis = maxOf(existing?.longestBreakMillis ?: 0L, pickupSummary?.longestBreakMillis ?: 0L)
                    )
                }
            }
            dailyHistoryStore.upsertDays(last7Snapshots)

            val todayHours = TimeMath.millisToFractionalHours(totalToday)
            val balance = MindfulBalanceCalculator.computeBalance(
                dailyHours = weekly.takeLast(7).map { it.hours },
                dailyPickups = last7Snapshots.map { it.pickupCount },
                todayHours = todayHours,
                todayPickups = todayPickupSummary.pickupCount
            )

            val yesterdaySnap = last7Snapshots.getOrNull(5)
            val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            challengeManager.evaluateChallenges(
                today = todayDate,
                hourOfDay = currentHour,
                todayTotalMillis = totalToday,
                todayPickups = todayPickupSummary.pickupCount,
                morningSocialMillis = morningSocialMillis,
                yesterdaySnapshot = yesterdaySnap
            )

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
                    selectedDayIndex = clampedSelection,
                    pickupCount = todayPickupSummary.pickupCount,
                    longestBreakMillis = todayPickupSummary.longestBreakMillis,
                    timelineSessions = timeline,
                    mindfulBalance = balance,
                    morningSocialMillis = morningSocialMillis
                )
            }
            WidgetSyncHelper.updateAllWidgets(appContext)
        }
    }

    fun selectHomeDay(index: Int) {
        _usageState.update { it.copy(selectedDayIndex = index) }
    }

    fun toggleShowAllHomeApps() {
        _usageState.update { it.copy(showAllApps = !it.showAllApps) }
    }

    fun toggleShowFullTimeline() {
        _usageState.update { it.copy(showFullTimeline = !it.showFullTimeline) }
    }

    fun toggleChallenge(challengeId: String) {
        viewModelScope.launch {
            challengeManager.toggleChallengeActive(challengeId)
            refreshUsageStats()
        }
    }

    fun markChallengeTodayDone(challengeId: String) {
        viewModelScope.launch {
            challengeManager.markChallengeCompletedToday(challengeId)
            _snackbarMessages.emit("Challenge day logged!")
        }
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
            WidgetSyncHelper.requestImmediateRefresh(appContext)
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

    fun setPendingOverlayFeature(feature: String?) {
        pendingOverlayToggle = feature
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsManager.setMindfulPauseEnabled(enabled)
            _snackbarMessages.emit(
                if (enabled) "Mindful Pause overlay enabled for exceeded app limits"
                else "Mindful Pause disabled (notification alerts remain active)"
            )
        }
    }

    fun setFloatingPillEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettingsManager.setFloatingPillEnabled(enabled)
            _snackbarMessages.emit(
                if (enabled) "Floating usage pill enabled for tracked apps"
                else "Floating usage pill disabled"
            )
        }
    }

    fun updatePrayerSettings(
        cityName: String,
        latitude: Double,
        longitude: Double,
        methodName: String,
        hanafiAsr: Boolean,
        remindersEnabled: Boolean
    ) {
        viewModelScope.launch {
            appSettingsManager.updatePrayerSettings(
                cityName = cityName,
                latitude = latitude,
                longitude = longitude,
                methodName = methodName,
                hanafiAsr = hanafiAsr,
                remindersEnabled = remindersEnabled
            )
            val updated = appSettingsManager.getSnapshot()
            PrayerReminderScheduler.scheduleNextPrayer(appContext, updated)
            WidgetSyncHelper.requestImmediateRefresh(appContext)
            _snackbarMessages.emit("Prayer times updated for ${updated.prayerCityName}")
        }
    }

    fun updateBedtimeSettings(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        viewModelScope.launch {
            appSettingsManager.updateBedtimeSettings(
                enabled = enabled,
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute
            )
            _snackbarMessages.emit(
                if (enabled) {
                    "Bedtime wind-down set (${BedtimeLogic.formatWindow(startHour, startMinute, endHour, endMinute)})"
                } else {
                    "Bedtime wind-down disabled"
                }
            )
        }
    }

    fun saveTodayMood(mood: MoodLevel, note: String = "") {
        viewModelScope.launch {
            moodManager.saveMood(mood = mood, note = note, date = LocalDate.now())
            _snackbarMessages.emit("Mood logged: ${mood.emoji} ${mood.label}")
        }
    }

    fun openTomorrowTop3Planner() {
        _selectedTab.value = AppTab.LIFE
        _lifeSection.value = LifeSection.TODOS
        _showTomorrowTop3Dialog.value = true
    }

    fun dismissTomorrowTop3Planner() {
        _showTomorrowTop3Dialog.value = false
    }

    fun addTomorrowTop3Todos(rawTitles: List<String>) {
        val cleaned = rawTitles.map { it.trim() }.filter { it.isNotBlank() }.take(3)
        if (cleaned.isEmpty()) return
        val defaultSlots = listOf(
            Triple(8, 0, "AM"),
            Triple(10, 0, "AM"),
            Triple(1, 0, "PM")
        )
        viewModelScope.launch {
            cleaned.forEachIndexed { idx, title ->
                val (h, m, amPm) = defaultSlots.getOrElse(idx) { Triple(9, 0, "AM") }
                val timeStr = String.format(Locale.US, "%02d:%02d %s", h, m, amPm)
                val created = todoManager.addTodo(title, timeStr)
                ReminderScheduler.scheduleReminder(
                    context = appContext,
                    title = created.title,
                    hour12 = h,
                    minute = m,
                    isPm = amPm == "PM",
                    requestCode = created.requestCode
                )
            }
            _showTomorrowTop3Dialog.value = false
            _snackbarMessages.emit("Added ${cleaned.size} priority task(s) for tomorrow")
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
            WidgetSyncHelper.requestImmediateRefresh(appContext)
        }
    }

    fun togglePrayer(prayer: String) {
        val currentlyDone = habitDoneStates.value["prayer_$prayer"] == true
        val date = LocalDate.now()
        _currentDate.value = date
        viewModelScope.launch {
            habitManager.togglePrayer(prayer, done = !currentlyDone, date = date)
            WidgetSyncHelper.requestImmediateRefresh(appContext)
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

    fun handleWidgetNavigation(tabName: String?, autoStartFocus: Boolean) {
        val targetTab = tabName?.let { name -> AppTab.entries.firstOrNull { it.name == name } }
        if (targetTab != null) {
            _selectedTab.value = targetTab
            if (targetTab == AppTab.LIFE) {
                _lifeSection.value = LifeSection.HABITS
            }
        }
        if (autoStartFocus) {
            _selectedTab.value = AppTab.FOCUS
            _focusState.update { it.copy(isSessionView = true) }
            if (!_focusState.value.isRunning) {
                startFocusTimer()
            }
        }
    }

    private fun persistFocusAndSyncWidget() {
        FocusSnapshotStore.save(appContext, _focusState.value)
        WidgetSyncHelper.requestImmediateRefresh(appContext)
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
        persistFocusAndSyncWidget()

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
        persistFocusAndSyncWidget()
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
        persistFocusAndSyncWidget()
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
        persistFocusAndSyncWidget()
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
        persistFocusAndSyncWidget()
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
        persistFocusAndSyncWidget()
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

    // ── Backup & Export (JSON / CSV) ───────────────────────────────
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupRepository.exportBackupToUri(uri)
            result.onSuccess { msg ->
                _snackbarMessages.emit(msg)
            }.onFailure { err ->
                _snackbarMessages.emit("Backup failed: ${err.message ?: "unknown error"}")
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupRepository.restoreBackupFromUri(uri)
            result.onSuccess { msg ->
                _customHabits.value = CustomHabitStore.load(appContext)
                hasUserEditedDraftGoal = false
                if (PermissionUtils.hasUsageStatsPermission(appContext)) {
                    refreshUsageStats()
                }
                WidgetSyncHelper.updateAllWidgets(appContext)
                _snackbarMessages.emit(msg)
            }.onFailure { err ->
                _snackbarMessages.emit("Restore failed: ${err.message ?: "invalid backup file"}")
            }
        }
    }

    fun exportCsvStats(uri: Uri) {
        viewModelScope.launch {
            val result = backupRepository.exportCsvToUri(uri)
            result.onSuccess { msg ->
                _snackbarMessages.emit(msg)
            }.onFailure { err ->
                _snackbarMessages.emit("CSV export failed: ${err.message ?: "unknown error"}")
            }
        }
    }
}
