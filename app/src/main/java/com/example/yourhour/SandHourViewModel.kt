package com.example.yourhour

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.yourhour.widgets.WidgetSyncHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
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
    internal fun toSnapshot() = FocusSnapshot(
        isWorkSession = isWorkSession,
        isRunning = isRunning,
        remainingSeconds = remainingSeconds,
        totalSeconds = totalSeconds,
        sessionCount = sessionCount
    )

    internal fun withSnapshot(snapshot: FocusSnapshot) = copy(
        isWorkSession = snapshot.isWorkSession,
        isRunning = snapshot.isRunning,
        totalSeconds = snapshot.totalSeconds,
        remainingSeconds = snapshot.remainingSeconds,
        sessionCount = snapshot.sessionCount
    )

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
    val cityChosen: Boolean = true,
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

    /** Clocks and countdowns only need to tick while someone can see them. */
    private val isForeground = MutableStateFlow(false)

    /** Conflated, so refreshes run one at a time and extra requests collapse into a single rerun. */
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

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

    /** Apps used today, plus any app that has a limit, so a limit can always be edited or removed. */
    val limitableApps: StateFlow<List<AppUsageInfo>> = combine(
        _usageState.map { it.appUsageList }.distinctUntilChanged(),
        limitManager.allLimitsFlow
    ) { usedToday, limits ->
        val usedPackages = usedToday.map { it.packageName }.toSet()
        val unused = (limits.keys - usedPackages).map { pkg ->
            AppUsageInfo(UsageStatsCalculator.resolveAppLabel(appContext.packageManager, pkg), pkg, usageTime = 0L)
        }
        usedToday + unused.sortedBy { it.appName.lowercase() }
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
            cityChosen = settings.prayerCityChosen,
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
        FocusUiState().withSnapshot(FocusSnapshotStore.load(appContext))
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
        viewModelScope.launch {
            for (request in refreshRequests) loadUsageStats()
        }
        startClockAndDateTicker()
        resumeFocusCountdown()
        WidgetSyncHelper.schedulePeriodicRefresh(appContext)
    }

    private fun startClockAndDateTicker() {
        viewModelScope.launch {
            val dateFormatter = DateTimeFormatter.ofPattern("EEEE · MMM d, yyyy", Locale.getDefault())
            while (true) {
                isForeground.first { it }
                val now = LocalDate.now()
                if (_currentDate.value != now) {
                    _currentDate.value = now
                    refreshUsageStats()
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

    fun onAppStopped() {
        isForeground.value = false
    }

    fun onAppResumed() {
        isForeground.value = true
        val usageGranted = PermissionUtils.hasUsageStatsPermission(appContext)
        val notifGranted = PermissionUtils.hasNotificationPermission(appContext)
        val overlayGranted = PermissionUtils.hasOverlayPermission(appContext)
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
            refreshUsageStats()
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
        refreshRequests.trySend(Unit)
    }

    private suspend fun loadUsageStats() {
        try {
            withContext(Dispatchers.IO) { queryUsageStats() }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("SandHour", "Usage refresh failed", e)
            _snackbarMessages.emit("Could not refresh screen time")
        } finally {
            _usageState.update { it.copy(isLoading = false) }
        }
    }

    private suspend fun queryUsageStats() {
        val todayDate = LocalDate.now()
        val existingHistory = dailyHistoryStore.getHistorySnapshot()

        val todayApps = UsageStatsCalculator.getTodayAppUsageList(appContext)
        val totalToday = todayApps.sumOf { it.usageTime }
        val dailyTotals = UsageStatsCalculator.backfillFromHistory(
            totals = UsageStatsCalculator.getDailyTotalsMillis(appContext, days = 60),
            history = existingHistory,
            today = todayDate
        )
        val weekly = UsageStatsCalculator.toUsagePoints(dailyTotals, todayDate, endDaysAgo = 0, count = 7)
        val prevWeek = UsageStatsCalculator.toUsagePoints(dailyTotals, todayDate, endDaysAgo = 7, count = 7)
        val monthly = UsageStatsCalculator.toUsagePoints(dailyTotals, todayDate, endDaysAgo = 0, count = 30)
        val prevMonth = UsageStatsCalculator.toUsagePoints(dailyTotals, todayDate, endDaysAgo = 30, count = 30)
        val yesterday = TimeMath.millisToFractionalHours(dailyTotals[1])
        val yearly = UsageStatsCalculator.getYearlyUsageMillis(appContext)
        val breakdown = UsageStatsCalculator.getDayBreakdown(appContext)

        val todayPickupSummary = UsageStatsCalculator.getPickupSummaryForDay(
            context = appContext,
            daysAgo = 0,
            broadcastUnlocksMs = PickupTracker.getUnlocksForDate(appContext, todayDate)
        )
        val timeline = UsageStatsCalculator.getTodayTimeline(appContext)
        val morningSocialMillis = UsageStatsCalculator.getMorningSocialUsageMillis(appContext)

        val last7Snapshots = (6 downTo 0).map { daysAgo ->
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
                // A saved count may date from the middle of that day, so always count again
                val pickupSummary = UsageStatsCalculator.getPickupSummaryForDay(appContext, daysAgo = daysAgo)
                DailyUsageSnapshot(
                    date = dStr,
                    screenTimeMillis = dailyTotals[daysAgo],
                    pickupCount = maxOf(existing?.pickupCount ?: 0, pickupSummary.pickupCount),
                    longestBreakMillis = maxOf(existing?.longestBreakMillis ?: 0L, pickupSummary.longestBreakMillis)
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

        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        challengeManager.evaluateChallenges(
            today = todayDate,
            hourOfDay = currentHour,
            todayTotalMillis = totalToday,
            todayPickups = todayPickupSummary.pickupCount,
            morningSocialMillis = morningSocialMillis,
            finishedDays = last7Snapshots.dropLast(1)
        )

        _usageState.update { prev ->
            val last7Count = weekly.takeLast(7).size
            val clampedSelection = if (last7Count > 0) {
                if (prev.selectedDayIndex in 0 until last7Count) prev.selectedDayIndex else last7Count - 1
            } else {
                0
            }
            prev.copy(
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
            val settings = appSettingsManager.getSnapshot()
            val planningDate = BedtimeLogic.planningDate(
                now = LocalDateTime.now(),
                bedtimeEnabled = settings.bedtimeEnabled,
                startHour = settings.bedtimeStartHour,
                startMinute = settings.bedtimeStartMinute,
                endHour = settings.bedtimeEndHour,
                endMinute = settings.bedtimeEndMinute
            )
            val dayStartMillis = planningDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            cleaned.forEachIndexed { idx, title ->
                val (h, m, amPm) = defaultSlots.getOrElse(idx) { Triple(9, 0, "AM") }
                val timeStr = String.format(Locale.US, "%02d:%02d %s", h, m, amPm)
                val triggerAt = ReminderScheduler.computeNextTriggerMillis(
                    nowMillis = maxOf(dayStartMillis, System.currentTimeMillis()),
                    hour12 = h,
                    minute = m,
                    isPm = amPm == "PM"
                )
                val created = todoManager.addTodo(title, timeStr, triggerAt)
                ReminderScheduler.scheduleReminder(appContext, created.title, created.requestCode, triggerAt)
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

    fun handleWidgetNavigation(tabName: String?, autoStartFocus: Boolean, lifeSectionName: String? = null) {
        val targetTab = tabName?.let { name -> AppTab.entries.firstOrNull { it.name == name } }
        if (targetTab != null) {
            _selectedTab.value = targetTab
            if (targetTab == AppTab.LIFE) {
                _lifeSection.value = LifeSection.entries.firstOrNull { it.name == lifeSectionName }
                    ?: LifeSection.HABITS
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
        if (_focusState.value.remainingSeconds <= 0) return
        applyFocusSnapshot(FocusTimer.start(appContext, _focusState.value.toSnapshot()))
        resumeFocusCountdown()
    }

    private fun pauseFocusTimer() = stopFocusTimer { it }

    /** Displays the saved run, if any. [FocusTimer]'s alarm finishes it even if this never runs. */
    private fun resumeFocusCountdown() {
        timerJob?.cancel()
        val running = FocusSnapshotStore.load(appContext)
        if (!running.isRunning) return
        val endAt = running.endAtEpochMs

        timerJob = viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val secondsLeft = FocusLogic.remainingSeconds(endAt, now)
                _focusState.update { it.copy(remainingSeconds = secondsLeft) }
                if (secondsLeft <= 0) break
                if (isForeground.value) {
                    delay(250L)
                } else {
                    withTimeoutOrNull(endAt - now) { isForeground.first { it } }
                }
            }
            FocusTimer.complete(appContext, endAt)
            val next = FocusSnapshotStore.load(appContext)
            applyFocusSnapshot(next)
            _snackbarMessages.emit(
                if (running.isWorkSession) {
                    "Focus session #${next.sessionCount} complete!"
                } else {
                    "Break complete — ready for Focus!"
                }
            )
        }
    }

    private fun stopFocusTimer(change: (FocusSnapshot) -> FocusSnapshot) {
        timerJob?.cancel()
        timerJob = null
        applyFocusSnapshot(FocusTimer.stop(appContext, change(_focusState.value.toSnapshot())))
    }

    private fun applyFocusSnapshot(snapshot: FocusSnapshot) {
        _focusState.update { it.withSnapshot(snapshot) }
    }

    fun resetFocusPhase() = stopFocusTimer { it.copy(remainingSeconds = it.totalSeconds) }

    fun skipFocusPhase() = stopFocusTimer(FocusLogic::afterSkip)

    fun resetFocusCycle() = stopFocusTimer { FocusSnapshot() }

    // ── Life / To-Do Actions ───────────────────────────────────────
    fun addTodo(title: String, hour12: Int, minute: Int, amPm: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val timeStr = String.format(Locale.US, "%02d:%02d %s", hour12, minute, amPm)
        viewModelScope.launch {
            val triggerAt = ReminderScheduler.computeNextTriggerMillis(
                nowMillis = System.currentTimeMillis(),
                hour12 = hour12,
                minute = minute,
                isPm = amPm == "PM"
            )
            val created = todoManager.addTodo(cleanTitle, timeStr, triggerAt)
            val result = ReminderScheduler.scheduleReminder(
                appContext,
                created.title,
                created.requestCode,
                triggerAt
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
                    val now = System.currentTimeMillis()
                    // Keep the planned day if it is still ahead, otherwise ring at the next chance
                    val triggerAt = todo.reminderAtMillis.takeIf { it > now }
                        ?: ReminderScheduler.computeNextTriggerMillis(now, parsed.first, parsed.second, parsed.third)
                    todoManager.setReminderTimes(mapOf(todo.id to triggerAt))
                    ReminderScheduler.scheduleReminder(appContext, todo.title, todo.requestCode, triggerAt)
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
                _draftGoalHours.value = goalManager.dailyGoalFlow.first()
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
