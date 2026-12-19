package com.example.yourhour

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.yourhour.widgets.WidgetSyncHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        PermissionUtils.startMonitoringServiceSafely(context)

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todos = TodoManager(appContext).getTodosSnapshot()
                todos.filter { !it.isDone && it.reminderTime.isNotBlank() }.forEach { todo ->
                    val parsed = ReminderScheduler.parseDisplayTime(todo.reminderTime)
                    if (parsed != null) {
                        val (hour12, minute, isPm) = parsed
                        ReminderScheduler.scheduleReminder(
                            context = appContext,
                            title = todo.title,
                            hour12 = hour12,
                            minute = minute,
                            isPm = isPm,
                            requestCode = todo.requestCode
                        )
                    }
                }
                PrayerReminderScheduler.syncFromSettings(appContext)
                WidgetSyncHelper.schedulePeriodicRefresh(appContext)
                WidgetSyncHelper.updateAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
