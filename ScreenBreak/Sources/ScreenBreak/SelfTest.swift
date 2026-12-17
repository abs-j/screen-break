import Foundation

/// Simulated-clock checks for the timer, away and stats rules. Run with `ScreenBreak --selftest`.
func runSelfTest() -> Bool {
    var ok = true
    func check(_ name: String, _ cond: Bool) {
        print((cond ? "PASS " : "FAIL ") + name)
        if !cond { ok = false }
    }

    // Isolate stats from the real app's data and start from default settings.
    let suite = "screenbreak.selftest"
    UserDefaults.standard.removePersistentDomain(forName: suite)
    Stats.store = UserDefaults(suiteName: suite)!
    let t0 = Date(timeIntervalSince1970: 1_000_000)

    /// `mode` is the counting mode under test.
    /// Most checks turn off the wait for a typing pause so breaks open on the exact second.
    func fresh(_ mode: String = "active", waitForPause: Bool = false) -> Engine {
        Prefs.registerDefaults(); Prefs.reset()
        UserDefaults.standard.set(mode, forKey: "countMode")
        UserDefaults.standard.set(waitForPause, forKey: "waitForPause")
        for k in ["dayStats", "streak", "bestStreak", "lastOutcomeTaken"] { Stats.store.removeObject(forKey: k) }
        return Engine()
    }
    func active(_ e: Engine, _ t: inout Date, _ secs: Int) {
        for _ in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: 0, dt: 1) }
    }
    func idle(_ e: Engine, _ t: inout Date, from: Int, _ secs: Int) {
        for i in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: TimeInterval(from + i), dt: 1) }
    }
    func screenOff(_ e: Engine, _ t: inout Date, _ secs: Int) {
        e.screenOff = true
        for _ in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: 0, dt: 1) }
        e.screenOff = false
    }
    func lock(_ e: Engine, _ t: inout Date, _ secs: Int) {
        e.locked = true
        for _ in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: 0, dt: 1) }
        e.locked = false
    }
    let gap = 20 * 60

    // MARK: Defaults
    do { _ = fresh(); Prefs.reset()
        check("defaults: a break every 20 min, 30 s eyes, 1 min mind, 2 min move",
              Prefs.breakEveryMinutes == 20 && Prefs.seconds(.eye) == 30 && Prefs.seconds(.mindful) == 60 && Prefs.seconds(.stretch) == 120)
        check("smart is the default mode", Prefs.countMode == "smart" && Prefs.smartIdleSeconds == 120 && Prefs.snoozeMinutes == 5)
        check("waitForPause is off by default", Prefs.waitForPause == false) }

    // MARK: The session
    do { var t = t0; let e = fresh(); var due: [BreakKind] = []; e.onDue = { due.append($0) }
        active(e, &t, gap - 1); check("nothing before 20 min", due.isEmpty)
        active(e, &t, 1); check("eye break at 20 min", due == [.eye] && e.isOnBreak)
        check("the eye break starts at 30 s", Int(e.breakRemaining ?? -99) == 30)
        active(e, &t, 37); check("it stops at zero", e.breakRemaining == 0)
        active(e, &t, 3600)
        check("it waits for a click and nothing else fires", due == [.eye] && e.state.elapsed == 0 && e.pending == .eye)
        e.complete(); check("a click closes it and counts as taken", e.pending == nil && Stats.today(t).eyeTaken == 1)
        active(e, &t, gap - 1); check("the next 20 min start at the click", due == [.eye])
        active(e, &t, 1); check("then a 1 min mindfulness break", due == [.eye, .mindful] && Int(e.breakRemaining ?? 0) == 60)
        e.complete(); active(e, &t, gap)
        check("then at the hour a 2 min stretch and water break", due.last == .stretch && Int(e.breakRemaining ?? 0) == 120)
        active(e, &t, 200); e.complete()
        check("stretch credit stops at its length", Stats.today(t).stretchSeconds == 120)
        active(e, &t, gap); check("then a new session starts with the eyes", due == [.eye, .mindful, .stretch, .eye]) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); e.skip()
        check("skip records a skip and moves on", Stats.today(t).eyeSkipped == 1 && e.nextKind == .mindful && e.pending == nil) }

    do { var t = t0; let e = fresh(); e.paused = true; active(e, &t, 50); check("paused does not accumulate", e.state.elapsed == 0) }

    do { var t = t0; let e = fresh(); UserDefaults.standard.set(10, forKey: "breakEveryMinutes")
        active(e, &t, 599); check("custom interval (not yet)", e.pending == nil)
        active(e, &t, 1); check("custom interval (fires)", e.pending == .eye) }

    // MARK: Snooze (once per break)
    do { var t = t0; let e = fresh(); var count = 0; e.onDue = { _ in count += 1 }
        active(e, &t, gap); e.snooze()
        check("snooze closes the break for the snooze length", !e.isOnBreak && Int(e.snoozeRemaining ?? 0) == Prefs.snoozeMinutes * 60)
        let before = e.remaining; e.snooze()
        check("a break can be snoozed only once", !e.canSnooze && e.remaining == before)
        active(e, &t, Prefs.snoozeMinutes * 60)
        check("the same break returns", count == 2 && e.isOnBreak && e.pending == .eye && !e.canSnooze)
        check("50% longer for being snoozed", Int(e.breakRemaining ?? 0) == 45)
        check("snooze label says so", Snooze.label(.eye) == "Snooze 5 min · comes back as 45 seconds")
        e.complete(); active(e, &t, gap)
        check("snooze is available again for the next break", e.canSnooze)
        check("a snoozed break is not counted as skipped", Stats.today(t).eyeSkipped == 0) }

    // MARK: On demand and restart
    do { var t = t0; let e = fresh(); active(e, &t, 100); e.trigger(.stretch)
        check("a break can be taken on demand", e.pending == .stretch && e.isOnBreak)
        e.trigger(.eye); check("a second break cannot open on top", e.pending == .stretch)
        e.complete(); check("the session carries on after it", e.nextKind == .eye && Stats.today(t).stretchTaken == 1) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); e.complete(); active(e, &t, 100); e.resetSession()
        check("restart goes back to the eye break", e.nextKind == .eye && e.state.elapsed == 0) }

    // MARK: Time away
    do { var t = t0; let e = fresh(); active(e, &t, 100); lock(e, &t, 10); active(e, &t, 1)
        check("a 10 s lock only pauses", Int(e.state.elapsed) == 101) }

    do { var t = t0; let e = fresh(); active(e, &t, 100); lock(e, &t, 290); active(e, &t, 1)
        check("just under 5 min away only pauses", Int(e.state.elapsed) == 101)
        lock(e, &t, 310); active(e, &t, 1)
        check("5 min away restarts the stretch", Int(e.state.elapsed) == 1) }

    do { var t = t0; let e = fresh("smart"); var n = 0; e.onDue = { _ in n += 1; e.complete() }
        for _ in 0..<55 { idle(e, &t, from: 1, 130); active(e, &t, 1) }
        check("two hours of quiet reading still brings breaks", n >= 5) }

    // MARK: Calls
    func call(_ e: Engine, _ t: inout Date, _ secs: Int) {
        for i in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: TimeInterval(i), dt: 1, inCall: true) }
    }
    do { var t = t0; let e = fresh("smart"); var n = 0; e.onDue = { _ in n += 1 }
        active(e, &t, gap - 10); call(e, &t, 1800)
        check("no break during a call", n == 0 && e.held && !e.isOnBreak)
        active(e, &t, 1); check("it opens when the call ends", n == 1 && e.isOnBreak && !e.held && Int(e.breakRemaining ?? 0) == 30) }

    do { var t = t0; let e = fresh("smart"); var n = 0; e.onDue = { _ in n += 1 }
        active(e, &t, gap + 5); call(e, &t, 60)
        check("a call closes an unfinished break", !e.isOnBreak && e.pending == .eye)
        active(e, &t, 1); check("which starts again afterwards", n == 2 && Int(e.breakRemaining ?? 0) == 30 && e.canSnooze)
        active(e, &t, 30); call(e, &t, 5)
        check("a call ends a finished break as taken", e.pending == nil && Stats.today(t).eyeTaken == 1) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); e.complete(); screenOff(e, &t, 16 * 60); active(e, &t, 1)
        check("15 min away starts a fresh session", e.nextKind == .eye && Int(e.state.elapsed) == 1) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); screenOff(e, &t, 300); active(e, &t, 1)
        check("an open break stays open after time away", e.isOnBreak && e.breakRemaining == 0) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); screenOff(e, &t, 16 * 60); active(e, &t, 1); e.complete()
        check("a click after a long absence starts a fresh session", e.nextKind == .eye) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); e.snooze(); screenOff(e, &t, 310); active(e, &t, 1)
        check("resting through a snooze counts as taken", e.pending == nil && Stats.today(t).eyeTaken == 1 && e.nextKind == .mindful) }

    do { var t = t0; let e = fresh("screen"); active(e, &t, 100); idle(e, &t, from: 30, 600)
        check("screen-on: idling keeps counting", Int(e.state.elapsed) == 700) }

    do { var t = t0; let e = fresh(); active(e, &t, gap); idle(e, &t, from: 30, 300); e.snooze(); active(e, &t, 1)
        check("snoozing after sitting still through a break keeps the snooze", e.snoozed && e.pending == .eye) }

    func smartStep(_ e: Engine, _ t: inout Date, _ secs: Int, idle: Int, media: Bool) {
        for i in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: TimeInterval(idle + i), dt: 1, media: media) }
    }
    do { var t = t0; let e = fresh("smart"); smartStep(e, &t, 600, idle: 1000, media: true)
        check("smart: video keeps counting with no input", Int(e.state.elapsed) == 600 && !e.isAway)
        smartStep(e, &t, 130, idle: 1600, media: false)
        check("smart: idle once the video has been over for 2 min", e.isIdle) }

    // MARK: Waiting for a pause in typing
    func typing(_ e: Engine, _ t: inout Date, _ secs: Int, idle: TimeInterval = 0) {
        for _ in 0..<secs { t.addTimeInterval(1); e.step(now: t, idle: idle, dt: 1) }
    }
    do { var t = t0; let e = fresh(waitForPause: true); var n = 0; e.onDue = { _ in n += 1 }
        typing(e, &t, gap - 30); check("a heads-up in the last minute", e.isImminent && n == 0)
        typing(e, &t, 40); check("while you type, the break waits", n == 0 && e.waitingForPause && !e.isOnBreak)
        typing(e, &t, 1, idle: 3); check("it opens at the first pause", n == 1 && e.isOnBreak && !e.waitingForPause) }
    do { var t = t0; let e = fresh(waitForPause: true); var n = 0; e.onDue = { _ in n += 1 }
        typing(e, &t, gap + 89); check("still waiting just inside the grace period", n == 0)
        typing(e, &t, 1); check("but never more than 90 s", n == 1 && e.isOnBreak) }
    do { var t = t0; let e = fresh("smart", waitForPause: true); var n = 0; e.onDue = { _ in n += 1 }
        for _ in 0..<gap { t.addTimeInterval(1); e.step(now: t, idle: 500, dt: 1, media: true) }
        check("watching a video with hands off: no wait", n == 1) }

    // MARK: Coach
    do { let all = Coach.catalog
        check("every kind has at least six activities", BreakKind.allCases.allSatisfy { k in all.filter { $0.kind == k }.count >= 6 })
        check("activity ids are unique", Set(all.map(\.id)).count == all.count)
        check("pacers only on mind breaks", all.filter { $0.pacer != nil }.allSatisfy { $0.kind == .mindful })
        let sat = Coach.suggest(.eye, CoachContext(hour: 10, minutesSinceMove: 75))
        check("after an hour sitting, the eye break gets you up",
              sat.activity.tags.contains(.move) && sat.reason == "You've been sitting about 75 minutes, so this one gets you up.")
        let rested = Coach.suggest(.eye, CoachContext(hour: 10, minutesSinceMove: 10))
        check("no nagging reason when you moved recently", rested.reason == nil)
        let slump = Coach.suggest(.stretch, CoachContext(hour: 15, minutesSinceMove: 10))
        check("afternoon dip gets an energizer", slump.activity.tags.contains(.energize) && slump.reason != nil)
        let late = Coach.suggest(.mindful, CoachContext(hour: 22, minutesSinceMove: 10))
        check("evening gets something calming", late.activity.tags.contains(.calm) && !late.activity.tags.contains(.energize))
        check("time-of-day activities stay in their hours", (0..<24).allSatisfy { h in
            (0..<20).allSatisfy { r in BreakKind.allCases.allSatisfy { k in
                Coach.suggest(k, CoachContext(hour: h, rotation: r)).activity.hours?.contains(h) ?? true } } })
        var recent: [String] = []; var repeats = 0
        for r in 0..<6 {
            let id = Coach.suggest(.stretch, CoachContext(hour: 10, recent: recent, rotation: r)).activity.id
            if recent.contains(id) { repeats += 1 }
            recent.append(id)
        }
        check("no repeats across six breaks in a row", repeats == 0)
        check("sitting time words", Coach.sittingLabel(75) == "75 minutes" && Coach.sittingLabel(120) == "2 hours"
              && Coach.sittingLabel(150) == "2.5 hours") }

    // MARK: Words and tips
    do { check("countdown clock", breakClock(20) == "0:20" && breakClock(0) == "0:00" && breakClock(125) == "2:05")
        check("tips rotate and wrap", Tips.pick(Tips.cheers, Tips.cheers.count) == Tips.cheers[0] && Tips.pick(Tips.cheers, -1) == Tips.cheers.last!)
        check("streak words", Tips.streak(0, best: 0) == nil && Tips.streak(5, best: 5) == "5 breaks in a row, your best yet"
              && Tips.streak(2, best: 9) == "2 breaks in a row · best 9" && Tips.streak(0, best: 4)!.contains("best is 4"))
        check("progress cheers you on", Tips.progress(taken: 4).contains("4 breaks done")) }

    // MARK: Wind-down reminder
    do { var cal = Calendar(identifier: .gregorian); cal.timeZone = TimeZone(identifier: "UTC")!
        func at(_ h: Int, _ m: Int, day: Int = 10) -> Date {
            cal.date(from: DateComponents(year: 2026, month: 3, day: day, hour: h, minute: m))!
        }
        let bed = 22 * 60 + 30
        check("wind-down target is 60 min before bed", WindDown.target(bedtimeMinutes: bed, leadMinutes: 60) == 21 * 60 + 30)
        check("wind-down target wraps past midnight", WindDown.target(bedtimeMinutes: 30, leadMinutes: 60) == 23 * 60 + 30)
        check("not due before the target", !WindDown.nightStamp(now: at(21, 0), bedtimeMinutes: bed, leadMinutes: 60, calendar: cal).due)
        check("due at the target minute", WindDown.nightStamp(now: at(21, 30), bedtimeMinutes: bed, leadMinutes: 60, calendar: cal).due)
        check("still due within the grace window", WindDown.nightStamp(now: at(21, 44), bedtimeMinutes: bed, leadMinutes: 60, calendar: cal).due)
        check("not due after the grace window", !WindDown.nightStamp(now: at(21, 50), bedtimeMinutes: bed, leadMinutes: 60, calendar: cal).due)
        let a = WindDown.nightStamp(now: at(23, 35, day: 10), bedtimeMinutes: 30, leadMinutes: 60, calendar: cal)
        let b = WindDown.nightStamp(now: at(23, 40, day: 10), bedtimeMinutes: 30, leadMinutes: 60, calendar: cal)
        check("same night gives the same stamp", a.due && b.due && a.stamp == b.stamp)
        let c = WindDown.nightStamp(now: at(23, 35, day: 11), bedtimeMinutes: 30, leadMinutes: 60, calendar: cal)
        check("next night gives a new stamp", c.stamp != a.stamp) }

    // MARK: Stats
    do { Stats.store.removeObject(forKey: "dayStats")
        check("no skips, no summary", Stats.skippedSummary(Stats.today(t0)) == nil)
        Stats.record(.eye, .skipped, on: t0); Stats.record(.stretch, .skipped, on: t0)
        check("skipped summary lists what was skipped",
              Stats.skippedSummary(Stats.today(t0)) == "Skipped today: 1 eye, 1 move. This one is a fresh chance.")
        Stats.record(.mindful, .taken, on: t0)
        let after = Stats.today(t0)
        check("successful break clears missed breaks",
              after.eyeSkipped == 0 && after.mindfulSkipped == 0 && after.stretchSkipped == 0 && Stats.skippedSummary(after) == nil) }

    do { for k in ["streak", "bestStreak"] { Stats.store.removeObject(forKey: k) }
        for _ in 0..<4 { Stats.record(.eye, .taken, on: t0) }
        check("taken breaks build a run", Stats.streak == 4 && Stats.bestStreak == 4)
        Stats.record(.mindful, .skipped, on: t0)
        check("a skip ends the run but keeps the best", Stats.streak == 0 && Stats.bestStreak == 4 && !Stats.lastOutcomeTaken)
        Stats.record(.mindful, .taken, on: t0)
        check("a new run starts", Stats.streak == 1 && Stats.bestStreak == 4 && Stats.lastOutcomeTaken) }

    do { let old = #"{"2026-01-01":{"eyeTaken":2,"eyeSkipped":1,"walkTaken":3,"walkSkipped":0}}"#
        let map = try? JSONDecoder().decode([String: DayStats].self, from: Data(old.utf8))
        check("old walk stats load as stretch stats", map?["2026-01-01"]?.stretchTaken == 3) }

    do { Stats.store.removeObject(forKey: "dayStats")
        var d = t0
        for _ in 0..<70 { d.addTimeInterval(86_400); Stats.record(.eye, .taken, on: d) }
        let kept = (try? JSONDecoder().decode([String: DayStats].self, from: Stats.store.data(forKey: "dayStats") ?? Data()))?.count
        check("stats keep only the last 60 days", kept == 60) }

    // MARK: Combined enhancements (Pre-break pill, fullscreen deferral, Coach likes)
    do { var t = t0; let e = fresh(waitForPause: false)
        check("default pre-break countdown is 30 seconds", Prefs.preBreakPillSeconds == 30)
        active(e, &t, gap - 35)
        check("pre-break pill not shown before 30s window", e.preBreakRemaining == nil)
        active(e, &t, 10)
        check("pre-break pill shown within 30s window", Int((e.preBreakRemaining ?? 0).rounded()) == 25 && e.canSnoozeUpcoming)
        UserDefaults.standard.set(60, forKey: "preBreakPillSeconds")
        let e60 = fresh(waitForPause: false)
        UserDefaults.standard.set(60, forKey: "preBreakPillSeconds")
        active(e60, &t, gap - 50)
        check("pre-break pill adjustable to 1 minute before start", Int((e60.preBreakRemaining ?? 0).rounded()) == 50)
        e.snoozeUpcoming()
        check("snoozing from pre-break pill delays break", e.snoozed && !e.isOnBreak && !e.canSnoozeUpcoming) }

    do { var t = t0; let e = fresh(waitForPause: false)
        active(e, &t, gap - 1)
        t.addTimeInterval(1); e.step(now: t, idle: 0, dt: 1, fullscreen: true)
        check("fullscreen app defers break cleanly", e.held && e.heldByFullscreen && !e.isOnBreak)
        active(e, &t, 1)
        check("break opens once fullscreen ends", e.isOnBreak && !e.heldByFullscreen) }

    do { let liked = Coach.suggest(.eye, CoachContext(hour: 10, liked: ["eye.circles"], disliked: ["eye.far", "eye.blink"]))
        check("coach prioritizes liked and avoids disliked", liked.activity.id == "eye.circles") }

    do { let app = AppDelegate()
        app.populateMenu()
        let settings = app.menu.items.first { $0.title == "Settings…" }
        check("menu includes enabled Settings… option with Cmd+,",
              settings != nil && settings!.isEnabled && !settings!.isHidden && settings!.action != nil && settings!.keyEquivalent == ",") }

    UserDefaults.standard.removePersistentDomain(forName: suite)
    Prefs.reset()
    return ok
}
