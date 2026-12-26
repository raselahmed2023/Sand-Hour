package com.example.yourhour.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProvider
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.yourhour.AppTab
import com.example.yourhour.LifeSection
import com.example.yourhour.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object WidgetPalette {
    val background = ColorProvider(day = Color(0xFF1A1615), night = Color(0xFF1A1615))
    val surface = ColorProvider(day = Color(0xFF201C1A), night = Color(0xFF201C1A))
    val surfaceHigh = ColorProvider(day = Color(0xFF2A2421), night = Color(0xFF2A2421))
    val terracotta = ColorProvider(day = Color(0xFFE07A5F), night = Color(0xFFE07A5F))
    val terracottaSoft = ColorProvider(day = Color(0xFF4B251B), night = Color(0xFF4B251B))
    val warmSand = ColorProvider(day = Color(0xFFE8C59A), night = Color(0xFFE8C59A))
    val calmSage = ColorProvider(day = Color(0xFF81B29A), night = Color(0xFF81B29A))
    val calmSageSoft = ColorProvider(day = Color(0xFF223A2E), night = Color(0xFF223A2E))
    val warmCream = ColorProvider(day = Color(0xFFF4EDE8), night = Color(0xFFF4EDE8))
    val warmTaupe = ColorProvider(day = Color(0xFFB3A79F), night = Color(0xFFB3A79F))
    val danger = ColorProvider(day = Color(0xFFEF6F6C), night = Color(0xFFEF6F6C))
}

object WidgetIntentFactory {
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_AUTO_START_FOCUS = "extra_auto_start_focus"
    const val EXTRA_LIFE_SECTION = "extra_life_section"

    fun launchTabIntent(
        context: Context,
        tab: AppTab,
        autoStartFocus: Boolean = false,
        lifeSection: LifeSection? = null
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, tab.name)
            if (autoStartFocus) {
                putExtra(EXTRA_AUTO_START_FOCUS, true)
            }
            if (lifeSection != null) {
                putExtra(EXTRA_LIFE_SECTION, lifeSection.name)
            }
        }
    }
}

object WidgetRingBitmapFactory {
    fun createProgressRing(
        percentClamped: Int,
        rawPercent: Int,
        ringColorArgb: Int,
        trackColorArgb: Int = 0xFF332D29.toInt(),
        textColorArgb: Int = 0xFFF4EDE8.toInt(),
        sizePx: Int = 180
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = sizePx * 0.11f
        val pad = stroke / 2f + 4f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = trackColorArgb
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ringColorArgb
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColorArgb
            textSize = sizePx * 0.23f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        val sweep = (percentClamped.coerceIn(0, 100) / 100f) * 360f
        if (sweep > 0f) {
            canvas.drawArc(rect, -90f, sweep, false, ringPaint)
        }

        val label = "${rawPercent.coerceAtLeast(0)}%"
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, sizePx / 2f, sizePx / 2f - yOffset, textPaint)
        return bitmap
    }
}

class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        WidgetSyncHelper.updateAllWidgets(applicationContext)
        return Result.success()
    }
}

object WidgetSyncHelper {
    private const val PERIODIC_WORK_NAME = "sandhour_widget_refresh"
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun updateAllWidgets(context: Context) {
        val appContext = context.applicationContext
        runCatching { ScreenTimeWidget().updateAll(appContext) }
        runCatching { HabitsPrayerWidget().updateAll(appContext) }
        runCatching { FocusWidget().updateAll(appContext) }
    }

    fun requestImmediateRefresh(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            updateAllWidgets(appContext)
        }
    }

    fun schedulePeriodicRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
