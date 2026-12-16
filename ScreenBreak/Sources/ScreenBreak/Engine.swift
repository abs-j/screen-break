import AppKit
import CoreGraphics

struct TimerState {
    var step = 0                    // position in the session: 0 eye, 1 mind, 2 move and water
    var elapsed: TimeInterval = 0   // active screen time toward the next break
    var awayStart: Date?
}

/// A break can be snoozed once, for the length set in Settings.
enum Snooze {
    static var seconds: TimeInterval { TimeInterval(Prefs.snoozeMinutes * 60) }
    static var label: String { "Snooze \(Prefs.snoozeMinutes) min" }
    /// "Snooze 5 min · comes back as 45 s"
    static func label(_ kind: BreakKind) -> String {
        "\(label) · comes back as \(durationLabel(seconds: Int((Double(Prefs.seconds(kind)) * Prefs.snoozePenalty).rounded())))"
    }
}

/// Runs the session: screen time, then a 30 s eye break, screen time, a 1 min mind break, screen time, a 2 min
/// move and water break, and round again. When a break is due it waits for a pause in your typing (up to a grace
/// period) so it does not cut you off mid-sentence. A break counts down to zero and stays open until it is answered, and the
/// next stretch of screen time only starts then. All decisions live in `step`, which takes the clock and idle
/// time as arguments so it can be tested with a simulated clock.
final class Engine {
    var interval: TimeInterval { TimeInterval(Prefs.breakEveryMinutes * 60) }
    var idleThreshold: TimeInterval { TimeInterval(Prefs.isSmart ? Prefs.smartIdleSeconds : Prefs.idleSeconds) }
    /// Time away long enough that the next session starts over from the eye break.
    var sessionResetAway: TimeInterval { TimeInterval(Prefs.sessionResetMinutes * 60) }
    /// Time away long enough that the current stretch of screen time starts over.
    let stretchResetAway: TimeInterval = 5 * 60
    func duration(_ kind: BreakKind) -> TimeInterval { TimeInterval(Prefs.seconds(kind)) }
    /// The open break's length: longer once it has been snoozed.
    func length(_ kind: BreakKind) -> TimeInterval { (duration(kind) * (snoozeUsed ? Prefs.snoozePenalty : 1)).rounded() }

    var state = TimerState()
    var paused = false
    var screenOff = false           // display asleep or Mac asleep
    var locked = false              // screen locked (only matters in active-use mode)
    private(set) var pending: BreakKind?   // a break that is due and not yet answered
    private(set) var snoozed = false
    private(set) var held = false          // a due break is waiting for a call or fullscreen app to end
    private(set) var heldByFullscreen = false
    private(set) var waitingForPause = false   // a due break is waiting for you to stop typing
    private var snoozeUsed = false
    private var pendingSince = Date()
    private var restartAfterBreak = false

    var onDue: ((BreakKind) -> Void)?
    /// Called when you come back after this long away (seconds), for the coach to know you moved.
    var onReturn: ((TimeInterval) -> Void)?
    var onChange: (() -> Void)?
    private var timer: Timer?
    private var last = Date()
    private var lastNow = Date()
    private var lastMediaAt: Date?

    func start() {
        let nc = DistributedNotificationCenter.default()
        nc.addObserver(forName: .init("com.apple.screenIsLocked"), object: nil, queue: .main) { [weak self] _ in self?.locked = true }
        nc.addObserver(forName: .init("com.apple.screenIsUnlocked"), object: nil, queue: .main) { [weak self] _ in self?.locked = false }
        let ws = NSWorkspace.shared.notificationCenter
        for n in [NSWorkspace.willSleepNotification, NSWorkspace.screensDidSleepNotification] {
            ws.addObserver(forName: n, object: nil, queue: .main) { [weak self] _ in self?.screenOff = true }
        }
        for n in [NSWorkspace.didWakeNotification, NSWorkspace.screensDidWakeNotification] {
            ws.addObserver(forName: n, object: nil, queue: .main) { [weak self] _ in self?.screenOff = false }
        }
        last = Date()
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in self?.tick() }
        RunLoop.main.add(timer!, forMode: .common)
    }

    static func idleSeconds() -> TimeInterval {
        CGEventSource.secondsSinceLastEventType(.combinedSessionState, eventType: CGEventType(rawValue: ~0)!)
    }

    private func tick() {
        let now = Date()
        let gap = now.timeIntervalSince(last)
        last = now
        // A long gap with no tick means the Mac slept; treat the gap as time away.
        if gap > 5 && state.awayStart == nil { state.awayStart = now.addingTimeInterval(-gap) }
        let fullscreen = Prefs.deferFullscreenApps && CallActivity.frontmostAppFullscreen()
        step(now: now, idle: Engine.idleSeconds(), dt: min(gap, 1.5), media: Prefs.isSmart && MediaActivity.videoPlaying(),
             inCall: CallActivity.inCall(), fullscreen: fullscreen)
        onChange?()
    }

    /// `media` is true while a video is playing. In Smart mode that counts as activity, and the time since the
    /// video stopped counts too, so watching for ten minutes without touching anything is never mistaken for being away.
    func step(now: Date, idle: TimeInterval, dt: TimeInterval, media: Bool = false, inCall: Bool = false, fullscreen: Bool = false) {
        lastNow = now
        let smart = Prefs.isSmart
        if smart && (media || inCall) { lastMediaAt = now }
        let sinceMedia = lastMediaAt.map { now.timeIntervalSince($0) } ?? .infinity
        let effectiveIdle = smart ? min(idle, sinceMedia) : idle
        let activeOnly = Prefs.countActiveOnly
        let systemAway = screenOff || (activeOnly && locked)
        let away = systemAway || (activeOnly && effectiveIdle >= idleThreshold)
        if away {
            if state.awayStart == nil { state.awayStart = systemAway ? now : now.addingTimeInterval(-effectiveIdle) }
            return
        }
        if let start = state.awayStart {
            state.awayStart = nil
            returned(after: now.timeIntervalSince(start))
        }
        if isOnBreak {
            guard inCall else { return }
            // A call came in: a finished break is done, an unfinished one starts again after the call.
            if breakRemaining == 0 { resolve(.taken, seconds: length(nextKind)) } else { held = true; heldByFullscreen = false; state.elapsed = interval }
            return
        }
        if paused { return }
        state.elapsed += dt
        guard state.elapsed >= interval else { return }
        if inCall || fullscreen {
            state.elapsed = interval
            held = true
            heldByFullscreen = !inCall && fullscreen
            return
        }
        // Wait for a natural pause in your typing, but not past the grace period.
        if Prefs.waitForPause && idle < Prefs.naturalPauseSeconds && state.elapsed < interval + Prefs.pauseGraceSeconds {
            waitingForPause = true
            return
        }
        waitingForPause = false
        held = false
        heldByFullscreen = false
        state.elapsed = 0
        if pending == nil { pending = nextKind; snoozeUsed = false }
        snoozed = false
        pendingSince = now
        onDue?(pending!)
    }

    private func returned(after gone: TimeInterval) {
        onReturn?(gone)
        // An open break waits for its answer, however long you were gone.
        if isOnBreak {
            if gone >= sessionResetAway { restartAfterBreak = true }
            return
        }
        if gone >= sessionResetAway {
            resolve(.taken)
            state.step = 0; state.elapsed = 0; held = false
        } else if gone >= stretchResetAway {
            if pending != nil { resolve(.taken) } else { state.elapsed = 0; held = false }
        }
    }

    // MARK: Answering a break

    /// Records the open break, moves the session on and starts the next stretch of screen time.
    private func resolve(_ outcome: BreakOutcome, seconds: TimeInterval = 0) {
        guard let kind = pending else { return }
        Stats.record(kind, outcome, on: lastNow, seconds: Int(seconds))
        let longGone = state.awayStart.map { lastNow.timeIntervalSince($0) >= sessionResetAway } ?? false
        state.step = (restartAfterBreak || longGone) ? 0 : (index(kind) + 1) % BreakKind.allCases.count
        state.elapsed = 0
        pending = nil; snoozed = false; held = false; snoozeUsed = false; restartAfterBreak = false; waitingForPause = false
        state.awayStart = nil   // answering is activity, so the break is not counted as time away afterwards
    }

    /// The countdown is done and you clicked: the break counts as taken.
    func complete() {
        guard let kind = pending else { return }
        resolve(.taken, seconds: min(max(0, lastNow.timeIntervalSince(pendingSince)), length(kind)))
    }
    func skip() { resolve(.skipped) }

    /// Start a break on demand (menu item). The session carries on from there.
    func trigger(_ kind: BreakKind) {
        guard !isOnBreak else { return }
        if let other = pending, other != kind { resolve(.skipped) }
        if pending == nil { snoozeUsed = false }
        state.step = index(kind); state.elapsed = 0
        pending = kind; snoozed = false; held = false; waitingForPause = false; pendingSince = lastNow
        onDue?(kind)
    }

    /// Delay an open break. A break can be snoozed only once; a second request is ignored.
    func snooze() {
        guard canSnooze else { return }
        snoozeUsed = true; snoozed = true; waitingForPause = false
        state.elapsed = max(0, interval - Snooze.seconds)
        state.awayStart = nil
    }

    /// Snooze an upcoming break from the pre-break warning pill before it opens.
    func snoozeUpcoming() {
        guard !isOnBreak, !snoozeUsed, pending == nil else { return }
        pending = nextKind
        snoozeUsed = true
        snoozed = true
        waitingForPause = false
        state.elapsed = max(0, interval - Snooze.seconds)
        state.awayStart = nil
    }

    /// Start the session over. An unanswered break counts as taken.
    func resetSession() {
        resolve(.taken)
        state.step = 0; state.elapsed = 0; held = false; heldByFullscreen = false
    }

    private func index(_ kind: BreakKind) -> Int { BreakKind.allCases.firstIndex(of: kind)! }

    /// The break that is open or coming next.
    var nextKind: BreakKind { BreakKind.allCases[state.step] }
    /// A break is open right now (not snoozed or waiting for a call). Screen time does not accumulate until it is answered.
    var isOnBreak: Bool { pending != nil && !snoozed && !held }
    var canSnooze: Bool { isOnBreak && !snoozeUsed }
    var canSnoozeUpcoming: Bool { !isOnBreak && !snoozeUsed && pending == nil }
    /// Time left on the open break. Zero once it is ready to be ended. Nil when no break is open.
    var breakRemaining: TimeInterval? {
        guard isOnBreak, let kind = pending else { return nil }
        return max(0, length(kind) - lastNow.timeIntervalSince(pendingSince))
    }
    /// Non-nil during the configurable pre-break landing strip window before the overlay opens.
    var preBreakRemaining: TimeInterval? {
        let lead = TimeInterval(Prefs.preBreakPillSeconds)
        guard lead > 0, !isOnBreak, !held, !paused, !isAway, !waitingForPause, remaining > 0, remaining <= lead else {
            return nil
        }
        return remaining
    }
    /// A break is about to open: due, or within a minute of it, and nothing open yet.
    var isImminent: Bool { !isOnBreak && !held && !paused && !isAway && (waitingForPause || remaining <= 60) }
    /// Time left on an active snooze, for display. Nil when nothing is snoozed.
    var snoozeRemaining: TimeInterval? { snoozed ? remaining : nil }
    var remaining: TimeInterval { max(0, interval - state.elapsed) }
    var isAway: Bool { state.awayStart != nil }
    /// Away because there has been no input or video, not because the screen is off or locked.
    var isIdle: Bool { state.awayStart != nil && !screenOff && !locked }
}

/// "0:20"
func breakClock(_ seconds: Int) -> String {
    String(format: "%d:%02d", seconds / 60, seconds % 60)
}
