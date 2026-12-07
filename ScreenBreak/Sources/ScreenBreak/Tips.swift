import Foundation

/// Suggestions and encouragement shown on breaks. Pure functions so they can be tested.
enum Tips {
    static let cheers = [
        "You showed up for yourself. That counts.",
        "Small breaks, big difference. You're doing great.",
        "Your future self says thank you.",
        "Great focus. Now enjoy the reward.",
        "One kind choice at a time. Keep going!",
    ]

    /// The line for a given counter; wraps around the list.
    static func pick(_ list: [String], _ index: Int) -> String {
        list[((index % list.count) + list.count) % list.count]
    }

    /// The big line on a break screen.
    static func headline(_ kind: BreakKind) -> String {
        switch kind {
        case .eye: return "30 seconds for your eyes"
        case .mindful: return "A minute for your mind"
        case .stretch: return "Two minutes to move and drink water"
        }
    }

    /// Shown once the countdown reaches zero.
    static func finished(_ kind: BreakKind) -> String {
        switch kind {
        case .eye: return "Eyes refreshed. Click anywhere to carry on."
        case .mindful: return "Nicely done. Click anywhere when you're ready."
        case .stretch: return "Great work. Click anywhere when you're back."
        }
    }

    /// "7 breaks in a row · best 12", or nil before the first.
    static func streak(_ run: Int, best: Int) -> String? {
        guard run > 0 else { return best > 0 ? "Start a new run with this one. Your best is \(best)." : nil }
        let core = run == 1 ? "1 break in a row" : "\(run) breaks in a row"
        return run >= best ? core + ", your best yet" : core + " · best \(best)"
    }

    static func progress(taken: Int) -> String {
        switch taken {
        case 0: return "Your first break of the day. Great way to start!"
        case 1: return "1 break done today. You're on your way!"
        default: return "\(taken) breaks done today. Keep it going!"
        }
    }
}

/// Bedtime wind-down reminder timing. Pure so it can be tested.
enum WindDown {
    /// Minutes since midnight at which the reminder should fire.
    static func target(bedtimeMinutes: Int, leadMinutes: Int) -> Int {
        (((bedtimeMinutes - leadMinutes) % 1440) + 1440) % 1440
    }

    /// Identifies which night a reminder belongs to, so it fires once per night even across midnight.
    static func nightStamp(now: Date, bedtimeMinutes: Int, leadMinutes: Int, calendar: Calendar = .current) -> (due: Bool, stamp: String) {
        let c = calendar.dateComponents([.hour, .minute], from: now)
        let nowMin = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        let since = ((nowMin - target(bedtimeMinutes: bedtimeMinutes, leadMinutes: leadMinutes)) % 1440 + 1440) % 1440
        // Due for 15 minutes after the target, so a Mac that was asleep at the exact minute still reminds you.
        let anchor = now.addingTimeInterval(-TimeInterval(since * 60))
        return (since < 15, Stats.dayKey(anchor))
    }
}
