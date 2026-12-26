package com.example.yourhour

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.yourhour.widgets.WidgetSyncHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Restarts monitoring and re-arms alarms after a reboot, app update, time zone change or exact-alarm grant. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reason = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> ReminderRefresh.REBOOT
            Intent.ACTION_TIMEZONE_CHANGED -> ReminderRefresh.TIME_ZONE_CHANGED
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> ReminderRefresh.ALARMS_KEPT
            else -> return
        }

        PermissionUtils.startMonitoringServiceSafely(context)

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleAll(appContext, reason)
                FocusTimer.rearm(appContext)
                PrayerReminderScheduler.syncFromSettings(appContext)
                WidgetSyncHelper.schedulePeriodicRefresh(appContext)
                WidgetSyncHelper.updateAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
