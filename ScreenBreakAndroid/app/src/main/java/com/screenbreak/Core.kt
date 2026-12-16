package com.screenbreak

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.ceil

data class UiState(
    val nextKind: Kind = Kind.EYE,
    val minutes: Int = 20,
    val paused: Boolean = false,
    val screenOn: Boolean = true,
    val today: DayStats = DayStats(),
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val running: Boolean = false,
    val idle: Boolean = false,
    val smart: Boolean = false,
    /** Seconds left on the open break, zero once it can be ended. Null when no break is open. */
    val breakLeftSec: Int? = null,
    val breakTotalSec: Int = 30,
    val breakEndElapsedMs: Long = 0L,
    /** Pre-break countdown state when inside the configured lead window. */
    val preBreakLeftSec: Int? = null,
    val preBreakTotalSec: Int = 30,
    val preBreakEndElapsedMs: Long = 0L,
    /** Seconds left on an active snooze. Null when nothing is snoozed. */
    val snoozeLeftSec: Int? = null,
    val canSnooze: Boolean = false,
    val canSnoozeUpcoming: Boolean = false,
    /** A due break is waiting for a call to end. */
    val held: Boolean = false,
)

/** Process-wide holder shared by the service, the notification actions and the UI. */
object Core : BreakEvents {
    private lateinit var app: Context
    private lateinit var stats: StatsStore
    lateinit var engine: BreakEngine
        private set
    private lateinit var overlay: OverlayManager
    private lateinit var pill: PreBreakPillManager
    private lateinit var calls: CallSensor
    private lateinit var touch: TouchSensor
    private val chimes = ChimePlayer()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var smartActive = false

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    private var lastStatusText = ""
    private var content: BreakContent? = null
    private var activeBreakEndElapsedMs = 0L
    private var activeBreakTotalSec = 30
    private var preBreakEndElapsedMs = 0L
    private var inAppNotifiedZero = false
    private var inAppScheduledAutoEnd = false

    @Synchronized
    fun init(context: Context) {
        if (::engine.isInitialized) return
        app = context.applicationContext
        Prefs.ensureDefaults(app)
        stats = StatsStore(app)
        engine = BreakEngine({ Prefs.engineConfig(app).copy(smart = smartActive) }, stats, this)
        touch = TouchSensor(app) { engine.userActivity(System.currentTimeMillis()) }
        calls = CallSensor(app)
        pill = PreBreakPillManager(app)
        overlay = OverlayManager(app).also { o ->
            o.onEnd = { endBreak() }
            o.onSnooze = { snooze() }
            o.onSkip = { skip() }
            o.onCountdownZero = { playEndChimeIfEnabled() }
        }
    }

    private fun locked(): Boolean = app.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    fun shutdown() {
        if (::touch.isInitialized) touch.stop()
        if (::pill.isInitialized) pill.dismiss()
        if (::overlay.isInitialized) overlay.dismiss()
    }

    fun setRunning(running: Boolean) {
        _ui.value = _ui.value.copy(running = running)
    }

    fun playTestChime(volumePercent: Int) {
        chimes.playStartChime(volumePercent)
    }

    private fun playStartChimeIfEnabled() {
        if (Prefs.bool(app, "chimeEnabled")) {
            chimes.playStartChime(Prefs.int(app, "chimeVolume"))
        }
    }

    private fun playEndChimeIfEnabled() {
        if (Prefs.bool(app, "chimeEnabled")) {
            chimes.playEndChime(Prefs.int(app, "chimeVolume"))
        }
    }

    // MARK: Events from the engine

    private fun snoozeLabel(kind: Kind): String? =
        if (engine.canSnooze) {
            val mins = Prefs.int(app, "snoozeMinutes")
            val snoozedSec = Math.round(Prefs.seconds(app, kind) * 1.5).toInt()
            Snooze.label(mins, snoozedSec)
        } else null

    private fun showOverlay() {
        val c = content ?: return
        overlay.show(c) { engine.breakRemainingMs(System.currentTimeMillis()) ?: 0L }
    }

    override fun due(kind: Kind) {
        pill.dismiss()
        preBreakEndElapsedMs = 0L
        inAppNotifiedZero = false
        inAppScheduledAutoEnd = false

        val today = stats.today()
        val seconds = engine.breakLengthSec(kind)
        activeBreakTotalSec = seconds
        activeBreakEndElapsedMs = SystemClock.elapsedRealtime() + seconds * 1000L

        val c = BreakContent(
            kind = kind,
            totalSec = seconds,
            tip = Tips.pick(Tips.list(kind), Prefs.nextTipIndex(app, kind)),
            cheer = Tips.pick(Tips.cheers, today.taken),
            progress = Tips.progress(today.taken),
            streak = streakSummary(stats.streak, stats.bestStreak),
            run = stats.streak,
            holdToSkipSec = Prefs.int(app, "holdToSkipSeconds"),
            autoResume = Prefs.bool(app, "autoResumeAfterBreak"),
            snoozeLabel = snoozeLabel(kind),
            skippedText = skippedSummary(today),
        )
        content = c
        playStartChimeIfEnabled()
        if (Settings.canDrawOverlays(app) && !locked()) showOverlay()
    }

    // MARK: Inputs

    fun screenOff(nowMs: Long) { engine.screenOff(nowMs); publish() }
    fun screenOn(nowMs: Long) { engine.screenOn(nowMs); publish() }
    fun tick(nowMs: Long, dtSec: Double) {
        syncSensors()
        engine.tick(
            nowMs, dtSec,
            media = smartActive && Media.videoPlaying(app),
            inCall = calls.inCall(),
            locked = locked(),
        )
        // Bring an open break back up, for example after the service restarted.
        if (engine.isOnBreak && !overlay.showing && engine.screenOn && !locked() && Settings.canDrawOverlays(app)) {
            showOverlay()
        }
        publish()
    }

    /** Smart mode needs the touch sensor, which needs the overlay permission. Without it, counting falls back to screen-on time. */
    private fun syncSensors() {
        val want = Prefs.str(app, "countMode") == "smart" && Settings.canDrawOverlays(app)
        if (want && !touch.active) touch.start()
        if (!want && touch.active) touch.stop()
        smartActive = want && touch.active
    }

    /** Ends the open break, once its countdown has reached zero. */
    fun endBreak() {
        val now = System.currentTimeMillis()
        if (engine.breakRemainingSec(now) == 0) engine.complete(now)
        publish()
    }

    fun snooze() {
        engine.snooze(System.currentTimeMillis())
        publish()
    }

    fun snoozeUpcoming() {
        pill.dismiss()
        preBreakEndElapsedMs = 0L
        engine.snoozeUpcoming(System.currentTimeMillis())
        publish()
    }

    fun skip() {
        engine.skip(System.currentTimeMillis())
        publish()
    }

    fun togglePause() { engine.paused = !engine.paused; publish() }
    fun resetSession() { engine.resetSession(System.currentTimeMillis()); publish() }
    fun breakNow(kind: Kind) {
        pill.dismiss()
        preBreakEndElapsedMs = 0L
        engine.trigger(kind, System.currentTimeMillis())
        publish()
    }

    fun clearStats() {
        stats.clearAll()
        publish()
    }

    // MARK: State

    private fun mins(sec: Double) = ceil(sec / 60).toInt()

    fun statusText(): String {
        val kind = engine.nextKind.title
        engine.snoozeRemainingSec?.let { return "Snoozed: ${kind.lowercase()} back in ${mins(it)} min" }
        engine.preBreakRemainingSec?.let {
            val s = ceil(it).toInt().coerceAtLeast(1)
            return if (s >= 60) "$kind in ${breakClock(s)}" else "$kind in ${s}s"
        }
        return when {
            engine.isOnBreak -> "$kind is open"
            engine.paused -> "Paused"
            engine.held -> "$kind is waiting"
            !engine.screenOn -> "Screen off, timer paused"
            engine.isIdle -> "Idle, timer paused"
            else -> "$kind in ${mins(engine.remainingSec)} min"
        }
    }

    /** Push the latest state to the UI and refresh the quiet status notification and floating pill. */
    fun publish() {
        if (!::engine.isInitialized) return
        val nowMs = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        val breakRemSec = engine.breakRemainingSec(nowMs)

        if (breakRemSec != null) {
            val remainingMs = engine.breakRemainingMs(nowMs) ?: 0L
            val targetEnd = elapsedNow + remainingMs
            if (activeBreakEndElapsedMs == 0L || kotlin.math.abs(targetEnd - activeBreakEndElapsedMs) > 900L) {
                activeBreakEndElapsedMs = targetEnd
            }
            if (breakRemSec == 0 && !overlay.showing) {
                if (!inAppNotifiedZero) {
                    inAppNotifiedZero = true
                    playEndChimeIfEnabled()
                }
                if (Prefs.bool(app, "autoResumeAfterBreak") && !inAppScheduledAutoEnd) {
                    inAppScheduledAutoEnd = true
                    mainHandler.postDelayed({ endBreak() }, 1200L)
                }
            }
        } else {
            activeBreakEndElapsedMs = 0L
            inAppNotifiedZero = false
            inAppScheduledAutoEnd = false
        }

        val preRem = engine.preBreakRemainingSec
        val preTotal = Prefs.int(app, "preBreakPillSeconds").coerceAtLeast(1)
        if (preRem != null && !overlay.showing && engine.screenOn && !locked()) {
            val estEnd = elapsedNow + (preRem * 1000.0).toLong()
            if (preBreakEndElapsedMs == 0L || kotlin.math.abs(estEnd - preBreakEndElapsedMs) > 900L) {
                preBreakEndElapsedMs = estEnd
            }
            if (Settings.canDrawOverlays(app)) {
                pill.showOrUpdate(
                    kind = engine.nextKind,
                    remainingSec = preRem,
                    totalSec = preTotal,
                    canSnooze = engine.canSnoozeUpcoming,
                    onStartNow = { breakNow(engine.nextKind) },
                    onSnooze = { snoozeUpcoming() },
                )
            }
        } else {
            preBreakEndElapsedMs = 0L
            if (pill.showing) pill.dismiss()
        }

        val s = UiState(
            nextKind = engine.nextKind,
            minutes = mins(engine.remainingSec),
            paused = engine.paused,
            screenOn = engine.screenOn,
            today = stats.today(nowMs),
            streak = stats.streak,
            bestStreak = stats.bestStreak,
            running = _ui.value.running,
            idle = engine.isIdle,
            smart = smartActive,
            breakLeftSec = breakRemSec,
            breakTotalSec = activeBreakTotalSec,
            breakEndElapsedMs = activeBreakEndElapsedMs,
            preBreakLeftSec = preRem?.let { ceil(it).toInt().coerceAtLeast(1) },
            preBreakTotalSec = preTotal,
            preBreakEndElapsedMs = preBreakEndElapsedMs,
            snoozeLeftSec = engine.snoozeRemainingSec?.let { ceil(it).toInt() },
            canSnooze = engine.canSnooze,
            canSnoozeUpcoming = engine.canSnoozeUpcoming,
            held = engine.held,
        )
        if (s != _ui.value) _ui.value = s
        if (!engine.isOnBreak && overlay.showing) overlay.dismiss()

        val text = statusText()
        if (text != lastStatusText && _ui.value.running) {
            lastStatusText = text
            Notifier.updateStatus(app, text)
        }
    }
}
