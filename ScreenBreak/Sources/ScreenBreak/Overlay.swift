import AppKit
import SwiftUI

final class OverlayModel: ObservableObject {
    @Published var remaining: Int
    init(_ remaining: Int) { self.remaining = remaining }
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

/// A circle that grows on the in-breath and shrinks on the out-breath.
struct BreathPacer: View {
    let phases: [Breath.Phase]
    let color: Color
    @State private var start = Date()

    var body: some View {
        TimelineView(.animation) { ctx in
            let (phase, scale) = state(at: ctx.date.timeIntervalSince(start))
            ZStack {
                Circle().stroke(color.opacity(0.25), lineWidth: 2).frame(width: 150, height: 150)
                Circle().fill(color.opacity(0.22)).frame(width: 150, height: 150).scaleEffect(scale)
                Text(phase).font(.system(size: 17, weight: .medium)).foregroundStyle(.white.opacity(0.9))
            }
        }
        .frame(height: 160)
    }

    /// The current phase label and an eased circle size.
    private func state(at t: TimeInterval) -> (String, Double) {
        let cycle = phases.reduce(0) { $0 + $1.seconds }
        var x = t.truncatingRemainder(dividingBy: cycle)
        var from = phases.last!.scale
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

/// Skipping takes a deliberate three-second hold, so it is never a reflex.
struct HoldToSkip: View {
    let run: Int
    let action: () -> Void
    @State private var progress = 0.0
    private let hold = 3.0

    var body: some View {
        ZStack(alignment: .leading) {
            Capsule().fill(.white.opacity(0.08))
            Capsule().fill(Color.orange.opacity(0.45))
                .frame(width: 200 * progress)
            Text(progress > 0 ? "Keep holding to skip…" : run > 1 ? "Hold to skip · ends your run of \(run)" : "Hold to skip")
                .font(.system(size: 13, weight: .medium))
                .foregroundStyle(.white.opacity(0.7))
                .frame(width: 200)
        }
        .frame(width: 200, height: 32)
        .clipShape(Capsule())
        .contentShape(Capsule())
        .onLongPressGesture(minimumDuration: hold, maximumDistance: 40, pressing: { down in
            withAnimation(down ? .linear(duration: hold) : .easeOut(duration: 0.25)) { progress = down ? 1 : 0 }
        }, perform: action)
        .help("Press and hold for 3 seconds to skip this break")
    }
}

/// The full-screen break. It counts down to zero, then waits for a click anywhere.
struct BreakView: View {
    @ObservedObject var model: OverlayModel
    let total: Int
    let content: BreakContent
    let end: () -> Void
    let snooze: () -> Void
    let skip: () -> Void
    let turnOffScreen: () -> Void

    private var over: Bool { model.remaining <= 0 }
    private var activity: Activity { content.suggestion.activity }
    private let green = Color(red: 0.56, green: 0.87, blue: 0.64)
    private let blue = Color(red: 0.54, green: 0.71, blue: 0.97)

    private var accent: Color {
        switch content.kind {
        case .eye: return Color(red: 0.55, green: 0.78, blue: 0.95)
        case .mindful: return Color(red: 0.72, green: 0.64, blue: 0.95)
        case .stretch: return Color(red: 0.98, green: 0.72, blue: 0.45)
        }
    }

    var body: some View {
        ZStack {
            Color.black.opacity(0.97)
            RadialGradient(colors: [accent.opacity(0.16), .clear], center: .center, startRadius: 0, endRadius: 700)
            VStack(spacing: 18) {
                Label(Tips.headline(content.kind), systemImage: content.kind.symbol)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(accent)
                Text(activity.title)
                    .font(.system(size: 40, weight: .semibold))
                    .multilineTextAlignment(.center)
                Text(activity.steps)
                    .font(.system(size: 20))
                    .foregroundStyle(.white.opacity(0.9))
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: 620)
                Text(activity.why)
                    .font(.system(size: 15))
                    .foregroundStyle(.white.opacity(0.55))
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: 560)
                if let reason = content.suggestion.reason {
                    Label(reason, systemImage: "sparkles")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(accent.opacity(0.9))
                }
                if content.kind == .stretch {
                    Label("Fill up your glass and drink some water", systemImage: "drop.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(blue)
                }
                if let phases = activity.pacer, !over {
                    BreathPacer(phases: phases, color: accent)
                }
                Text(breakClock(model.remaining))
                    .font(.system(size: activity.pacer == nil ? 110 : 64, weight: .thin, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(over ? green : .white)
                ProgressView(value: Double(min(total, total - model.remaining)), total: Double(max(total, 1)))
                    .tint(over ? green : accent)
                    .frame(width: 360)
                Text(over ? Tips.finished(content.kind) : " ")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundStyle(green)
                HStack(spacing: 14) {
                    if content.kind == .stretch { Button("Turn off screen", action: turnOffScreen) }
                    if let label = content.snoozeLabel { Button(label, action: snooze) }
                    HoldToSkip(run: content.run, action: skip)
                }
                .controlSize(.large)
                // Kept in place, so nothing jumps when the countdown ends.
                .opacity(over ? 0 : 1)
                .disabled(over)
                VStack(spacing: 4) {
                    if let streak = content.streak {
                        Label(streak, systemImage: "flame").foregroundStyle(accent.opacity(0.85))
                    }
                    Text(content.progress).foregroundStyle(.white.opacity(0.55))
                    if let skipped = content.skippedText {
                        Text(skipped).foregroundStyle(Color.orange.opacity(0.85))
                    }
                }
                .font(.system(size: 14))
            }
            .padding(40)
            .foregroundStyle(.white)
        }
        .ignoresSafeArea()
        .contentShape(Rectangle())
        .onTapGesture { if over { end() } }
        .environment(\.colorScheme, .dark)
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
    private var build: ((OverlayModel) -> AnyView)?
    private var endAt = Date()
    private var screenObserver: NSObjectProtocol?

    var onEnd: (() -> Void)?
    var onSnooze: (() -> Void)?
    var onSkip: (() -> Void)?
    var isShowing: Bool { !windows.isEmpty }

    func show(seconds: Int, content: BreakContent) {
        guard !isShowing else { return }
        endAt = Date().addingTimeInterval(TimeInterval(seconds))
        model = OverlayModel(seconds)
        build = { [weak self] model in
            AnyView(BreakView(model: model, total: seconds, content: content,
                              end: { [weak self] in self?.answer { self?.onEnd?() } },
                              snooze: { [weak self] in self?.answer { self?.onSnooze?() } },
                              skip: { [weak self] in self?.answer { self?.onSkip?() } },
                              turnOffScreen: { Self.turnOffDisplay() }))
        }
        openWindows()
        // A break can stay open a long time, so follow displays being plugged in or removed.
        screenObserver = NotificationCenter.default.addObserver(
            forName: NSApplication.didChangeScreenParametersNotification, object: nil, queue: .main) { [weak self] _ in
                guard let self, self.isShowing else { return }
                self.windows.forEach { $0.close() }
                self.windows = []
                self.openWindows()
            }
        let t = Timer.scheduledTimer(withTimeInterval: 0.5, repeats: true) { [weak self] _ in self?.tick() }
        RunLoop.main.add(t, forMode: .common)
        timer = t
    }

    private func openWindows() {
        guard let model, let build else { return }
        for screen in NSScreen.screens {
            let w = OverlayWindow(contentRect: screen.frame, styleMask: .borderless, backing: .buffered, defer: false)
            w.level = .screenSaver
            w.isOpaque = false
            w.backgroundColor = .clear
            w.hasShadow = false
            w.isReleasedWhenClosed = false
            w.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary, .stationary]
            w.contentView = ClickThroughView(rootView: build(model))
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
