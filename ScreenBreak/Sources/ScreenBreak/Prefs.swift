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
        "waitForPause": true,    // hold a due break until you pause typing, for up to `pauseGraceSeconds`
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
    }

    private static func int(_ key: String) -> Int {
        (UserDefaults.standard.object(forKey: key) as? Int) ?? (defaults[key] as! Int)
    }
    private static func bool(_ key: String) -> Bool {
        (UserDefaults.standard.object(forKey: key) as? Bool) ?? (defaults[key] as! Bool)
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
