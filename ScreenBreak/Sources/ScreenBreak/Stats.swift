import Foundation

/// The breaks of a session, in the order they come round.
enum BreakKind: String, CaseIterable {
    case eye, mindful, stretch

    var title: String {
        switch self {
        case .eye: return "Eye break"
        case .mindful: return "Mind break"
        case .stretch: return "Move and water break"
        }
    }
    var symbol: String {
        switch self {
        case .eye: return "eye"
        case .mindful: return "leaf"
        case .stretch: return "figure.walk"
        }
    }
    /// Short name for menus and counts.
    var short: String {
        switch self {
        case .eye: return "eyes"
        case .mindful: return "mind"
        case .stretch: return "move"
        }
    }
}
enum BreakOutcome { case taken, skipped }

struct DayStats: Codable, Equatable {
    var eyeTaken = 0, eyeSkipped = 0, mindfulTaken = 0, mindfulSkipped = 0, stretchTaken = 0, stretchSkipped = 0
    var stretchSeconds = 0   // credited time on stretch breaks

    // The stretch break replaced the walk break and keeps its stored keys.
    enum CodingKeys: String, CodingKey {
        case eyeTaken, eyeSkipped, mindfulTaken, mindfulSkipped
        case stretchTaken = "walkTaken", stretchSkipped = "walkSkipped", stretchSeconds = "walkSeconds"
    }

    var taken: Int { eyeTaken + mindfulTaken + stretchTaken }
}

extension DayStats {
    /// Tolerates data saved before some counts existed.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func read(_ k: CodingKeys) throws -> Int { try c.decodeIfPresent(Int.self, forKey: k) ?? 0 }
        eyeTaken = try read(.eyeTaken); eyeSkipped = try read(.eyeSkipped)
        mindfulTaken = try read(.mindfulTaken); mindfulSkipped = try read(.mindfulSkipped)
        stretchTaken = try read(.stretchTaken); stretchSkipped = try read(.stretchSkipped)
        stretchSeconds = try read(.stretchSeconds)
    }
}

/// Per-day counts of breaks taken and skipped, kept for the last 60 days.
enum Stats {
    static var store: UserDefaults = .standard
    private static let key = "dayStats"

    static func dayKey(_ date: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: date)
    }

    private static func load() -> [String: DayStats] {
        guard let data = store.data(forKey: key),
              let map = try? JSONDecoder().decode([String: DayStats].self, from: data) else { return [:] }
        return map
    }

    /// Breaks taken in a row. A skip ends the run; a snooze does not.
    static var streak: Int { store.integer(forKey: "streak") }
    static var bestStreak: Int { store.integer(forKey: "bestStreak") }
    static var lastOutcomeTaken: Bool { store.bool(forKey: "lastOutcomeTaken") }

    static func today(_ date: Date = Date()) -> DayStats { load()[dayKey(date)] ?? DayStats() }

    /// "Skipped today: 1 eye, 1 stretch. This one is a fresh chance.", or nil when nothing was skipped.
    static func skippedSummary(_ s: DayStats) -> String? {
        var parts: [String] = []
        if s.eyeSkipped > 0 { parts.append("\(s.eyeSkipped) eye") }
        if s.mindfulSkipped > 0 { parts.append("\(s.mindfulSkipped) mind") }
        if s.stretchSkipped > 0 { parts.append("\(s.stretchSkipped) move") }
        return parts.isEmpty ? nil : "Skipped today: " + parts.joined(separator: ", ") + ". This one is a fresh chance."
    }

    static func record(_ kind: BreakKind, _ outcome: BreakOutcome, on date: Date = Date(), seconds: Int = 0) {
        var all = load()
        var s = all[dayKey(date)] ?? DayStats()
        switch (kind, outcome) {
        case (.eye, .taken): s.eyeTaken += 1
        case (.eye, .skipped): s.eyeSkipped += 1
        case (.mindful, .taken): s.mindfulTaken += 1
        case (.mindful, .skipped): s.mindfulSkipped += 1
        case (.stretch, .taken): s.stretchTaken += 1; s.stretchSeconds += max(0, seconds)
        case (.stretch, .skipped): s.stretchSkipped += 1
        }
        if outcome == .taken {
            s.eyeSkipped = 0
            s.mindfulSkipped = 0
            s.stretchSkipped = 0
        }
        all[dayKey(date)] = s
        store.set(outcome == .taken, forKey: "lastOutcomeTaken")
        if outcome == .taken {
            store.set(streak + 1, forKey: "streak")
            store.set(max(bestStreak, streak), forKey: "bestStreak")
        } else {
            store.set(0, forKey: "streak")
        }
        for old in all.keys.sorted().dropLast(60) { all[old] = nil }
        if let data = try? JSONEncoder().encode(all) { store.set(data, forKey: key) }
    }

    static func clearAll() {
        for k in ["dayStats", "streak", "bestStreak", "lastOutcomeTaken", "recentActivities", "likedActivities", "dislikedActivities"] {
            store.removeObject(forKey: k)
        }
    }
}
