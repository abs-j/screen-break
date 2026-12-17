import Foundation

/// User settings, stored in UserDefaults. The SwiftUI settings window binds to the same keys via @AppStorage,
/// so the defaults here must match the ones declared in `SettingsView`.
enum Prefs {
    static let defaults: [String: Any] = [
        "breakEveryMinutes": 20,
        "eyeSeconds": 30,
        "mindfulSeconds": 60,
        "stretchSeconds": 120,
        "sessionResetMinutes": 15,
        "windDown": false,
        "bedtimeMinutes": 1350,      // 22:30
        "windDownLead": 60,
        "idleSeconds": 30,
        "countMode": "smart",    // "smart" = input or video, "screen" = screen-on time, "active" = input only
        "smartIdleSeconds": 120,
        "snoozeMinutes": 5,
        "waitForPause": false,   // optional: hold a due break until you pause typing, for up to `pauseGraceSeconds`
        "preBreakPillSeconds": 30,
        "deferFullscreenApps": false,
        "chimeEnabled": true,
        "chimeVolume": 0.35,
        "autoResumeAfterBreak": false,
        "holdToSkipSeconds": 3.0,
        "onboarded": false,
    ]
    static func registerDefaults() {
        UserDefaults.standard.register(defaults: defaults)
        // Smart became the default counting mode; move existing installs over once.
        if !UserDefaults.standard.bool(forKey: "smartDefaultApplied") {
            UserDefaults.standard.set("smart", forKey: "countMode")
            UserDefaults.standard.set(true, forKey: "smartDefaultApplied")
        }
        // 2.0 moved the eye break from 20 to 30 seconds; move installs still on the old default.
        if !UserDefaults.standard.bool(forKey: "v2Applied") {
            if UserDefaults.standard.object(forKey: "eyeSeconds") as? Int == 20 { UserDefaults.standard.set(30, forKey: "eyeSeconds") }
            UserDefaults.standard.set(true, forKey: "v2Applied")
        }
        // 2.1.1 moved the default pre-break notification countdown from 15 to 30 seconds.
        if !UserDefaults.standard.bool(forKey: "v211Applied") {
            if UserDefaults.standard.object(forKey: "preBreakPillSeconds") as? Int == 15 {
                UserDefaults.standard.set(30, forKey: "preBreakPillSeconds")
            }
            UserDefaults.standard.set(true, forKey: "v211Applied")
        }
    }

    private static func int(_ key: String) -> Int {
        (UserDefaults.standard.object(forKey: key) as? Int) ?? (defaults[key] as! Int)
    }
    private static func bool(_ key: String) -> Bool {
        (UserDefaults.standard.object(forKey: key) as? Bool) ?? (defaults[key] as! Bool)
    }

    private static func double(_ key: String) -> Double {
        (UserDefaults.standard.object(forKey: key) as? Double) ?? (defaults[key] as! Double)
    }

    static var breakEveryMinutes: Int { int("breakEveryMinutes") }
    static var sessionResetMinutes: Int { int("sessionResetMinutes") }
    static var idleSeconds: Int { int("idleSeconds") }
    /// How long each kind of break lasts before overtime.
    static func seconds(_ kind: BreakKind) -> Int { int(kind.rawValue + "Seconds") }
    static var windDown: Bool { bool("windDown") }
    static var bedtimeMinutes: Int { int("bedtimeMinutes") }
    static var windDownLead: Int { int("windDownLead") }
    static var smartIdleSeconds: Int { int("smartIdleSeconds") }
    static var snoozeMinutes: Int { int("snoozeMinutes") }
    static var waitForPause: Bool { bool("waitForPause") }
    static var preBreakPillSeconds: Int { int("preBreakPillSeconds") }
    static var deferFullscreenApps: Bool { bool("deferFullscreenApps") }
    static var chimeEnabled: Bool { bool("chimeEnabled") }
    static var chimeVolume: Double { double("chimeVolume") }
    static var autoResumeAfterBreak: Bool { bool("autoResumeAfterBreak") }
    static var holdToSkipSeconds: Double { max(1.0, double("holdToSkipSeconds")) }
    /// The longest a due break waits for a pause in your typing.
    static let pauseGraceSeconds: TimeInterval = 90
    /// This much quiet on the keyboard and mouse counts as a natural pause.
    static let naturalPauseSeconds: TimeInterval = 3
    /// A snoozed break comes back this much longer.
    static let snoozePenalty = 1.5
    static var countMode: String { UserDefaults.standard.string(forKey: "countMode") ?? "smart" }
    /// Smart and active-use modes both pause when you are idle; screen-on mode does not.
    static var countActiveOnly: Bool { countMode != "screen" }
    static var isSmart: Bool { countMode == "smart" }
    static var onboarded: Bool {
        get { bool("onboarded") }
        set { UserDefaults.standard.set(newValue, forKey: "onboarded") }
    }

    static var likedActivities: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: "likedActivities") ?? []) }
        set { UserDefaults.standard.set(Array(newValue).sorted(), forKey: "likedActivities") }
    }

    static var dislikedActivities: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: "dislikedActivities") ?? []) }
        set { UserDefaults.standard.set(Array(newValue).sorted(), forKey: "dislikedActivities") }
    }

    static func toggleReaction(id: String, liked: Bool) {
        var likes = likedActivities
        var dislikes = dislikedActivities
        if liked {
            dislikes.remove(id)
            if likes.contains(id) { likes.remove(id) } else { likes.insert(id) }
        } else {
            likes.remove(id)
            if dislikes.contains(id) { dislikes.remove(id) } else { dislikes.insert(id) }
        }
        likedActivities = likes
        dislikedActivities = dislikes
    }

    /// Restore every setting to its default. Used by the Settings window and the self-test.
    static func reset() {
        for (k, v) in defaults where k != "onboarded" { UserDefaults.standard.set(v, forKey: k) }
    }
}

/// "20 seconds", "1 minute", "90 seconds".
func durationLabel(seconds s: Int) -> String {
    if s >= 60 && s % 60 == 0 { return s == 60 ? "1 minute" : "\(s / 60) minutes" }
    return "\(s) seconds"
}
