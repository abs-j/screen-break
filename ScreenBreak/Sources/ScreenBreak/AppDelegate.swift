import AppKit
import SwiftUI
import UserNotifications

final class AppDelegate: NSObject, NSApplicationDelegate, UNUserNotificationCenterDelegate, NSMenuDelegate {
    let engine = Engine()
    let overlay = OverlayController()
    let pill = PreBreakPillController()
    let chimes = ChimePlayer()
    private var item: NSStatusItem!
    let menu = NSMenu()
    private var currentSymbol = ""
    private var demoMode = false   // `--demo eye|mindful|stretch`: show a short break screen for visual checks
    private var settingsWindow: NSWindow?
    private var welcomeWindow: NSWindow?
    /// The suggestion on the open break, kept so a snoozed break comes back with the same one.
    private var current: (kind: BreakKind, suggestion: Suggestion)?

    private let nextLine = NSMenuItem()
    private let thenLine = NSMenuItem()
    private let statsLines = BreakKind.allCases.map { _ in NSMenuItem() }
    private let streakLine = NSMenuItem()
    private let skipItem = NSMenuItem()
    private let nowItems = BreakKind.allCases.map { _ in NSMenuItem() }
    private let snoozeItem = NSMenuItem()
    private let pauseItem = NSMenuItem()
    private let resetItem = NSMenuItem()
    private let settingsItem = NSMenuItem()

    func applicationDidFinishLaunching(_ n: Notification) {
        Prefs.registerDefaults()
        if let id = Bundle.main.bundleIdentifier,
           NSRunningApplication.runningApplications(withBundleIdentifier: id).count > 1 {
            NSApp.terminate(nil); return
        }
        setUpNotifications()
        setUpStatusItem()

        engine.onDue = { [weak self] kind in self?.breakDue(kind) }
        engine.onChange = { [weak self] in self?.refresh(); self?.checkWindDown() }
        overlay.onEnd = { [weak self] in self?.answer { $0.complete() } }
        engine.onReturn = { gone in if gone >= 5 * 60 { Self.markMoved() } }
        overlay.onSnooze = { [weak self] in self?.answer { $0.snooze() } }
        overlay.onSkip = { [weak self] in self?.answer { $0.skip() } }
        overlay.onCountdownZero = { [weak self] in
            guard let self, Prefs.chimeEnabled else { return }
            self.chimes.playEndChime(volume: Prefs.chimeVolume)
        }
        engine.start()

        if let i = CommandLine.arguments.firstIndex(of: "--demo"), i + 1 < CommandLine.arguments.count,
           let kind = BreakKind(rawValue: CommandLine.arguments[i + 1]) {
            demoMode = true
            // Optional length after the kind, e.g. `--demo mindful 30`.
            let args = CommandLine.arguments
            let demoSeconds = i + 2 < args.count ? max(3, Int(args[i + 2]) ?? 5) : 5
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { [weak self] in
                guard let self else { return }
                var ctx = CoachContext(
                    hour: Calendar.current.component(.hour, from: Date()),
                    minutesSinceMove: 75,
                    liked: Prefs.likedActivities,
                    disliked: Prefs.dislikedActivities
                )
                ctx.rotation = Int.random(in: 0..<8)
                let suggestion = Coach.suggest(kind, ctx)
                self.current = (kind, suggestion)
                if Prefs.chimeEnabled { self.chimes.playStartChime(volume: Prefs.chimeVolume) }
                self.overlay.show(seconds: demoSeconds, content: BreakContent(
                    kind: kind, suggestion: suggestion, progress: Tips.progress(taken: 3),
                    streak: Tips.streak(4, best: 9), run: 4, snoozeLabel: Snooze.label(kind), skippedText: nil))
            }
        }

        if Prefs.onboarded { if Prefs.windDown { requestNotificationPermission() } } else { showWelcome() }
        refresh()
    }

    // MARK: Alerts

    private func breakDue(_ kind: BreakKind) {
        pill.dismiss()
        let suggestion: Suggestion
        if let c = current, c.kind == kind {
            suggestion = c.suggestion   // a snoozed break comes back with the same activity
        } else {
            suggestion = Coach.suggest(kind, coachContext())
            var recent = UserDefaults.standard.stringArray(forKey: "recentActivities") ?? []
            recent.append(suggestion.activity.id)
            UserDefaults.standard.set(Array(recent.suffix(12)), forKey: "recentActivities")
            current = (kind, suggestion)
        }
        if Prefs.chimeEnabled { chimes.playStartChime(volume: Prefs.chimeVolume) }
        let today = Stats.today()
        overlay.show(seconds: Int(engine.length(kind)), content: BreakContent(
            kind: kind, suggestion: suggestion, progress: Tips.progress(taken: today.taken),
            streak: Tips.streak(Stats.streak, best: Stats.bestStreak), run: Stats.streak,
            snoozeLabel: engine.canSnooze ? Snooze.label(kind) : nil, skippedText: Stats.skippedSummary(today)))
    }

    private func coachContext() -> CoachContext {
        let now = Date()
        let key = "tipIndex"
        let i = UserDefaults.standard.integer(forKey: key)
        UserDefaults.standard.set(i + 1, forKey: key)
        let since = (UserDefaults.standard.object(forKey: "lastMoveAt") as? Date) ?? launchedAt
        return CoachContext(hour: Calendar.current.component(.hour, from: now),
                            recent: UserDefaults.standard.stringArray(forKey: "recentActivities") ?? [],
                            minutesSinceMove: Int(now.timeIntervalSince(since) / 60),
                            rotation: i,
                            liked: Prefs.likedActivities,
                            disliked: Prefs.dislikedActivities)
    }

    private let launchedAt = Date()
    /// You got up: a movement break or time away from the Mac.
    private static func markMoved() { UserDefaults.standard.set(Date(), forKey: "lastMoveAt") }

    /// Applies an answer to the open break, from the overlay or the menu.
    private func answer(_ action: (Engine) -> Void) {
        overlay.dismiss()
        if demoMode { demoMode = false; return }
        let kind = engine.pending
        action(engine)
        // Snoozed: the break is still pending and keeps its activity. Otherwise it is settled.
        if engine.pending == nil {
            if let c = current, c.kind == kind, Stats.lastOutcomeTaken,
               c.kind == .stretch || c.suggestion.activity.tags.contains(.move) { Self.markMoved() }
            current = nil
        }
        refresh()
    }

    /// One gentle reminder per night, ahead of the bedtime you set. Off by default.
    private func checkWindDown() {
        guard Prefs.windDown else { return }
        let r = WindDown.nightStamp(now: Date(), bedtimeMinutes: Prefs.bedtimeMinutes, leadMinutes: Prefs.windDownLead)
        guard r.due, UserDefaults.standard.string(forKey: "lastWindDown") != r.stamp else { return }
        UserDefaults.standard.set(r.stamp, forKey: "lastWindDown")
        let c = UNMutableNotificationContent()
        c.title = "Time to wind down"
        c.body = "Bedtime is in about \(Prefs.windDownLead) minutes. A good time to dim your screens and start winding down."
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: UUID().uuidString, content: c, trigger: nil))
    }

    // Notifications are only used for the bedtime reminder.
    private func setUpNotifications() {
        UNUserNotificationCenter.current().delegate = self
    }

    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert]) { _, _ in }
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification,
                                withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) {
        done([.banner, .list])
    }

    // MARK: Menu bar

    private func setUpStatusItem() {
        item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        item.button?.font = .monospacedDigitSystemFont(ofSize: NSFont.systemFontSize, weight: .regular)
        item.button?.imagePosition = .imageLeft

        populateMenu()
        item.menu = menu
    }

    func populateMenu() {
        menu.removeAllItems()
        menu.delegate = self
        menu.autoenablesItems = false
        for i in [nextLine, thenLine, streakLine] + statsLines { i.isEnabled = false }
        menu.addItem(nextLine)
        menu.addItem(thenLine)
        configure(skipItem, "Skip this break (ends your run)", #selector(skip))
        configure(snoozeItem, "Snooze", #selector(snooze))
        menu.addItem(.separator())
        let header = NSMenuItem(title: "Today", action: nil, keyEquivalent: "")
        header.isEnabled = false
        menu.addItem(header)
        statsLines.forEach { menu.addItem($0) }
        menu.addItem(streakLine)
        menu.addItem(.separator())
        for (kind, i) in zip(BreakKind.allCases, nowItems) {
            configure(i, "Take a \(kind.title.lowercased()) now", #selector(takeNow(_:)))
            i.representedObject = kind.rawValue
        }
        configure(resetItem, "Restart session", #selector(resetSession))
        configure(pauseItem, "Pause", #selector(togglePause))
        menu.addItem(.separator())
        configure(settingsItem, "Settings…", #selector(openSettings), key: ",")
        menu.addItem(makeItem("About ScreenBreak", #selector(openAbout)))
        menu.addItem(makeItem("Quit ScreenBreak", #selector(quit), key: "q"))
    }

    private func configure(_ i: NSMenuItem, _ title: String, _ action: Selector, key: String = "") {
        i.title = title; i.action = action; i.target = self; i.keyEquivalent = key; menu.addItem(i)
    }

    private func makeItem(_ title: String, _ action: Selector, key: String = "") -> NSMenuItem {
        let i = NSMenuItem(title: title, action: action, keyEquivalent: key)
        i.target = self
        return i
    }

    private func mins(_ t: TimeInterval) -> Int { Int(ceil(t / 60)) }

    func refresh() {
        let e = engine
        guard let button = item.button else { return }
        let onBreak = e.breakRemaining
        let away = e.isAway && onBreak == nil
        let imminent = e.isImminent && onBreak == nil
        let symbol = onBreak != nil || imminent ? e.nextKind.symbol : e.paused ? "pause.circle" : away ? "eye.slash" : e.snoozed ? "zzz" : "eye"
        if symbol != currentSymbol {
            let img = NSImage(systemSymbolName: symbol, accessibilityDescription: "ScreenBreak")
            img?.isTemplate = true
            button.image = img
            currentSymbol = symbol
        }
        let snoozeClock = e.snoozeRemaining.map { breakClock(Int($0.rounded(.up))) }
        let breakText = onBreak.map { breakClock(Int($0.rounded(.up))) }
        if let breakText { button.title = " " + breakText }
        else if e.paused || away { button.title = "" }
        else if e.waitingForPause { button.title = " now" }
        else if imminent { button.title = " " + breakClock(Int(e.remaining.rounded(.up))) }
        else { button.title = " " + (snoozeClock ?? "\(mins(e.remaining))") }

        let kind = e.nextKind
        let following = BreakKind.allCases[(e.state.step + 1) % BreakKind.allCases.count]
        if let breakText { nextLine.title = "\(kind.title): \(breakText)" }
        else if e.paused { nextLine.title = "Paused" }
        else if away { nextLine.title = e.isIdle ? "Idle, timer paused" : "Screen off, timer paused" }
        else if e.held {
            nextLine.title = e.heldByFullscreen ? "\(kind.title) waits until fullscreen ends" : "\(kind.title) waits until your call ends"
        }
        else if e.waitingForPause { nextLine.title = "\(kind.title) at your next pause in typing" }
        else if imminent { nextLine.title = "\(kind.title) in \(breakClock(Int(e.remaining.rounded(.up)))). Finish your thought." }
        else if let snoozeClock { nextLine.title = "Snoozed: \(kind.title.lowercased()) back in \(snoozeClock)" }
        else { nextLine.title = "\(kind.title) in \(mins(e.remaining)) min" }
        thenLine.title = "Then: \(following.title.lowercased())"
        button.toolTip = nextLine.title

        if let preRem = e.preBreakRemaining, !overlay.isShowing, !demoMode {
            pill.showOrUpdate(
                kind: kind,
                remaining: preRem,
                totalSeconds: Prefs.preBreakPillSeconds,
                canSnooze: e.canSnoozeUpcoming,
                startNow: { [weak self] in
                    guard let self else { return }
                    self.pill.dismiss()
                    self.engine.trigger(self.engine.nextKind)
                    self.refresh()
                },
                snooze: { [weak self] in
                    guard let self else { return }
                    self.pill.dismiss()
                    self.engine.snoozeUpcoming()
                    self.refresh()
                }
            )
        } else if pill.isShowing {
            pill.dismiss()
        }

        let s = Stats.today()
        let stretchMins = Int((Double(s.stretchSeconds) / 60).rounded())
        statsLines[0].title = "Eyes: \(s.eyeTaken) taken" + (s.eyeSkipped > 0 ? ", \(s.eyeSkipped) skipped" : "")
        statsLines[1].title = "Mind: \(s.mindfulTaken) taken" + (s.mindfulSkipped > 0 ? ", \(s.mindfulSkipped) skipped" : "")
        statsLines[2].title = "Move and water: \(s.stretchTaken) taken" + (s.stretchSkipped > 0 ? ", \(s.stretchSkipped) skipped" : "") + (stretchMins > 0 ? ", \(stretchMins) min" : "")
        streakLine.title = Stats.streak > 0 ? "Run: \(Stats.streak) in a row (best \(Stats.bestStreak))" : "Run: start one with your next break"
        skipItem.isHidden = e.pending == nil || onBreak == 0
        snoozeItem.isHidden = e.pending == nil || onBreak == 0
        snoozeItem.isEnabled = e.canSnooze
        snoozeItem.title = e.canSnooze ? Snooze.label(kind) : "Snooze used"
        nowItems.forEach { $0.isEnabled = !e.isOnBreak && !overlay.isShowing }
        // A break resolved elsewhere closes its window.
        if overlay.isShowing && !demoMode && !e.isOnBreak { overlay.dismiss() }
        pauseItem.title = e.paused ? "Resume" : "Pause"
        settingsItem.isEnabled = true
        settingsItem.isHidden = false
    }

    func menuWillOpen(_ menu: NSMenu) { refresh() }

    @objc private func skip() { answer { $0.skip() } }
    @objc private func snooze() { answer { $0.snooze() } }
    @objc private func takeNow(_ sender: NSMenuItem) {
        guard let raw = sender.representedObject as? String, let kind = BreakKind(rawValue: raw) else { return }
        engine.trigger(kind); refresh()
    }
    @objc private func resetSession() { answer { $0.resetSession() } }
    @objc private func togglePause() { engine.paused.toggle(); refresh() }
    @objc private func quit() { NSApp.terminate(nil) }

    @objc private func openAbout() {
        NSApp.activate(ignoringOtherApps: true)
        NSApp.orderFrontStandardAboutPanel(nil)
    }

    // MARK: Windows

    @objc private func openSettings() {
        if settingsWindow == nil {
            settingsWindow = makeWindow(title: "ScreenBreak Settings", content: SettingsView(), resizable: true)
        }
        present(settingsWindow)
    }

    private func showWelcome() {
        welcomeWindow = makeWindow(title: "Welcome", content: WelcomeView { [weak self] in
            guard let self else { return }
            Prefs.onboarded = true
            self.welcomeWindow?.close()
        })
        present(welcomeWindow)
    }

    private func makeWindow<V: View>(title: String, content: V, resizable: Bool = false) -> NSWindow {
        let w = NSWindow(contentViewController: NSHostingController(rootView: content))
        w.title = title
        w.styleMask = resizable ? [.titled, .closable, .resizable] : [.titled, .closable]
        w.collectionBehavior = [.moveToActiveSpace]
        w.isReleasedWhenClosed = false
        w.center()
        return w
    }

    private func present(_ w: NSWindow?) {
        NSApp.activate(ignoringOtherApps: true)
        w?.orderFrontRegardless()
        w?.makeKeyAndOrderFront(nil)
    }
}
