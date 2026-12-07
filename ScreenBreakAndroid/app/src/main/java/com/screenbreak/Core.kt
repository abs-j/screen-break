package com.screenbreak

import android.app.KeyguardManager
import android.content.Context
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
    val running: Boolean = false,
    val idle: Boolean = false,
    val smart: Boolean = false,
    /** Seconds left on the open break, zero once it can be ended. Null when no break is open. */
    val breakLeftSec: Int? = null,
    /** Seconds left on an active snooze. Null when nothing is snoozed. */
    val snoozeLeftSec: Int? = null,
    val canSnooze: Boolean = false,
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
    private lateinit var calls: CallSensor
    private lateinit var touch: TouchSensor
    @Volatile private var smartActive = false

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui

    private var lastStatusText = ""
    private var content: BreakContent? = null

    @Synchronized
    fun init(context: Context) {
        if (::engine.isInitialized) return
        app = context.applicationContext
        stats = StatsStore(app)
        engine = BreakEngine({ Prefs.engineConfig(app).copy(smart = smartActive) }, stats, this)
        touch = TouchSensor(app) { engine.userActivity(System.currentTimeMillis()) }
        calls = CallSensor(app)
        overlay = OverlayManager(app).also { o ->
            o.onEnd = { endBreak() }
            o.onSnooze = { snooze() }
            o.onSkip = { skip() }
        }
    }

    private fun locked(): Boolean = app.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    fun shutdown() {
        if (::touch.isInitialized) touch.stop()
        if (::overlay.isInitialized) overlay.dismiss()
    }

    fun setRunning(running: Boolean) {
        _ui.value = _ui.value.copy(running = running)
    }

    // MARK: Events from the engine

    /** The snooze button, or null once this break has used its one snooze. */
    private fun snoozeLabel(): String? =
        if (engine.canSnooze) Snooze.label(Prefs.int(app, "snoozeMinutes")) else null

    private fun showOverlay() {
        val c = content ?: return
        overlay.show(c) { engine.breakRemainingSec(System.currentTimeMillis()) ?: 0 }
    }

    override fun due(kind: Kind) {
        val today = stats.today()
        val seconds = Prefs.seconds(app, kind)
        val c = BreakContent(
            kind, seconds,
            tip = Tips.pick(Tips.list(kind), Prefs.nextTipIndex(app, kind)),
            cheer = Tips.pick(Tips.cheers, today.taken),
            progress = Tips.progress(today.taken),
            snoozeLabel = snoozeLabel(),
            skippedText = skippedSummary(today))
        content = c
        if (Settings.canDrawOverlays(app) && !locked()) showOverlay()
    }

    // MARK: Inputs

    fun screenOff(nowMs: Long) { engine.screenOff(nowMs); publish() }
    fun screenOn(nowMs: Long) { engine.screenOn(nowMs); publish() }
    fun tick(nowMs: Long, dtSec: Double) {
        syncSensors()
        engine.tick(nowMs, dtSec, media = smartActive && Media.videoPlaying(app),
            inCall = calls.inCall(), locked = locked())
        // Bring an open break back up, for example after the service restarted.
        if (engine.isOnBreak && !overlay.showing && engine.screenOn && !locked() && Settings.canDrawOverlays(app)) showOverlay()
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
    fun snooze() { engine.snooze(System.currentTimeMillis()); publish() }
    fun skip() { engine.skip(System.currentTimeMillis()); publish() }

    fun togglePause() { engine.paused = !engine.paused; publish() }
    fun resetSession() { engine.resetSession(System.currentTimeMillis()); publish() }
    fun breakNow(kind: Kind) { engine.trigger(kind, System.currentTimeMillis()); publish() }

    // MARK: State

    private fun mins(sec: Double) = ceil(sec / 60).toInt()

    fun statusText(): String {
        val kind = engine.nextKind.title
        engine.snoozeRemainingSec?.let { return "Snoozed: ${kind.lowercase()} back in ${mins(it)} min" }
        return when {
            engine.isOnBreak -> "$kind is open"
            engine.paused -> "Paused"
            engine.held -> "$kind is waiting"
            !engine.screenOn -> "Screen off, timer paused"
            engine.isIdle -> "Idle, timer paused"
            else -> "$kind in ${mins(engine.remainingSec)} min"
        }
    }

    /** Push the latest state to the UI and refresh the quiet status notification when its text changes. */
    fun publish() {
        if (!::engine.isInitialized) return
        val s = UiState(
            nextKind = engine.nextKind,
            minutes = mins(engine.remainingSec),
            paused = engine.paused,
            screenOn = engine.screenOn,
            today = stats.today(),
            running = _ui.value.running,
            idle = engine.isIdle,
            smart = smartActive,
            breakLeftSec = engine.breakRemainingSec(System.currentTimeMillis()),
            snoozeLeftSec = engine.snoozeRemainingSec?.let { ceil(it).toInt() },
            canSnooze = engine.canSnooze,
            held = engine.held,
        )
        if (s != _ui.value) _ui.value = s
        // A break that has been answered, or is waiting for a call to end, closes its screen.
        if (!engine.isOnBreak && overlay.showing) overlay.dismiss()
        val text = statusText()
        if (text != lastStatusText && _ui.value.running) {
            lastStatusText = text
            Notifier.updateStatus(app, text)
        }
    }
}
