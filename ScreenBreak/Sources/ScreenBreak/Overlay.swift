import AppKit
import SwiftUI

final class OverlayModel: ObservableObject {
    @Published var remaining: Int
    @Published var suggestion: Suggestion
    let endAt: Date

    init(_ remaining: Int, endAt: Date, suggestion: Suggestion) {
        self.remaining = remaining
        self.endAt = endAt
        self.suggestion = suggestion
    }
}

/// What a break screen says.
struct BreakContent {
    let kind: BreakKind
    var suggestion: Suggestion
    var progress: String
    var streak: String?
    var run: Int                 // breaks in a row, for the skip warning
    var snoozeLabel: String?     // nil once this break has been snoozed
    var skippedText: String?
}

/// Skipping takes a deliberate press-and-hold, so it is never a reflex.
struct HoldToSkip: View {
    let run: Int
    let holdSeconds: Double
    let onEarlyRelease: () -> Void
    let action: () -> Void

    @State private var progress = 0.0
    @State private var holding = false
    @State private var timer: Timer?

    var body: some View {
        Text(holding ? "Keep holding…" : "Hold to skip")
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(.white.opacity(0.62))
            .padding(.horizontal, 18)
            .padding(.vertical, 9)
            .background(
                ZStack(alignment: .leading) {
                    Capsule().fill(.white.opacity(0.06))
                    GeometryReader { geo in
                        Capsule()
                            .fill(Color.orange.opacity(0.42))
                            .frame(width: geo.size.width * progress)
                    }
                }
            )
            .clipShape(Capsule())
            .contentShape(Capsule())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { _ in
                        if !holding { startHold() }
                    }
                    .onEnded { _ in
                        endHold()
                    }
            )
            .onDisappear { cancelHold() }
            .help("Press and hold for \(Int(holdSeconds)) seconds to skip this break")
    }

    private func startHold() {
        holding = true
        progress = 0
        timer?.invalidate()
        let step = 1.0 / 60.0
        let t = Timer.scheduledTimer(withTimeInterval: step, repeats: true) { _ in
            guard holding else { return }
            progress = min(1.0, progress + step / max(1.0, holdSeconds))
            if progress >= 1.0 {
                cancelHold()
                action()
            }
        }
        RunLoop.main.add(t, forMode: .common)
        timer = t
    }

    private func endHold() {
        guard holding else { return }
        let done = progress >= 1.0
        cancelHold()
        if !done { onEarlyRelease() }
    }

    private func cancelHold() {
        holding = false
        progress = 0
        timer?.invalidate()
        timer = nil
    }
}

/// A calm, spacious full-screen break overlay.
struct BreakView: View {
    @ObservedObject var model: OverlayModel
    let isPrimaryScreen: Bool
    let total: Int
    let content: BreakContent
    let end: () -> Void
    let snooze: () -> Void
    let skip: () -> Void
    let turnOffScreen: () -> Void

    @State private var earlyReleaseHint: String?
    @State private var breathStart = Date()

    private var over: Bool { model.remaining <= 0 }
    private var activity: Activity { model.suggestion.activity }
    private let green = Color(red: 0.56, green: 0.87, blue: 0.64)

    private var accent: Color {
        switch content.kind {
        case .eye: return Color(red: 0.55, green: 0.78, blue: 0.95)
        case .mindful: return Color(red: 0.72, green: 0.64, blue: 0.95)
        case .stretch: return Color(red: 0.98, green: 0.72, blue: 0.45)
        }
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [
                    Color(red: 0.03, green: 0.05, blue: 0.08).opacity(0.95),
                    Color(red: 0.05, green: 0.09, blue: 0.13).opacity(0.96)
                ],
                startPoint: .top,
                endPoint: .bottom
            )

            RadialGradient(
                colors: [accent.opacity(0.11), .clear],
                center: .center,
                startRadius: 20,
                endRadius: 560
            )

            if isPrimaryScreen {
                primaryBody
            } else {
                secondaryBody
            }
        }
        .ignoresSafeArea()
        .contentShape(Rectangle())
        .onTapGesture { if over { end() } }
        .environment(\.colorScheme, .dark)
    }

    private var primaryBody: some View {
        VStack(spacing: 28) {
            Spacer()

            Text(Tips.headline(content.kind))
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(accent.opacity(0.85))
                .tracking(0.4)

            unifiedCountdownRing

            VStack(spacing: 10) {
                Text(activity.title)
                    .font(.system(size: 30, weight: .medium, design: .rounded))
                    .foregroundStyle(.white.opacity(0.94))
                    .multilineTextAlignment(.center)

                Text(activity.steps)
                    .font(.system(size: 17, weight: .regular))
                    .foregroundStyle(.white.opacity(0.68))
                    .multilineTextAlignment(.center)
                    .lineSpacing(4)
                    .frame(maxWidth: 500)
            }

            if over {
                Text(Prefs.autoResumeAfterBreak ? "Rest complete…" : Tips.finished(content.kind))
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(green)
            } else if let hint = earlyReleaseHint {
                Text(hint)
                    .font(.system(size: 13))
                    .foregroundStyle(.white.opacity(0.55))
            } else {
                Text(" ")
                    .font(.system(size: 13))
            }

            Spacer()

            VStack(spacing: 14) {
                HStack(spacing: 12) {
                    if content.kind == .stretch {
                        Button("Turn off screen", action: turnOffScreen)
                            .buttonStyle(.plain)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(.white.opacity(0.62))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(Capsule().fill(.white.opacity(0.06)))
                    }
                    if let label = content.snoozeLabel {
                        Button(label, action: snooze)
                            .buttonStyle(.plain)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(.white.opacity(0.62))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(Capsule().fill(.white.opacity(0.06)))
                    }
                    HoldToSkip(
                        run: content.run,
                        holdSeconds: Prefs.holdToSkipSeconds,
                        onEarlyRelease: {
                            earlyReleaseHint = "Just \(breakClock(model.remaining)) left — rest a moment longer."
                        },
                        action: skip
                    )
                }
                .opacity(over ? 0 : 1)
                .disabled(over)

                if let skipped = content.skippedText {
                    Text(skipped)
                        .font(.system(size: 12))
                        .foregroundStyle(Color.orange.opacity(0.75))
                } else if let streak = content.streak {
                    Text(streak)
                        .font(.system(size: 12))
                        .foregroundStyle(.white.opacity(0.38))
                }
            }
            .padding(.bottom, 16)
        }
        .padding(.horizontal, 44)
        .padding(.vertical, 32)
        .foregroundStyle(.white)
    }

    private var secondaryBody: some View {
        VStack(spacing: 8) {
            Text(breakClock(model.remaining))
                .font(.system(size: 46, weight: .ultraLight, design: .rounded))
                .monospacedDigit()
                .foregroundStyle(over ? green : .white.opacity(0.72))
            Text(over ? "Click anywhere to continue" : "Look away from your screens")
                .font(.system(size: 14))
                .foregroundStyle(over ? green : .white.opacity(0.40))
        }
        .foregroundStyle(.white)
    }

    private var unifiedCountdownRing: some View {
        TimelineView(.animation) { ctx in
            let exactRemaining = max(0.0, model.endAt.timeIntervalSince(ctx.date))
            let smoothProgress = min(1.0, max(0.0, 1.0 - exactRemaining / Double(max(total, 1))))
            let breath = activity.pacer.map { breathState(phases: $0, elapsed: ctx.date.timeIntervalSince(breathStart)) }

            ZStack {
                if let breath, !over {
                    Circle()
                        .fill(accent.opacity(0.14))
                        .frame(width: 196, height: 196)
                        .scaleEffect(breath.scale)
                }

                Circle()
                    .stroke(Color.white.opacity(0.09), lineWidth: 5)
                    .frame(width: 196, height: 196)

                Circle()
                    .trim(from: 0, to: smoothProgress)
                    .stroke(over ? green : accent.opacity(0.85), style: StrokeStyle(lineWidth: 5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .frame(width: 196, height: 196)

                VStack(spacing: 4) {
                    Text(breakClock(model.remaining))
                        .font(.system(size: 54, weight: .ultraLight, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(over ? green : .white)

                    if let breath, !over {
                        Text(breath.label)
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(accent.opacity(0.85))
                    }
                }
            }
        }
    }

    private func breathState(phases: [Breath.Phase], elapsed: TimeInterval) -> (label: String, scale: Double) {
        let cycle = phases.reduce(0) { $0 + $1.seconds }
        guard cycle > 0 else { return ("", 0.7) }
        var x = elapsed.truncatingRemainder(dividingBy: cycle)
        var from = phases.last?.scale ?? 0.5
        for p in phases {
            if x < p.seconds {
                let k = x / p.seconds
                let eased = 0.5 - cos(k * .pi) / 2
                return (p.label, from + (p.scale - from) * eased)
            }
            x -= p.seconds
            from = p.scale
        }
        return (phases[0].label, phases[0].scale)
    }
}

private final class OverlayWindow: NSWindow {
    override var canBecomeKey: Bool { true }
}

/// Takes the click even when its window is not the active one, so clicking works on every display.
private final class ClickThroughView: NSHostingView<AnyView> {
    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }
}

/// Takes over every screen for a break. The count runs against a fixed end time, so it stays right after the
/// display or Mac has slept. One break shows at a time.
final class OverlayController {
    private var windows: [NSWindow] = []
    private var timer: Timer?
    private var model: OverlayModel?
    private var build: ((OverlayModel, Bool) -> AnyView)?
    private var endAt = Date()
    private var screenObserver: NSObjectProtocol?
    private var notifiedZero = false
    private var scheduledAutoEnd = false

    var onEnd: (() -> Void)?
    var onSnooze: (() -> Void)?
    var onSkip: (() -> Void)?
    var onCountdownZero: (() -> Void)?
    var isShowing: Bool { !windows.isEmpty }

    func show(seconds: Int, content: BreakContent) {
        guard !isShowing else { return }
        let targetEnd = Date().addingTimeInterval(TimeInterval(seconds))
        endAt = targetEnd
        notifiedZero = false
        scheduledAutoEnd = false

        let m = OverlayModel(
            seconds,
            endAt: targetEnd,
            suggestion: content.suggestion
        )
        model = m

        build = { [weak self] model, isPrimary in
            AnyView(BreakView(
                model: model,
                isPrimaryScreen: isPrimary,
                total: seconds,
                content: content,
                end: { [weak self] in self?.answer { self?.onEnd?() } },
                snooze: { [weak self] in self?.answer { self?.onSnooze?() } },
                skip: { [weak self] in self?.answer { self?.onSkip?() } },
                turnOffScreen: { Self.turnOffDisplay() }
            ))
        }
        openWindows()
        screenObserver = NotificationCenter.default.addObserver(
            forName: NSApplication.didChangeScreenParametersNotification, object: nil, queue: .main) { [weak self] _ in
                guard let self, self.isShowing else { return }
                self.windows.forEach { $0.close() }
                self.windows = []
                self.openWindows()
            }
        let t = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: true) { [weak self] _ in self?.tick() }
        RunLoop.main.add(t, forMode: .common)
        timer = t
    }

    private func openWindows() {
        guard let model, let build else { return }
        let primary = NSScreen.main ?? NSScreen.screens.first
        for screen in NSScreen.screens {
            let isPrimary = (screen == primary)
            let w = OverlayWindow(contentRect: screen.frame, styleMask: .borderless, backing: .buffered, defer: false)
            w.level = .screenSaver
            w.isOpaque = false
            w.backgroundColor = .clear
            w.hasShadow = false
            w.isReleasedWhenClosed = false
            w.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .stationary]
            w.contentView = ClickThroughView(rootView: build(model, isPrimary))
            w.setFrame(screen.frame, display: true)
            w.alphaValue = 0
            w.orderFrontRegardless()
            NSAnimationContext.runAnimationGroup { $0.duration = 0.35; w.animator().alphaValue = 1 }
            windows.append(w)
        }
        NSApp.activate(ignoringOtherApps: true)
        windows.first?.makeKey()
    }

    /// Puts the display to sleep. It needs no special permission and leaves the Mac awake.
    private static func turnOffDisplay() {
        _ = try? Process.run(URL(fileURLWithPath: "/usr/bin/pmset"), arguments: ["displaysleepnow"])
    }

    private func tick() {
        guard let m = model else { return }
        let remaining = max(0, Int(endAt.timeIntervalSinceNow.rounded(.up)))
        if remaining != m.remaining { m.remaining = remaining }

        if remaining == 0 && !notifiedZero {
            notifiedZero = true
            onCountdownZero?()
            if Prefs.autoResumeAfterBreak && !scheduledAutoEnd {
                scheduledAutoEnd = true
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { [weak self] in
                    self?.answer { self?.onEnd?() }
                }
            }
        }
    }

    private func answer(_ report: () -> Void) {
        guard isShowing else { return }
        dismiss()
        report()
    }

    /// Close the overlay without reporting an answer (the break was resolved elsewhere).
    func dismiss() {
        guard isShowing else { return }
        timer?.invalidate(); timer = nil
        if let screenObserver { NotificationCenter.default.removeObserver(screenObserver) }
        screenObserver = nil
        let closing = windows
        windows = []; model = nil; build = nil
        NSAnimationContext.runAnimationGroup({ ctx in
            ctx.duration = 0.3
            closing.forEach { $0.animator().alphaValue = 0 }
        }, completionHandler: { closing.forEach { $0.close() } })
    }
}
