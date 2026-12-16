import AppKit
import SwiftUI

final class PreBreakPillModel: ObservableObject {
    @Published var kind: BreakKind
    @Published var targetEndAt: Date
    @Published var totalSeconds: Int
    @Published var canSnooze: Bool

    init(kind: BreakKind, targetEndAt: Date, totalSeconds: Int, canSnooze: Bool) {
        self.kind = kind
        self.targetEndAt = targetEndAt
        self.totalSeconds = max(1, totalSeconds)
        self.canSnooze = canSnooze
    }
}

struct PreBreakPillView: View {
    @ObservedObject var model: PreBreakPillModel
    let startNow: () -> Void
    let snooze: () -> Void

    var body: some View {
        TimelineView(.animation) { ctx in
            let exactRemaining = max(0.0, model.targetEndAt.timeIntervalSince(ctx.date))
            let displaySeconds = max(1, Int(exactRemaining.rounded(.up)))
            let countdownLabel = displaySeconds >= 60
                ? "Break in \(breakClock(displaySeconds))"
                : "Break in \(displaySeconds)s"
            let progressFraction = min(1.0, max(0.0, exactRemaining / Double(max(1, model.totalSeconds))))

            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    Image(systemName: model.kind.symbol)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(.mint)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(countdownLabel)
                            .font(.system(size: 13, weight: .semibold, design: .rounded))
                            .monospacedDigit()
                            .foregroundStyle(.white)
                        Text(Tips.headline(model.kind))
                            .font(.system(size: 11))
                            .foregroundStyle(.white.opacity(0.72))
                            .lineLimit(1)
                    }

                    Spacer(minLength: 6)

                    Button("Start now", action: startNow)
                        .buttonStyle(.borderedProminent)
                        .tint(.teal)
                        .controlSize(.small)

                    if model.canSnooze {
                        Button("Snooze", action: snooze)
                            .buttonStyle(.bordered)
                            .controlSize(.small)
                    }
                }
                .padding(.horizontal, 14)
                .padding(.top, 10)
                .padding(.bottom, 8)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(Color.white.opacity(0.08))
                        Rectangle()
                            .fill(Color.mint.opacity(0.78))
                            .frame(width: geo.size.width * progressFraction)
                    }
                }
                .frame(height: 3)
            }
        }
        .frame(width: 356, height: 64)
        .background(
            RoundedRectangle(cornerRadius: 14)
                .fill(Color(red: 0.09, green: 0.12, blue: 0.17).opacity(0.95))
        )
        .clipShape(RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .strokeBorder(Color.white.opacity(0.16), lineWidth: 1)
        )
        .shadow(color: .black.opacity(0.35), radius: 14, y: 6)
        .environment(\.colorScheme, .dark)
    }
}

/// Non-focus-stealing floating corner pill shown briefly before a break begins.
final class PreBreakPillController {
    private var panel: NSPanel?
    private var model: PreBreakPillModel?

    var isShowing: Bool { panel != nil }

    func showOrUpdate(
        kind: BreakKind,
        remaining: TimeInterval,
        totalSeconds: Int,
        canSnooze: Bool,
        startNow: @escaping () -> Void,
        snooze: @escaping () -> Void
    ) {
        let estimatedEnd = Date().addingTimeInterval(remaining)
        if let model {
            model.kind = kind
            model.totalSeconds = max(1, totalSeconds)
            model.canSnooze = canSnooze
            // Only re-anchor targetEndAt if engine drift exceeds 0.9s, keeping motion uninterrupted.
            if abs(estimatedEnd.timeIntervalSince(model.targetEndAt)) > 0.9 {
                model.targetEndAt = estimatedEnd
            }
            return
        }

        let pillModel = PreBreakPillModel(
            kind: kind,
            targetEndAt: estimatedEnd,
            totalSeconds: totalSeconds,
            canSnooze: canSnooze
        )
        self.model = pillModel

        let screen = NSScreen.main ?? NSScreen.screens.first
        let visible = screen?.visibleFrame ?? NSRect(x: 0, y: 0, width: 1200, height: 800)
        let rect = NSRect(x: visible.maxX - 376, y: visible.minY + 24, width: 356, height: 64)

        let p = NSPanel(
            contentRect: rect,
            styleMask: [.borderless, .nonactivatingPanel],
            backing: .buffered,
            defer: false
        )
        p.level = .floating
        p.collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary]
        p.isOpaque = false
        p.backgroundColor = .clear
        p.hasShadow = false
        p.contentViewController = NSHostingController(
            rootView: PreBreakPillView(model: pillModel, startNow: startNow, snooze: snooze)
        )
        p.alphaValue = 0
        p.orderFrontRegardless()
        NSAnimationContext.runAnimationGroup { $0.duration = 0.25; p.animator().alphaValue = 1 }
        panel = p
    }

    func dismiss() {
        guard let closing = panel else { return }
        panel = nil
        model = nil
        NSAnimationContext.runAnimationGroup({ ctx in
            ctx.duration = 0.2
            closing.animator().alphaValue = 0
        }, completionHandler: {
            closing.orderOut(nil)
            closing.close()
        })
    }
}
