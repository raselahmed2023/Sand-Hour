package com.example.yourhour

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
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
            else -> GoalAlertMessage("YourHour Alert", "Screen time check-in")
        }
    }

    fun shouldResetForDate(savedDate: String?, currentDate: String): Boolean {
        return savedDate.isNullOrBlank() || savedDate != currentDate
    }
}

class VacationNoticeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitoringJob: Job? = null

    private var continuousActiveMinutes = 0
    private var lastActivityCheckMs = 0L

    companion object {
        private const val FOREGROUND_NOTIF_ID = 999
        private const val GOAL_ALERT_PREFS = "goal_alert_prefs"
        private const val KEY_LAST_RESET_DATE = "last_reset_date"
        private const val BREAK_THRESHOLD_MINUTES = 45
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels()
        startForeground(FOREGROUND_NOTIF_ID, buildForegroundNotification())
        startMonitoring()
        return START_STICKY
    }

    private fun startMonitoring() {
        monitoringJob?.cancel()
        lastActivityCheckMs = System.currentTimeMillis() - 60_000L
        monitoringJob = serviceScope.launch {
            resetAtMidnightIfNeeded()
            while (true) {
                delay(60_000L)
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
            }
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

        if (goalHours <= 0L) return

        val usedPercent = TimeMath.rawGoalPercent(usedMillis, goalHours)
        val prefs = getSharedPreferences(GOAL_ALERT_PREFS, Context.MODE_PRIVATE)
        when {
            usedPercent >= 100 && !prefs.getBoolean("alert_100", false) -> {
                sendGoalAlert(100, goalHours, usedMillis)
                prefs.edit().putBoolean("alert_100", true).apply()
            }
            usedPercent >= 80 && !prefs.getBoolean("alert_80", false) -> {
                sendGoalAlert(80, goalHours, usedMillis)
                prefs.edit().putBoolean("alert_80", true).apply()
            }
            usedPercent >= 50 && !prefs.getBoolean("alert_50", false) -> {
                sendGoalAlert(50, goalHours, usedMillis)
                prefs.edit().putBoolean("alert_50", true).apply()
            }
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

    private fun sendGoalAlert(percent: Int, goalHours: Long, usedMillis: Long) {
        if (!PermissionUtils.hasNotificationPermission(this)) return
        val alert = ServiceAlertFormatter.formatGoalAlert(percent, goalHours, usedMillis)

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, NotificationHelper.ALERTS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(9000 + percent, notification)
    }

    private fun resetAtMidnightIfNeeded() {
        val today = LocalDate.now().toString()
        val prefs = getSharedPreferences(GOAL_ALERT_PREFS, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_LAST_RESET_DATE, null)
        if (ServiceAlertFormatter.shouldResetForDate(savedDate, today)) {
            prefs.edit()
                .clear()
                .putString(KEY_LAST_RESET_DATE, today)
                .apply()
            NotificationHelper.resetDailyAlerts(this)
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
            .setAutoCancel(true)
            .build()
        manager.notify(1001, notification)
    }

    private fun buildForegroundNotification(): Notification {
        return NotificationCompat.Builder(this, NotificationHelper.SERVICE_STATUS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("YourHour is active")
            .setContentText("Monitoring screen time — goal alerts & break reminders active")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    private fun createChannels() {
        NotificationHelper.ensureChannel(
            context = this,
            channelId = NotificationHelper.SERVICE_STATUS_CHANNEL_ID,
            name = "Monitoring Status",
            importance = NotificationManager.IMPORTANCE_LOW,
            descriptionText = "Persistent status notification while YourHour monitors screen time"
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
        monitoringJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
