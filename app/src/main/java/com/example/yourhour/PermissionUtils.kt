package com.example.yourhour

import android.Manifest
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

object PermissionUtils {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun createOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun createAppInfoIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }

    /** Some devices lack individual settings screens; fall back to this app's own settings page. */
    fun openSettingsSafely(context: Context, intent: Intent) {
        for (candidate in listOf(intent, createAppInfoIntent(context))) {
            try {
                context.startActivity(candidate)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next one
            } catch (_: SecurityException) {
                // Try the next one
            }
        }
    }

    /**
     * Starts [VacationNoticeService] only when Usage Access is granted, catching
     * Android 12+ foreground-service start restrictions cleanly.
     */
    fun startMonitoringServiceSafely(context: Context): Boolean {
        if (!hasUsageStatsPermission(context)) return false
        val serviceIntent = Intent(context, VacationNoticeService::class.java)
        return try {
            context.startForegroundService(serviceIntent)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }
}
