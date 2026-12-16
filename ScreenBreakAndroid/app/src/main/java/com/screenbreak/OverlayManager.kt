package com.screenbreak

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos

/** What a break screen says. */
data class BreakContent(
    val kind: Kind,
    val totalSec: Int,
    val tip: String,
    val cheer: String,
    val progress: String,
    val streak: String?,
    val run: Int,
    val holdToSkipSec: Int,
    val autoResume: Boolean,
    /** Null once this break has been snoozed. */
    val snoozeLabel: String?,
    val skippedText: String?,
)

/** Smooth 60fps circular countdown ring with optional breathing halo on mind breaks. */
private class SmoothRingView(
    context: Context,
    private val accentColor: Int,
    private val doneColor: Int,
    private val showBreather: Boolean,
) : View(context) {
    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var isDone: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var breathScale: Float = 0.65f
        set(value) {
            field = value
            if (showBreather) invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x22FFFFFF
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val breathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val oval = RectF()

    override fun onDraw(canvas: Canvas) {
        val size = minOf(width, height).toFloat()
        val stroke = resources.displayMetrics.density * 7f
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke
        arcPaint.color = if (isDone) doneColor else accentColor

        val pad = stroke / 2f + resources.displayMetrics.density * 4f
        val left = (width - size) / 2f + pad
        val top = (height - size) / 2f + pad
        oval.set(left, top, left + size - 2 * pad, top + size - 2 * pad)

        if (showBreather && !isDone) {
            breathPaint.color = (accentColor and 0x00FFFFFF) or 0x2E000000
            val maxR = (size - 2 * pad) / 2f - stroke
            canvas.drawCircle(width / 2f, height / 2f, maxR * breathScale, breathPaint)
        }

        canvas.drawOval(oval, trackPaint)
        canvas.drawArc(oval, -90f, 360f * progress, false, arcPaint)
    }
}

/**
 * Draws a break full screen on top of whatever app is open.
 * Uses Choreographer for smooth 60fps ring and hold-to-skip animations.
 */
class OverlayManager(private val app: Context) {
    private val wm = app.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val choreographer = Choreographer.getInstance()

    private var view: View? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var endAtElapsedMs: Long = 0L
    private var totalMs: Long = 1L
    private var startAtElapsedMs: Long = 0L
    private var notifiedZero = false
    private var scheduledAutoEnd = false

    var onEnd: (() -> Unit)? = null
    var onSnooze: (() -> Unit)? = null
    var onSkip: (() -> Unit)? = null
    var onCountdownZero: (() -> Unit)? = null
    val showing: Boolean get() = view != null

    private fun dp(v: Int) = (v * app.resources.displayMetrics.density).toInt()

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false, center: Boolean = true) =
        TextView(app).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            if (center) gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun pill(label: String, filled: Boolean, compact: Boolean = false, onClick: () -> Unit) = TextView(app).apply {
        text = label
        maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 14f else 15f)
        setTextColor(if (filled) 0xFF0E1415.toInt() else 0xFFFFFFFF.toInt())
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(if (compact) 14 else 22), dp(12), dp(if (compact) 14 else 22), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            if (filled) setColor(0xFFFFFFFF.toInt()) else setStroke(dp(1), 0x66FFFFFF.toInt())
            if (!filled) setColor(0x18FFFFFF)
        }
        setOnClickListener { onClick() }
    }

    private fun accentFor(kind: Kind) = when (kind) {
        Kind.EYE -> 0xFF8BC7F2.toInt()
        Kind.MINDFUL -> 0xFFB8A3F2.toInt()
        Kind.STRETCH -> 0xFFFAB873.toInt()
    }

    private fun overlayParams(width: Int, height: Int, flags: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or flags,
        PixelFormat.TRANSLUCENT
    )

    fun show(content: BreakContent, remainingMs: () -> Long) {
        if (view != null) return
        val kind = content.kind
        val white = 0xFFFFFFFF.toInt()
        val soft = 0xD9FFFFFF.toInt()
        val muted = 0x8CFFFFFF.toInt()
        val green = 0xFF8FDEA3.toInt()
        val accent = accentFor(kind)

        notifiedZero = false
        scheduledAutoEnd = false
        val remNowMs = remainingMs().coerceAtLeast(0L)
        totalMs = (content.totalSec * 1000L).coerceAtLeast(1L)
        startAtElapsedMs = SystemClock.elapsedRealtime()
        endAtElapsedMs = startAtElapsedMs + remNowMs

        val ring = SmoothRingView(app, accent, green, showBreather = kind == Kind.MINDFUL)
        val time = text("", 48f, white).apply {
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        val breathLabel = text("", 12f, accent, bold = true).apply {
            visibility = if (kind == Kind.MINDFUL) View.VISIBLE else View.GONE
        }
        val ringCenter = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(time)
            addView(breathLabel)
        }
        val ringBox = FrameLayout(app).apply {
            addView(ring, FrameLayout.LayoutParams(dp(196), dp(196), Gravity.CENTER))
            addView(ringCenter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }

        val statusMessage = text("", 14f, soft)
        val hintText = text("", 12f, muted).apply { setPadding(0, dp(4), 0, 0) }

        // Hold-to-skip pill with smooth 60fps fill
        val holdSec = content.holdToSkipSec.coerceAtLeast(1)
        val skipBg = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0x12FFFFFF)
        }
        val skipFillDrawable = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(0x70FF9800)
        }
        val skipClip = ClipDrawable(skipFillDrawable, Gravity.START, ClipDrawable.HORIZONTAL)
        val skipLayers = LayerDrawable(arrayOf<Drawable>(skipBg, skipClip))
        val defaultSkipLabel = "Hold to skip"
        val skipButton = TextView(app).apply {
            text = defaultSkipLabel
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(0x9EFFFFFF.toInt())
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = skipLayers
        }

        var holdStartMs = -1L
        val holdDurationMs = holdSec * 1000L
        skipButton.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    holdStartMs = SystemClock.elapsedRealtime()
                    hintText.text = ""
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (holdStartMs >= 0L) {
                        val elapsedHold = SystemClock.elapsedRealtime() - holdStartMs
                        holdStartMs = -1L
                        skipClip.level = 0
                        skipButton.text = defaultSkipLabel
                        if (elapsedHold < holdDurationMs && event.actionMasked == MotionEvent.ACTION_UP) {
                            val secLeft = Math.ceil((endAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000.0).toInt()
                            hintText.text = "Just ${breakClock(secLeft)} left — rest a moment longer."
                        }
                    }
                    true
                }
                else -> false
            }
        }

        val buttons = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            if (content.snoozeLabel != null) {
                addView(
                    pill(content.snoozeLabel, filled = false, compact = true) { answer(onSnooze) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                )
            }
            addView(skipButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val column = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(34), dp(36), dp(34), dp(36))
            addView(text(Tips.headline(kind), 15f, accent, bold = false).apply { setPadding(0, 0, 0, dp(22)) })
            addView(ringBox, LinearLayout.LayoutParams(dp(196), dp(196)).apply { bottomMargin = dp(24) })
            addView(text(content.tip, 18f, soft).apply { setPadding(0, 0, 0, dp(10)) })
            addView(statusMessage.apply { setPadding(0, dp(4), 0, dp(2)) })
            addView(hintText.apply { setPadding(0, 0, 0, dp(24)) })
            addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val footer = content.skippedText ?: content.streak ?: content.progress
            val footerColor = if (content.skippedText != null) 0xBFFF9800.toInt() else 0x66FFFFFF
            addView(text(footer, 12f, footerColor).apply { setPadding(0, dp(16), 0, 0) })
        }

        val root = FrameLayout(app).apply {
            setBackgroundColor(0xF6070B11.toInt())
            addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        root.setOnClickListener {
            if (SystemClock.elapsedRealtime() >= endAtElapsedMs) answer(onEnd)
        }

        val keepOn = if (kind == Kind.STRETCH) 0 else WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val lp = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            keepOn or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        wm.addView(root, lp)
        view = root

        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (view == null) return
                val now = SystemClock.elapsedRealtime()
                val remMs = (endAtElapsedMs - now).coerceAtLeast(0L)
                val remSec = Math.ceil(remMs / 1000.0).toInt()
                val over = remMs == 0L

                ring.progress = (1.0f - remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                ring.isDone = over
                time.text = breakClock(remSec)
                time.setTextColor(if (over) green else white)

                if (kind == Kind.MINDFUL && !over) {
                    val cycleSec = ((now - startAtElapsedMs) / 1000.0) % 16.0
                    val (label, scale) = when {
                        cycleSec < 4.0 -> {
                            val k = cycleSec / 4.0
                            "Inhale" to (0.52 + 0.43 * (0.5 - cos(k * PI) / 2.0))
                        }
                        cycleSec < 8.0 -> "Hold" to 0.95
                        cycleSec < 12.0 -> {
                            val k = (cycleSec - 8.0) / 4.0
                            "Exhale" to (0.95 - 0.43 * (0.5 - cos(k * PI) / 2.0))
                        }
                        else -> "Hold" to 0.52
                    }
                    breathLabel.text = label
                    ring.breathScale = scale.toFloat()
                } else {
                    breathLabel.visibility = View.GONE
                }

                if (holdStartMs >= 0L && !over) {
                    val heldMs = (now - holdStartMs).coerceAtLeast(0L)
                    val frac = (heldMs.toFloat() / holdDurationMs.toFloat()).coerceIn(0f, 1f)
                    skipClip.level = (frac * 10_000f).toInt()
                    skipButton.text = "Keep holding…"
                    if (heldMs >= holdDurationMs) {
                        holdStartMs = -1L
                        answer(onSkip)
                        return
                    }
                }

                if (over) {
                    statusMessage.text = if (content.autoResume) "Rest complete…" else Tips.finished(kind)
                    statusMessage.setTextColor(green)
                    buttons.visibility = View.INVISIBLE
                    hintText.text = ""
                    if (!notifiedZero) {
                        notifiedZero = true
                        onCountdownZero?.invoke()
                        if (content.autoResume && !scheduledAutoEnd) {
                            scheduledAutoEnd = true
                            handler.postDelayed({ answer(onEnd) }, 1200L)
                        }
                    }
                }

                if (now - endAtElapsedMs > 60_000 && lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0) {
                    lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                    runCatching { wm.updateViewLayout(root, lp) }
                }
                choreographer.postFrameCallback(this)
            }
        }
        frameCallback = cb
        choreographer.postFrameCallback(cb)
    }

    fun dismiss() {
        frameCallback?.let { choreographer.removeFrameCallback(it) }
        frameCallback = null
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    private fun answer(report: (() -> Unit)?) {
        if (view == null) return
        dismiss()
        report?.invoke()
    }
}

/** Floating non-focus-stealing pre-break countdown pill with smooth 60fps progress bar. */
class PreBreakPillManager(private val app: Context) {
    private val wm = app.getSystemService(WindowManager::class.java)
    private val choreographer = Choreographer.getInstance()

    private var view: View? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var targetEndElapsedMs: Long = 0L
    private var totalMs: Long = 30_000L
    private var titleView: TextView? = null
    private var subView: TextView? = null
    private var snoozeBtn: TextView? = null
    private var barClip: ClipDrawable? = null

    val showing: Boolean get() = view != null

    private fun dp(v: Int) = (v * app.resources.displayMetrics.density).toInt()

    fun showOrUpdate(
        kind: Kind,
        remainingSec: Double,
        totalSec: Int,
        canSnooze: Boolean,
        onStartNow: () -> Unit,
        onSnooze: () -> Unit,
    ) {
        val estimatedEnd = SystemClock.elapsedRealtime() + (remainingSec * 1000.0).toLong()
        totalMs = (totalSec.coerceAtLeast(1) * 1000L)

        if (view != null) {
            if (kotlin.math.abs(estimatedEnd - targetEndElapsedMs) > 900L) {
                targetEndElapsedMs = estimatedEnd
            }
            subView?.text = Tips.headline(kind)
            snoozeBtn?.visibility = if (canSnooze) View.VISIBLE else View.GONE
            return
        }

        targetEndElapsedMs = estimatedEnd

        val title = TextView(app).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(typeface, Typeface.BOLD)
        }
        titleView = title

        val sub = TextView(app).apply {
            text = Tips.headline(kind)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(0xB3FFFFFF.toInt())
            maxLines = 1
        }
        subView = sub

        val startBtn = TextView(app).apply {
            text = "Start"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(0xFF0A1416.toInt())
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF5EEAD4.toInt())
            }
            setOnClickListener { dismiss(); onStartNow() }
        }

        val snooze = TextView(app).apply {
            text = "Snooze"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0x22FFFFFF)
            }
            visibility = if (canSnooze) View.VISIBLE else View.GONE
            setOnClickListener { dismiss(); onSnooze() }
        }
        snoozeBtn = snooze

        val row = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addView(LinearLayout(app).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(sub)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            addView(startBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            })
            addView(snooze)
        }

        val trackDrawable = GradientDrawable().apply { setColor(0x1FFFFFFF) }
        val fillDrawable = GradientDrawable().apply { setColor(0xCC5EEAD4.toInt()) }
        val clip = ClipDrawable(fillDrawable, Gravity.START, ClipDrawable.HORIZONTAL)
        barClip = clip
        val bar = View(app).apply {
            background = LayerDrawable(arrayOf<Drawable>(trackDrawable, clip))
        }

        val card = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xF0121924.toInt())
                setStroke(dp(1), 0x33FFFFFF)
            }
            clipToOutline = true
            addView(row)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4)))
        }

        val lp = WindowManager.LayoutParams(
            minOf(app.resources.displayMetrics.widthPixels - dp(28), dp(420)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(76)
        }

        runCatching {
            wm.addView(card, lp)
            view = card
        }.onFailure { return }

        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (view == null) return
                val remMs = (targetEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                val sec = Math.ceil(remMs / 1000.0).toInt().coerceAtLeast(1)
                title.text = if (sec >= 60) "Break in ${breakClock(sec)}" else "Break in ${sec}s"
                val frac = (remMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                clip.level = (frac * 10_000f).toInt()
                choreographer.postFrameCallback(this)
            }
        }
        frameCallback = cb
        choreographer.postFrameCallback(cb)
    }

    fun dismiss() {
        frameCallback?.let { choreographer.removeFrameCallback(it) }
        frameCallback = null
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        titleView = null
        subView = null
        snoozeBtn = null
        barClip = null
    }
}
