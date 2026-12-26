package com.example.yourhour

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.yourhour.widgets.WidgetSyncHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal data class GoalAlertMessage(
    val title: String,
    val body: String
)

internal object ServiceAlertFormatter {

    fun formatGoalAlert(percent: Int, goalHours: Long, usedMillis: Long): GoalAlertMessage {
        val safeUsedMillis = usedMillis.coerceAtLeast(0L)
        val goalMillis = (goalHours.coerceAtLeast(1L)) * 3_600_000L
        val remainingMillis = (goalMillis - safeUsedMillis).coerceAtLeast(0L)

        val usedHours = TimeUnit.MILLISECONDS.toHours(safeUsedMillis)
        val usedMin = TimeUnit.MILLISECONDS.toMinutes(safeUsedMillis) % 60
        val remHours = TimeUnit.MILLISECONDS.toHours(remainingMillis)
        val remMin = TimeUnit.MILLISECONDS.toMinutes(remainingMillis) % 60

        return when (percent) {
            50 -> GoalAlertMessage(
                title = "50% of your daily goal used",
                body = "You've used ${usedHours}h ${usedMin}m out of your ${goalHours}h goal. Stay mindful."
            )
            80 -> GoalAlertMessage(
                title = "80% of your daily goal used",
                body = "Only ${remHours}h ${remMin}m left of your ${goalHours}h goal. Consider putting your phone down."
            )
            100 -> GoalAlertMessage(
                title = "Daily goal reached",
                body = "You've used ${usedHours}h ${usedMin}m against your ${goalHours}h goal. Time to rest."
            )
            else -> GoalAlertMessage("Sand Hour Alert", "Screen time check-in")
        }
    }

    /**
     * The highest goal threshold reached but not announced yet, or null. A higher alert covers the
     * lower ones, so jumping straight to 100% does not also send 80% and 50%. The percentage is
     * rounded down here so an alert never claims a limit that has not been reached.
     */
    fun nextGoalThreshold(usedMillis: Long, goalHours: Long, highestSent: Int): Int? {
        if (goalHours <= 0L) return null
        val percent = usedMillis.coerceAtLeast(0L) * 100L / (goalHours * 3_600_000L)
        return GOAL_THRESHOLDS.firstOrNull { percent >= it }?.takeIf { it > highestSent }
    }

    val GOAL_THRESHOLDS = listOf(100, 80, 50)

    fun shouldResetForDate(savedDate: String?, currentDate: String): Boolean {
        return savedDate.isNullOrBlank() || savedDate != currentDate
    }
}

class VacationNoticeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitoringJob: Job? = null
    private var overlayJob: Job? = null
    private var collectorsStarted = false

    @Volatile
    private var continuousActiveMinutes = 0

    @Volatile
    private var screenOffAtElapsedMs = 0L
    private var lastActivityCheckMs = 0L
    private var unlockReceiverRegistered = false

    @Volatile
    private var cachedSettings: AppSettingsState = AppSettingsState()

    @Volatile
    private var cachedLimits: Map<String, Long> = emptyMap()

    @Volatile
    private var isScreenInteractive: Boolean = true

    @Volatile
    private var homeReturnGraceUntilMs: Long = 0L

    private val snoozeUntilMap = ConcurrentHashMap<String, Long>()
    private lateinit var overlayController: OverlayController

    private val userPresentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> {
                    PickupTracker.recordUnlock(context.applicationContext, System.currentTimeMillis())
                    onScreenOn()
                }
                Intent.ACTION_SCREEN_ON -> onScreenOn()
                Intent.ACTION_SCREEN_OFF -> {
                    screenOffAtElapsedMs = SystemClock.elapsedRealtime()
                    isScreenInteractive = false
                    ensureOverlayWatcherState()
                }
            }
        }
    }

    private fun onScreenOn() {
        // The minute loop pauses while the phone sleeps, so it cannot notice the rest by itself
        val offAt = screenOffAtElapsedMs
        if (offAt > 0L && SystemClock.elapsedRealtime() - offAt >= REST_RESET_MS) {
            continuousActiveMinutes = 0
        }
        screenOffAtElapsedMs = 0L
        isScreenInteractive = true
        ensureOverlayWatcherState()
    }

    companion object {
        private const val FOREGROUND_NOTIF_ID = 999
        private const val GOAL_ALERT_PREFS = "goal_alert_prefs"
        private const val KEY_LAST_RESET_DATE = "last_reset_date"
        private const val KEY_BEDTIME_SENT_FOR = "bedtime_sent_for"
        private const val BREAK_THRESHOLD_MINUTES = 45
        private const val REST_RESET_MS = 60_000L
    }

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true
        overlayController = OverlayController(
            context = this,
            onCloseHome = { _ ->
                homeReturnGraceUntilMs = System.currentTimeMillis() + 3_000L
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                runCatching { startActivity(homeIntent) }
            },
            onSnoozeFiveMin = { pkg ->
                snoozeUntilMap[pkg] = System.currentTimeMillis() + OverlayDecisionLogic.SNOOZE_DURATION_MS
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels()
        registerUnlockReceiverIfNeeded()
        try {
            startForeground(FOREGROUND_NOTIF_ID, buildForegroundNotification())
        } catch (_: RuntimeException) {
            // Android 12+ can refuse a foreground start from the background; retry on next app open
            stopSelf()
            return START_NOT_STICKY
        }
        startCollectorsIfNeeded()
        startMonitoring()
        ensureOverlayWatcherState()
        return START_STICKY
    }

    private fun registerUnlockReceiverIfNeeded() {
        if (unlockReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            this,
            userPresentReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        unlockReceiverRegistered = true
    }

    private fun startCollectorsIfNeeded() {
        if (collectorsStarted) return
        collectorsStarted = true
        val settingsManager = AppSettingsManager(this)
        val limitManager = AppLimitManager(this)
        serviceScope.launch {
            settingsManager.settingsFlow.collect { state ->
                cachedSettings = state
                ensureOverlayWatcherState()
            }
        }
        serviceScope.launch {
            limitManager.allLimitsFlow.collect { limits ->
                cachedLimits = limits
                ensureOverlayWatcherState()
            }
        }
    }

    /** Called from the main thread and from the settings collectors, so it must not run twice at once. */
    @Synchronized
    private fun ensureOverlayWatcherState() {
        val settings = cachedSettings
        val wantsOverlay = settings.mindfulPauseEnabled || settings.floatingPillEnabled
        val canRun = wantsOverlay &&
            isScreenInteractive &&
            cachedLimits.isNotEmpty() &&
            PermissionUtils.hasUsageStatsPermission(this) &&
            PermissionUtils.hasOverlayPermission(this)

        if (!canRun) {
            overlayJob?.cancel()
            overlayJob = null
            if (::overlayController.isInitialized) {
                overlayController.hideAll()
            }
            return
        }

        if (overlayJob?.isActive == true) return
        overlayJob = serviceScope.launch {
            var activePkg: String? = null
            var sessionStartMs = 0L
            var sessionBaseUsedMs = 0L
            var sessionSyncedAtMs = 0L
            var lastProbeMs = 0L
            var lastSeenPkg: String? = null
            var lastSeenMs = 0L
            var lastSeenSessionStartMs = 0L
            val pm = packageManager

            while (true) {
                val now = System.currentTimeMillis()
                val curSettings = cachedSettings
                val curLimits = cachedLimits

                if (!isScreenInteractive ||
                    curLimits.isEmpty() ||
                    (!curSettings.mindfulPauseEnabled && !curSettings.floatingPillEnabled) ||
                    !PermissionUtils.hasOverlayPermission(this@VacationNoticeService) ||
                    !PermissionUtils.hasUsageStatsPermission(this@VacationNoticeService)
                ) {
                    overlayController.hideAll()
                    break
                }

                val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (keyguard?.isKeyguardLocked == true) {
                    overlayController.hideAll()
                    activePkg = null
                    delay(1_500L)
                    continue
                }

                val queryStart = if (lastProbeMs == 0L) now - 30 * 60_000L else (lastProbeMs - 400L)
                val probe = UsageStatsCalculator.probeForegroundApp(
                    context = this@VacationNoticeService,
                    startMs = queryStart,
                    endMs = now,
                    initialPkg = activePkg,
                    initialStartMs = sessionStartMs
                )
                lastProbeMs = now

                if (probe.screenLockedOrOff) {
                    activePkg = null
                    overlayController.hideAll()
                    delay(1_500L)
                    continue
                }

                val nextPkg = probe.packageName
                if (nextPkg != activePkg) {
                    activePkg = nextPkg
                    sessionStartMs = when {
                        OverlayDecisionLogic.isSameSession(nextPkg, lastSeenPkg, lastSeenMs, now) ->
                            lastSeenSessionStartMs
                        probe.sessionStartMs > 0L -> probe.sessionStartMs
                        else -> now
                    }
                    if (nextPkg != null && curLimits.containsKey(nextPkg)) {
                        val todayMap = UsageStatsCalculator.getTodayUsageMap(this@VacationNoticeService)
                        sessionBaseUsedMs = todayMap[nextPkg] ?: 0L
                        sessionSyncedAtMs = now
                    } else {
                        sessionBaseUsedMs = 0L
                        sessionSyncedAtMs = now
                    }
                } else if (nextPkg != null && curLimits.containsKey(nextPkg) && now - sessionSyncedAtMs >= 30_000L) {
                    val todayMap = UsageStatsCalculator.getTodayUsageMap(this@VacationNoticeService)
                    // The fresh total already includes the session in progress
                    sessionBaseUsedMs = todayMap[nextPkg] ?: (sessionBaseUsedMs + (now - sessionSyncedAtMs))
                    sessionSyncedAtMs = now
                }
                if (nextPkg != null) {
                    lastSeenPkg = nextPkg
                    lastSeenMs = now
                    lastSeenSessionStartMs = sessionStartMs
                }

                val pkg = activePkg
                val limitMinutes = if (pkg != null) curLimits[pkg] else null
                val liveUsedMillis = if (pkg != null && limitMinutes != null) {
                    sessionBaseUsedMs + (now - sessionSyncedAtMs).coerceAtLeast(0L)
                } else 0L

                val snoozeUntil = if (pkg != null) (snoozeUntilMap[pkg] ?: 0L) else 0L
                val showPause = pkg != null &&
                    now >= homeReturnGraceUntilMs &&
                    OverlayDecisionLogic.shouldShowMindfulPause(
                        packageName = pkg,
                        ownPackageName = packageName,
                        usedMillis = liveUsedMillis,
                        limitMinutes = limitMinutes,
                        nowMs = now,
                        snoozeUntilMs = snoozeUntil,
                        enabled = curSettings.mindfulPauseEnabled,
                        hasOverlayPermission = true
                    )

                if (showPause) {
                    val safePkg = pkg!!
                    val safeLimit = limitMinutes!!
                    val appName = UsageStatsCalculator.resolveAppLabel(pm, safePkg)
                    overlayController.showMindfulPause(
                        packageName = safePkg,
                        appName = appName,
                        usedMillis = liveUsedMillis,
                        limitMinutes = safeLimit
                    )
                } else {
                    if (overlayController.isPauseShowing) {
                        overlayController.hidePause()
                    }
                    val showPill = pkg != null &&
                        OverlayDecisionLogic.shouldShowFloatingPill(
                            packageName = pkg,
                            ownPackageName = packageName,
                            limitMinutes = limitMinutes,
                            enabled = curSettings.floatingPillEnabled,
                            hasOverlayPermission = true,
                            pauseShowing = false
                        )
                    if (showPill) {
                        val safePkg = pkg!!
                        val safeLimit = limitMinutes!!
                        val appName = UsageStatsCalculator.resolveAppLabel(pm, safePkg)
                        overlayController.showOrUpdateFloatingPill(
                            appName = appName,
                            sessionElapsedMillis = (now - sessionStartMs).coerceAtLeast(0L),
                            usedTodayMillis = liveUsedMillis,
                            limitMinutes = safeLimit
                        )
                    } else {
                        overlayController.hidePill()
                    }
                }

                delay(1_000L)
            }
        }
    }

    private fun startMonitoring() {
        // Every app open calls onStartCommand; restarting the loop each time would delay its checks
        if (monitoringJob?.isActive == true) return
        lastActivityCheckMs = System.currentTimeMillis() - 60_000L
        monitoringJob = serviceScope.launch {
            resetAtMidnightIfNeeded()
            var minuteTicks = 0
            while (true) {
                delay(60_000L)
                minuteTicks++
                resetAtMidnightIfNeeded()

                if (!PermissionUtils.hasUsageStatsPermission(this@VacationNoticeService)) {
                    continuousActiveMinutes = 0
                    continue
                }

                if (wasPhoneActiveInLastMinute()) {
                    continuousActiveMinutes++
                    if (continuousActiveMinutes >= BREAK_THRESHOLD_MINUTES) {
                        sendVacationNotice()
                        continuousActiveMinutes = 0
                    }
                } else {
                    continuousActiveMinutes = 0
                }

                val todayUsageMap = UsageStatsCalculator.getTodayUsageMap(this@VacationNoticeService)
                checkDailyGoalAlert(todayUsageMap.values.sum())
                checkAppLimits(todayUsageMap)
                checkBedtimeWindDown()
                if (minuteTicks % 15 == 0) {
                    WidgetSyncHelper.updateAllWidgets(this@VacationNoticeService)
                }
            }
        }
    }

    private fun checkBedtimeWindDown() {
        val settings = cachedSettings
        if (!settings.bedtimeEnabled) return
        val night = BedtimeLogic.windowStartDate(
            now = LocalDateTime.now(),
            startHour = settings.bedtimeStartHour,
            startMinute = settings.bedtimeStartMinute,
            endHour = settings.bedtimeEndHour,
            endMinute = settings.bedtimeEndMinute
        )?.toString() ?: return
        val prefs = getSharedPreferences(GOAL_ALERT_PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_BEDTIME_SENT_FOR, null) != night &&
            NotificationHelper.sendBedtimeWindDownNotification(this)
        ) {
            prefs.edit().putString(KEY_BEDTIME_SENT_FOR, night).apply()
        }
    }

    private suspend fun checkDailyGoalAlert(usedMillis: Long) {
        val goalManager = GoalManager(this)
        val goalHours = try {
            withTimeoutOrNull(1_000L) {
                goalManager.dailyGoalFlow.first()
            } ?: 4L
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            return
        }

        val prefs = getSharedPreferences(GOAL_ALERT_PREFS, Context.MODE_PRIVATE)
        val highestSent = ServiceAlertFormatter.GOAL_THRESHOLDS
            .firstOrNull { prefs.getBoolean("alert_$it", false) } ?: 0
        val threshold = ServiceAlertFormatter.nextGoalThreshold(usedMillis, goalHours, highestSent) ?: return
        if (sendGoalAlert(threshold, goalHours, usedMillis)) {
            prefs.edit().putBoolean("alert_$threshold", true).apply()
        }
    }

    private suspend fun checkAppLimits(todayUsageMap: Map<String, Long>) {
        val limits = try {
            withTimeoutOrNull(1_000L) {
                AppLimitManager(this@VacationNoticeService).getAllLimits()
            } ?: emptyMap()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            return
        }

        if (limits.isEmpty()) return
        val pm = packageManager

        limits.forEach { (pkg, limitMinutes) ->
            if (limitMinutes <= 0L) return@forEach
            val usedMillis = todayUsageMap[pkg] ?: 0L
            if (usedMillis <= 0L) return@forEach
            val usedMinutes = TimeUnit.MILLISECONDS.toMinutes(usedMillis)
            val percent = ((usedMinutes * 100L) / limitMinutes).toInt()
            val threshold = when {
                percent >= 100 -> 100
                percent >= 80 -> 80
                percent >= 50 -> 50
                else -> null
            } ?: return@forEach

            val appName = UsageStatsCalculator.resolveAppLabel(pm, pkg)
            NotificationHelper.sendLimitAlert(
                context = this,
                packageName = pkg,
                appName = appName,
                percent = threshold
            )
        }
    }

    /** Returns false when nothing was shown, so the alert can still go out once notifications are allowed. */
    private fun sendGoalAlert(percent: Int, goalHours: Long, usedMillis: Long): Boolean {
        if (!PermissionUtils.hasNotificationPermission(this)) return false
        val alert = ServiceAlertFormatter.formatGoalAlert(percent, goalHours, usedMillis)

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, NotificationHelper.ALERTS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(NotificationHelper.openTabIntent(this, AppTab.GOALS))
            .setAutoCancel(true)
            .build()

        manager.notify(9000 + percent, notification)
        return true
    }

    private fun resetAtMidnightIfNeeded() {
        val today = LocalDate.now().toString()
        val prefs = getSharedPreferences(GOAL_ALERT_PREFS, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_LAST_RESET_DATE, null)
        if (ServiceAlertFormatter.shouldResetForDate(savedDate, today)) {
            // Bedtime runs past midnight, so its marker has to outlive the daily reset
            val bedtimeSentFor = prefs.getString(KEY_BEDTIME_SENT_FOR, null)
            prefs.edit()
                .clear()
                .putString(KEY_LAST_RESET_DATE, today)
                .putString(KEY_BEDTIME_SENT_FOR, bedtimeSentFor)
                .apply()
            NotificationHelper.resetDailyAlerts(this)
            PickupTracker.resetForDate(this)
            snoozeUntilMap.clear()
            continuousActiveMinutes = 0
        }
    }

    private fun wasPhoneActiveInLastMinute(): Boolean {
        val now = System.currentTimeMillis()
        val windowStart = if (lastActivityCheckMs in 1 until now) {
            maxOf(lastActivityCheckMs, now - 90_000L)
        } else {
            now - 60_000L
        }
        lastActivityCheckMs = now

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val currentlyAwakeUnlocked = (powerManager?.isInteractive == true) &&
            !(keyguardManager?.isKeyguardLocked ?: false)

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        var sawExternalAppActivity = false
        var sawScreenOffOrLocked = false
        var recoveredAfterScreenOff = false

        try {
            val events = usm.queryEvents(windowStart, now)
            val event = UsageEvents.Event()
            val resumedType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_FOREGROUND
            }

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                when (event.eventType) {
                    resumedType -> {
                        if (event.packageName != packageName) {
                            sawExternalAppActivity = true
                            if (sawScreenOffOrLocked) recoveredAfterScreenOff = true
                        }
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_SHOWN -> {
                        sawScreenOffOrLocked = true
                        recoveredAfterScreenOff = false
                    }
                    UsageEvents.Event.SCREEN_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_HIDDEN -> {
                        if (sawScreenOffOrLocked) recoveredAfterScreenOff = true
                    }
                }
            }
        } catch (_: SecurityException) {
            return false
        }

        if (sawScreenOffOrLocked && !recoveredAfterScreenOff) return false
        return currentlyAwakeUnlocked || sawExternalAppActivity
    }

    private fun sendVacationNotice() {
        if (!PermissionUtils.hasNotificationPermission(this)) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, NotificationHelper.ALERTS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Take a 1 Minute Break")
            .setContentText("You've been on your phone for 45 minutes. Rest your eyes.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "You've been on your phone for 45 minutes.\n\n" +
                        "Rest your eyes\n" +
                        "Take a deep breath\n" +
                        "Stand up and stretch\n\n" +
                        "\"You will never have this day again.\""
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(NotificationHelper.openTabIntent(this, AppTab.HOME))
            .setAutoCancel(true)
            .build()
        manager.notify(1001, notification)
    }

    private fun buildForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, NotificationHelper.SERVICE_STATUS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Sand Hour is active")
            .setContentText("Monitoring screen time — goal alerts & break reminders active")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(NotificationHelper.openTabIntent(this, AppTab.HOME))
            .setOngoing(true)
            .build()
    }

    private fun createChannels() {
        NotificationHelper.ensureChannel(
            context = this,
            channelId = NotificationHelper.SERVICE_STATUS_CHANNEL_ID,
            name = "Monitoring Status",
            importance = NotificationManager.IMPORTANCE_LOW,
            descriptionText = "Persistent status notification while Sand Hour monitors screen time"
        )
        NotificationHelper.ensureChannel(
            context = this,
            channelId = NotificationHelper.ALERTS_CHANNEL_ID,
            name = "Screen Time Alerts",
            importance = NotificationManager.IMPORTANCE_HIGH,
            descriptionText = "Daily goal alerts and 45-minute break reminders"
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (unlockReceiverRegistered) {
            runCatching { unregisterReceiver(userPresentReceiver) }
            unlockReceiverRegistered = false
        }
        overlayJob?.cancel()
        overlayJob = null
        monitoringJob?.cancel()
        monitoringJob = null
        if (::overlayController.isInitialized) {
            overlayController.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
