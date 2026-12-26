package com.example.yourhour

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class OverlayController(
    context: Context,
    private val onCloseHome: (String) -> Unit,
    private val onSnoozeFiveMin: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Set once the service is destroyed, so work still queued cannot leave an overlay on screen. */
    @Volatile
    private var released = false

    private var pauseView: View? = null
    private var pauseAnimator: ValueAnimator? = null
    private var pausePackageName: String? = null
    private var snoozeUnlockRunnable: Runnable? = null

    private var pillView: View? = null
    private var pillTimerText: TextView? = null
    private var pillMetaText: TextView? = null
    private var pillDotView: View? = null
    private var pillCardView: LinearLayout? = null
    private var pillLayoutParams: WindowManager.LayoutParams? = null
    private var lastPillX: Int = dp(20)
    private var lastPillY: Int = dp(140)

    @Volatile
    var isPauseShowing: Boolean = false
        private set

    @Volatile
    var currentPausePackage: String? = null
        private set

    fun showMindfulPause(
        packageName: String,
        appName: String,
        usedMillis: Long,
        limitMinutes: Long
    ) {
        if (!PermissionUtils.hasOverlayPermission(appContext)) {
            hideAll()
            return
        }
        runOnMain {
            if (isPauseShowing && pausePackageName == packageName) return@runOnMain
            hidePauseInternal()
            hidePillInternal()

            val root = FrameLayout(appContext).apply {
                setBackgroundColor(0xEB121010.toInt())
                isFocusableInTouchMode = true
                requestFocus()
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                        // Tell the service first, or its next check can bring the overlay straight back
                        onCloseHome(pausePackageName ?: packageName)
                        hidePauseInternal()
                        true
                    } else {
                        false
                    }
                }
            }

            val card = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(26), dp(28), dp(26), dp(26))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(26).toFloat()
                    setColor(0xFF201C1A.toInt())
                    setStroke(dp(1), 0xFF423A35.toInt())
                }
            }

            val overline = TextView(appContext).apply {
                text = "MINDFUL PAUSE"
                setTextColor(0xFFE8C59A.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                letterSpacing = 0.16f
                typeface = Typeface.DEFAULT_BOLD
            }

            val title = TextView(appContext).apply {
                text = "Take a Breath"
                setTextColor(0xFFF4EDE8.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(6), 0, dp(4))
            }

            val subtitle = TextView(appContext).apply {
                text = "$appName · ${TimeMath.formatDuration(usedMillis)} used (${limitMinutes}m limit)"
                setTextColor(0xFFB3A79F.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
            }

            val phaseText = TextView(appContext).apply {
                text = "Inhale slowly..."
                setTextColor(0xFFE8C59A.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }

            val breathingView = BreathingRingView(appContext).apply {
                layoutParams = LinearLayout.LayoutParams(dp(148), dp(148)).apply {
                    topMargin = dp(20)
                    bottomMargin = dp(10)
                }
            }

            val quote = TextView(appContext).apply {
                text = "\"You will never have this day again.\""
                setTextColor(0xFFB3A79F.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(22))
            }

            val primaryBtn = TextView(appContext).apply {
                text = "Close & Return Home"
                setTextColor(0xFF121010.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(14), dp(20), dp(14))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(0xFFE07A5F.toInt())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(10)
                }
                setOnClickListener {
                    onCloseHome(pausePackageName ?: packageName)
                    hidePauseInternal()
                }
            }

            val snoozeBtn = TextView(appContext).apply {
                text = "5 More Minutes (5s)"
                setTextColor(0x66E8C59A)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                isEnabled = false
                setPadding(dp(20), dp(13), dp(20), dp(13))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(24).toFloat()
                    setColor(0x1AE8C59A)
                    setStroke(dp(1), 0x33E8C59A)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    onSnoozeFiveMin(pausePackageName ?: packageName)
                    hidePauseInternal()
                }
            }

            card.addView(overline)
            card.addView(title)
            card.addView(subtitle)
            card.addView(breathingView)
            card.addView(phaseText)
            card.addView(quote)
            card.addView(primaryBtn)
            card.addView(snoozeBtn)

            val cardParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
                marginStart = dp(24)
                marginEnd = dp(24)
            }
            root.addView(card, cardParams)

            val wmParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val added = try {
                windowManager.addView(root, wmParams)
                true
            } catch (_: Exception) {
                false
            }
            if (!added) return@runOnMain

            pauseView = root
            pausePackageName = packageName
            currentPausePackage = packageName
            isPauseShowing = true

            // 6-second calm breathing animation loop (inhale 3s, exhale 3s)
            val anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 6_000L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.RESTART
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { va ->
                    val frac = va.animatedValue as Float
                    val breath = if (frac <= 0.5f) frac * 2f else (1f - frac) * 2f
                    breathingView.updateProgress(breath, frac)
                    phaseText.text = if (frac <= 0.5f) "Inhale slowly..." else "Exhale gently..."
                }
                start()
            }
            pauseAnimator = anim

            // 5-second breath pause countdown before enabling the snooze choice
            var secondsLeft = 5
            val countdownRunnable = object : Runnable {
                override fun run() {
                    if (!isPauseShowing) return
                    if (secondsLeft > 0) {
                        snoozeBtn.text = "5 More Minutes (${secondsLeft}s)"
                        secondsLeft--
                        mainHandler.postDelayed(this, 1_000L)
                    } else {
                        snoozeBtn.isEnabled = true
                        snoozeBtn.text = "5 More Minutes"
                        snoozeBtn.setTextColor(0xFFE8C59A.toInt())
                        snoozeBtn.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(24).toFloat()
                            setColor(0x26E8C59A)
                            setStroke(dp(1), 0x80E8C59A.toInt())
                        }
                    }
                }
            }
            snoozeUnlockRunnable = countdownRunnable
            mainHandler.post(countdownRunnable)
        }
    }

    fun showOrUpdateFloatingPill(
        appName: String,
        sessionElapsedMillis: Long,
        usedTodayMillis: Long,
        limitMinutes: Long
    ) {
        if (!PermissionUtils.hasOverlayPermission(appContext)) {
            hidePill()
            return
        }
        runOnMain {
            if (isPauseShowing) {
                hidePillInternal()
                return@runOnMain
            }

            val accent = OverlayDecisionLogic.computePillAccent(usedTodayMillis, limitMinutes)
            val accentColor = when (accent) {
                PillAccentState.WARM_SAND -> 0xFFE8C59A.toInt()
                PillAccentState.AMBER -> 0xFFF2CC8F.toInt()
                PillAccentState.TERRACOTTA_RED -> 0xFFEF6F6C.toInt()
            }
            val pct = ((usedTodayMillis.coerceAtLeast(0L) * 100L) / (limitMinutes.coerceAtLeast(1L) * 60_000L)).toInt()
            val clockStr = OverlayDecisionLogic.formatSessionClock(sessionElapsedMillis)
            val metaStr = "${appName.take(10)} · ${pct}%"

            if (pillView == null) {
                createAndAttachPill(clockStr, metaStr, accentColor)
            } else {
                updatePillContent(clockStr, metaStr, accentColor)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachPill(clockStr: String, metaStr: String, accentColor: Int) {
        val dot = View(appContext).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
        }

        val timerText = TextView(appContext).apply {
            text = clockStr
            setTextColor(0xFFF4EDE8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.MONOSPACE
            paint.isFakeBoldText = true
        }

        val metaText = TextView(appContext).apply {
            text = " · $metaStr"
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
        }

        val card = LinearLayout(appContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            background = pillBgDrawable(accentColor)
            addView(dot)
            addView(timerText)
            addView(metaText)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastPillX
            y = lastPillY
        }

        val touchSlop = ViewConfiguration.get(appContext).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        card.setOnTouchListener { _, event ->
            val lp = pillLayoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!moved && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        val metrics = appContext.resources.displayMetrics
                        val maxX = (metrics.widthPixels - card.width).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - card.height).coerceAtLeast(0)
                        lp.x = (startX + dx).coerceIn(0, maxX)
                        lp.y = (startY + dy).coerceIn(dp(24), maxY)
                        lastPillX = lp.x
                        lastPillY = lp.y
                        try {
                            windowManager.updateViewLayout(card, lp)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { appContext.startActivity(launchIntent) }
                    }
                    true
                }
                else -> false
            }
        }

        val added = try {
            windowManager.addView(card, params)
            true
        } catch (_: Exception) {
            false
        }
        if (added) {
            pillView = card
            pillCardView = card
            pillDotView = dot
            pillTimerText = timerText
            pillMetaText = metaText
            pillLayoutParams = params
        }
    }

    private fun updatePillContent(clockStr: String, metaStr: String, accentColor: Int) {
        pillTimerText?.text = clockStr
        pillMetaText?.apply {
            text = " · $metaStr"
            setTextColor(accentColor)
        }
        (pillDotView?.background as? GradientDrawable)?.setColor(accentColor)
        pillCardView?.background = pillBgDrawable(accentColor)
    }

    private fun pillBgDrawable(accentColor: Int): GradientDrawable {
        val strokeColor = (accentColor and 0x00FFFFFF) or (0x99 shl 24)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(0xEB201C1A.toInt())
            setStroke(dp(1), strokeColor)
        }
    }

    fun hidePause() {
        runOnMain { hidePauseInternal() }
    }

    fun hidePill() {
        runOnMain { hidePillInternal() }
    }

    fun hideAll() {
        runOnMain {
            hidePauseInternal()
            hidePillInternal()
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        hideAll()
        released = true
    }

    private fun hidePauseInternal() {
        snoozeUnlockRunnable?.let { mainHandler.removeCallbacks(it) }
        snoozeUnlockRunnable = null
        pauseAnimator?.cancel()
        pauseAnimator = null
        pauseView?.let { v ->
            try {
                windowManager.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
        pauseView = null
        pausePackageName = null
        currentPausePackage = null
        isPauseShowing = false
    }

    private fun hidePillInternal() {
        pillView?.let { v ->
            v.setOnTouchListener(null)
            try {
                windowManager.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
        pillView = null
        pillCardView = null
        pillDotView = null
        pillTimerText = null
        pillMetaText = null
        pillLayoutParams = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { if (!released) block() }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            appContext.resources.displayMetrics
        ).toInt()
    }
}

private class BreathingRingView(context: Context) : View(context) {
    private var breathFraction: Float = 0f
    private var cycleFraction: Float = 0f

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
        color = 0xFF332D29.toInt()
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 12f
        strokeCap = Paint.Cap.ROUND
        color = 0xFFE07A5F.toInt()
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x2AE8C59A
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF282320.toInt()
    }
    private val arcRect = RectF()

    fun updateProgress(breath: Float, cycle: Float) {
        breathFraction = breath.coerceIn(0f, 1f)
        cycleFraction = cycle.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = (minOf(width, height) / 2f) - 14f
        if (maxRadius <= 0f) return

        val glowRadius = maxRadius * (0.58f + 0.38f * breathFraction)
        canvas.drawCircle(cx, cy, glowRadius, glowPaint)
        canvas.drawCircle(cx, cy, maxRadius * 0.48f, innerPaint)
        canvas.drawCircle(cx, cy, maxRadius, trackPaint)

        arcRect.set(cx - maxRadius, cy - maxRadius, cx + maxRadius, cy + maxRadius)
        canvas.drawArc(arcRect, -90f, 360f * cycleFraction, false, ringPaint)
    }
}
