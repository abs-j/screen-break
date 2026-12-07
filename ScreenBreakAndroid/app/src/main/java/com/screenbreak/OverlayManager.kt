package com.screenbreak

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.content.res.ColorStateList

/** What a break screen says. */
data class BreakContent(
    val kind: Kind,
    val totalSec: Int,
    val tip: String,
    val cheer: String,
    val progress: String,
    /** Null once this break has been snoozed. */
    val snoozeLabel: String?,
    val skippedText: String?,
)

/**
 * Draws a break full screen on top of whatever app is open. It counts down to zero,
 * then waits for a tap anywhere. Needs the "display over other apps" permission.
 */
class OverlayManager(private val app: Context) {
    private val wm = app.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var view: View? = null
    private var ticker: Runnable? = null

    var onEnd: (() -> Unit)? = null
    var onSnooze: (() -> Unit)? = null
    var onSkip: (() -> Unit)? = null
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
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 14f else 16f)
        setTextColor(if (filled) 0xFF0E1415.toInt() else 0xFFFFFFFF.toInt())
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(if (compact) 8 else 24), dp(12), dp(if (compact) 8 else 24), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            if (filled) setColor(0xFFFFFFFF.toInt()) else setStroke(dp(1), 0x99FFFFFF.toInt())
        }
        setOnClickListener { onClick() }
    }

    private fun overlayParams(width: Int, height: Int, flags: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or flags,
        PixelFormat.TRANSLUCENT)

    /** [remaining] gives the seconds left. */
    fun show(content: BreakContent, remaining: () -> Int) {
        if (view != null) return
        val kind = content.kind
        val white = 0xFFFFFFFF.toInt()
        val soft = 0xBFFFFFFF.toInt()
        val green = 0xFF8FDEA3.toInt()

        val icon = ImageView(app).apply {
            setImageResource(if (kind == Kind.STRETCH) R.drawable.ic_walk else R.drawable.ic_stat_eye)
            imageTintList = ColorStateList.valueOf(white)
        }
        val time = text("", 88f, white).apply { typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL) }
        val bar = ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = content.totalSec
            progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
        }
        val message = text(content.cheer, 16f, soft, bold = true)
        val buttons = LinearLayout(app)
        val column = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(32), dp(32), dp(32))
            addView(icon, LinearLayout.LayoutParams(dp(64), dp(64)))
            addView(text(Tips.headline(kind), 22f, white, bold = true).apply { setPadding(0, dp(20), 0, dp(8)) })
            addView(text(content.tip, 16f, soft))
            if (kind == Kind.STRETCH) addView(text("Fill up your glass and drink some water", 15f, 0xFF8AB4F8.toInt(), bold = true)
                .apply { setPadding(0, dp(12), 0, 0) })
            addView(time, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(20); bottomMargin = dp(8) })
            addView(bar, LinearLayout.LayoutParams(dp(240), dp(6)).apply { bottomMargin = dp(16) })
            addView(message.apply { setPadding(0, 0, 0, dp(20)) })
            addView(buttons.apply {
                orientation = LinearLayout.HORIZONTAL
                if (content.snoozeLabel != null) addView(pill(content.snoozeLabel, filled = false, compact = true) { answer(onSnooze) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f).apply { marginEnd = dp(8) })
                addView(pill("Skip", filled = false, compact = true) { answer(onSkip) },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(10) })
            addView(text(content.progress, 14f, 0x99FFFFFF.toInt()).apply { setPadding(0, dp(20), 0, 0) })
            if (content.skippedText != null) addView(text(content.skippedText, 14f, 0xFFFFB74D.toInt()).apply { setPadding(0, dp(6), 0, 0) })
        }
        val root = FrameLayout(app).apply {
            setBackgroundColor(0xFA000000.toInt())
            addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        root.setOnClickListener { if (remaining() <= 0) answer(onEnd) }
        // Short breaks keep the screen on so you can look away; stretching is a good time to lock the phone.
        val keepOn = if (kind == Kind.STRETCH) 0 else WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val lp = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            keepOn or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        wm.addView(root, lp)
        view = root

        val endedAt = SystemClock.elapsedRealtime() + remaining() * 1000L
        val tick = object : Runnable {
            override fun run() {
                val r = remaining()
                time.text = breakClock(r)
                bar.progress = (content.totalSec - r).coerceIn(0, content.totalSec)
                val over = r <= 0
                val color = if (over) green else white
                time.setTextColor(color)
                bar.progressTintList = ColorStateList.valueOf(color)
                message.text = if (over) Tips.finished(kind) else content.cheer
                message.setTextColor(if (over) green else soft)
                // Kept in place, so nothing jumps when the countdown ends.
                if (over) buttons.visibility = View.INVISIBLE
                // A minute after the countdown ends, let the screen sleep again to spare the battery.
                if (SystemClock.elapsedRealtime() - endedAt > 60_000 && lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0) {
                    lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                    runCatching { wm.updateViewLayout(root, lp) }
                }
                handler.postDelayed(this, 500)
            }
        }
        ticker = tick
        tick.run()
    }

    /** Close the overlay without reporting an answer (the break was resolved elsewhere). */
    fun dismiss() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    private fun answer(report: (() -> Unit)?) {
        if (view == null) return
        dismiss()
        report?.invoke()
    }
}
