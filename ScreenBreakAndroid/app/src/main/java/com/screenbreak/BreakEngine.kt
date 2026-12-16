package com.screenbreak

import kotlin.math.roundToInt

/** The breaks of a session, in the order they come round. */
enum class Kind(val title: String, val short: String) {
    EYE("Eye break", "eyes"),
    MINDFUL("Mindfulness break", "mind"),
    STRETCH("Stretch and water break", "move"),
}

enum class Outcome { TAKEN, SKIPPED }

data class EngineConfig(
    /** Screen time before each break. */
    val intervalSec: Int = 20 * 60,
    val eyeSec: Int = 30,
    val mindfulSec: Int = 60,
    val stretchSec: Int = 2 * 60,
    /** Time away long enough that the next session starts over from the eye break. */
    val sessionResetSec: Int = 15 * 60,
    /** Time away long enough that the current stretch of screen time starts over. */
    val stretchResetSec: Int = 5 * 60,
    /** How long the one allowed snooze lasts. */
    val snoozeSec: Int = 5 * 60,
    /** A snoozed break returns this much longer. */
    val snoozePenalty: Double = 1.5,
    /** Seconds before break opens to show the pre-break countdown pill (0 = off). */
    val preBreakPillSec: Int = 30,
    /** Smart mode: the timer pauses when there has been no touch and no video for [idleSec]. */
    val smart: Boolean = false,
    val idleSec: Int = 120,
) {
    fun duration(kind: Kind): Int = when (kind) {
        Kind.EYE -> eyeSec
        Kind.MINDFUL -> mindfulSec
        Kind.STRETCH -> stretchSec
    }
}

object Snooze {
    fun label(minutes: Int, snoozedSec: Int): String =
        "Snooze $minutes min · comes back as ${durationLabel(snoozedSec)}"
}

/** "0:20" */
fun breakClock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

fun durationLabel(seconds: Int): String {
    if (seconds >= 60 && seconds % 60 == 0) {
        return if (seconds == 60) "1 minute" else "${seconds / 60} minutes"
    }
    return "$seconds seconds"
}

fun interface BreakEvents {
    fun due(kind: Kind)
}

interface StatsSink {
    fun record(kind: Kind, outcome: Outcome, atMs: Long, seconds: Int)
}

/**
 * Runs the session with the same rules as the Mac app: screen time, a 30 s eye break, screen time,
 * a 1 min mindfulness break, screen time, a 2 min stretch and water break, and round again.
 * A break counts down to zero and waits unless auto-resume is enabled, and the next stretch of
 * screen time only starts then. All decisions take the clock as an argument so they can be unit-tested.
 */
class BreakEngine(
    private val config: () -> EngineConfig,
    private val stats: StatsSink,
    private val events: BreakEvents,
) {
    /** Position in the session: 0 eye, 1 mindfulness, 2 stretch. */
    private var step = 0
    var elapsed = 0.0
        private set
    var paused = false
    /** A break that is due and not yet answered. */
    var pending: Kind? = null
        private set
    var snoozed = false
        private set
    /** A due break is waiting for a call to end. */
    var held = false
        private set
    private var snoozeUsed = false
    private var pendingSinceMs = 0L
    private var restartAfterBreak = false
    private var screenOffAt: Long? = null
    private var idleAwayAt: Long? = null
    private var lastActivityMs = Long.MIN_VALUE
    private var lastMediaMs = Long.MIN_VALUE
    private var lastNowMs = System.currentTimeMillis()

    val screenOn: Boolean get() = screenOffAt == null
    /** Away because of no touch or video, not because the screen is off. */
    val isIdle: Boolean get() = idleAwayAt != null && screenOffAt == null
    /** The break that is open or coming next. */
    val nextKind: Kind get() = Kind.entries[step]
    /** A break is open right now (not snoozed or waiting for a call). Screen time does not accumulate until it is answered. */
    val isOnBreak: Boolean get() = pending != null && !snoozed && !held
    val canSnooze: Boolean get() = isOnBreak && !snoozeUsed
    val canSnoozeUpcoming: Boolean get() = !isOnBreak && !snoozeUsed && pending == null
    val remainingSec: Double get() = (config().intervalSec - elapsed).coerceAtLeast(0.0)
    /** Time left on an active snooze, for display. Null when nothing is snoozed. */
    val snoozeRemainingSec: Double? get() = if (snoozed) remainingSec else null

    /** Effective duration of [kind] in seconds, including snooze penalty when snoozed. */
    fun breakLengthSec(kind: Kind): Int {
        val c = config()
        val factor = if (snoozeUsed) c.snoozePenalty else 1.0
        return (c.duration(kind) * factor).roundToInt()
    }

    /** Pre-break countdown seconds when inside the configured lead window, else null. */
    val preBreakRemainingSec: Double?
        get() {
            val lead = config().preBreakPillSec
            if (lead <= 0 || isOnBreak || held || paused || !screenOn || isIdle) return null
            val rem = remainingSec
            return if (rem > 0.0 && rem <= lead) rem else null
        }

    /** Seconds left on the open break, zero once it is ready to be ended. Null when no break is open. */
    fun breakRemainingSec(nowMs: Long): Int? {
        val kind = pending
        if (kind == null || !isOnBreak) return null
        return Math.ceil(breakLengthSec(kind) - (nowMs - pendingSinceMs) / 1000.0).toInt().coerceAtLeast(0)
    }

    /** Exact milliseconds left on the open break for smooth animations. */
    fun breakRemainingMs(nowMs: Long): Long? {
        val kind = pending
        if (kind == null || !isOnBreak) return null
        return (breakLengthSec(kind) * 1000L - (nowMs - pendingSinceMs)).coerceAtLeast(0L)
    }

    /** A touch was seen. Smart mode treats it as activity. */
    fun userActivity(nowMs: Long) {
        lastActivityMs = nowMs
    }

    fun screenOff(nowMs: Long) {
        lastNowMs = nowMs
        if (screenOffAt == null) screenOffAt = nowMs
    }

    fun screenOn(nowMs: Long) {
        lastNowMs = nowMs
        val start = screenOffAt ?: return
        screenOffAt = null
        val awaySince = minOf(start, idleAwayAt ?: start)
        idleAwayAt = null
        lastActivityMs = nowMs // waking the screen counts as activity
        returned((nowMs - awaySince) / 1000.0)
    }

    private fun returned(goneSec: Double) {
        val c = config()
        // An open break waits for its answer, however long you were gone.
        if (isOnBreak) {
            if (goneSec >= c.sessionResetSec) restartAfterBreak = true
            return
        }
        if (goneSec >= c.sessionResetSec) {
            resolve(Outcome.TAKEN)
            step = 0
            elapsed = 0.0
            held = false
        } else if (goneSec >= c.stretchResetSec) {
            if (pending != null) resolve(Outcome.TAKEN) else { elapsed = 0.0; held = false }
        }
    }

    /**
     * Advance the timer by [dtSec] seconds. Does nothing while the screen is off, paused, on a break, or (in Smart
     * mode) idle. [media] is true while a video is playing; it counts as activity, and so does the time just after.
     * During a call ([inCall]) and while the phone is [locked], a due break waits. A call also closes an open one.
     */
    fun tick(nowMs: Long, dtSec: Double, media: Boolean = false, inCall: Boolean = false, locked: Boolean = false) {
        lastNowMs = nowMs
        if (screenOffAt != null) return
        val c = config()
        if (c.smart) {
            if (lastActivityMs == Long.MIN_VALUE) lastActivityMs = nowMs
            if (media || inCall) lastMediaMs = nowMs
            val lastActive = maxOf(lastActivityMs, lastMediaMs)
            if (nowMs - lastActive >= c.idleSec * 1000L) {
                if (idleAwayAt == null) idleAwayAt = lastActive
                return
            }
            val away = idleAwayAt
            idleAwayAt = null
            if (away != null) returned((nowMs - away) / 1000.0)
        } else {
            idleAwayAt = null // Smart mode was switched off
        }
        if (isOnBreak) {
            if (!inCall) return
            // A call came in: a finished break is done, an unfinished one starts again after the call.
            if (breakRemainingSec(nowMs) == 0) resolve(Outcome.TAKEN, breakLengthSec(nextKind))
            else { held = true; elapsed = c.intervalSec.toDouble() }
            return
        }
        if (paused) return
        elapsed += dtSec
        if (elapsed < c.intervalSec) return
        if (inCall || locked) {
            elapsed = c.intervalSec.toDouble()
            held = true
            return
        }
        held = false
        elapsed = 0.0
        val kind = pending ?: nextKind.also { pending = it; snoozeUsed = false }
        snoozed = false
        pendingSinceMs = nowMs
        events.due(kind)
    }

    /** Records the open break, moves the session on and starts the next stretch of screen time. */
    private fun resolve(outcome: Outcome, seconds: Int = 0) {
        val kind = pending ?: return
        stats.record(kind, outcome, lastNowMs, seconds)
        val awaySince = screenOffAt ?: idleAwayAt
        val longGone = awaySince != null && lastNowMs - awaySince >= config().sessionResetSec * 1000L
        step = if (restartAfterBreak || longGone) 0 else (kind.ordinal + 1) % Kind.entries.size
        elapsed = 0.0
        pending = null
        snoozed = false
        held = false
        snoozeUsed = false
        restartAfterBreak = false
    }

    /** Answering a break is itself activity, so Smart mode does not treat the break as idle time afterwards. */
    private fun answered(nowMs: Long) {
        lastActivityMs = nowMs
        idleAwayAt = null
    }

    /** The countdown is done and you tapped: the break counts as taken. */
    fun complete(nowMs: Long) {
        lastNowMs = nowMs
        val kind = pending ?: return
        val spent = ((nowMs - pendingSinceMs) / 1000).toInt().coerceIn(0, breakLengthSec(kind))
        resolve(Outcome.TAKEN, spent)
        answered(nowMs)
    }

    fun skip(nowMs: Long) {
        lastNowMs = nowMs
        resolve(Outcome.SKIPPED)
        answered(nowMs)
    }

    /** Delay an open break. A break can be snoozed only once; a second request is ignored. */
    fun snooze(nowMs: Long) {
        if (!canSnooze) return
        snoozeUsed = true
        snoozed = true
        elapsed = (config().intervalSec - config().snoozeSec).coerceAtLeast(0).toDouble()
        answered(nowMs)
    }

    /** Snooze an upcoming break from the pre-break countdown pill before it opens. */
    fun snoozeUpcoming(nowMs: Long) {
        if (!canSnoozeUpcoming) return
        pending = nextKind
        snoozeUsed = true
        snoozed = true
        elapsed = (config().intervalSec - config().snoozeSec).coerceAtLeast(0).toDouble()
        answered(nowMs)
    }

    /** Start a break on demand. The session carries on from there. */
    fun trigger(kind: Kind, nowMs: Long) {
        lastNowMs = nowMs
        if (isOnBreak) return
        if (pending != null && pending != kind) resolve(Outcome.SKIPPED)
        if (pending == null) snoozeUsed = false
        answered(nowMs)
        step = kind.ordinal
        elapsed = 0.0
        pending = kind
        snoozed = false
        held = false
        pendingSinceMs = nowMs
        events.due(kind)
    }

    /** Start the session over. An unanswered break counts as taken. */
    fun resetSession(nowMs: Long) {
        lastNowMs = nowMs
        resolve(Outcome.TAKEN)
        answered(nowMs)
        step = 0
        held = false
        elapsed = 0.0
    }
}
