import Foundation

/// One thing to do on a break.
struct Activity: Equatable {
    enum Tag { case eyes, breath, move, posture, calm, energize, reflect }

    let id: String
    let kind: BreakKind
    let title: String
    let steps: String
    let why: String
    let tags: Set<Tag>
    var hours: ClosedRange<Int>? = nil   // local hours it suits; nil for any time
    var pacer: [Breath.Phase]? = nil     // a breathing rhythm to show, if any
}

/// Breathing rhythms for the on-screen pacer.
enum Breath {
    struct Phase: Equatable { let label: String; let seconds: Double; let scale: Double }
    static let box = [Phase(label: "In", seconds: 4, scale: 1), Phase(label: "Hold", seconds: 4, scale: 1),
                      Phase(label: "Out", seconds: 4, scale: 0.45), Phase(label: "Hold", seconds: 4, scale: 0.45)]
    static let longOut = [Phase(label: "In", seconds: 4, scale: 1), Phase(label: "Out", seconds: 6, scale: 0.45)]
    static let sigh = [Phase(label: "In", seconds: 2.5, scale: 0.85), Phase(label: "In again", seconds: 1, scale: 1),
                       Phase(label: "Long out", seconds: 6, scale: 0.45)]
    static let reach = [Phase(label: "Arms up, in", seconds: 4, scale: 1), Phase(label: "Arms down, out", seconds: 5, scale: 0.45)]
}

/// What the coach knows when it picks a break activity. All of it is local.
struct CoachContext {
    var hour: Int
    var recent: [String] = []            // ids shown lately, newest last
    var minutesSinceMove: Int? = nil     // since the last movement break or time away; nil if unknown
    var rotation: Int = 0                // breaks ties so suggestions vary
    var liked: Set<String> = []
    var disliked: Set<String> = []
}

struct Suggestion: Equatable {
    let activity: Activity
    let reason: String?                  // why this one was picked now, when there is a notable reason
}

/// Picks an activity that suits the break and the moment: gets you moving when you have sat a long time,
/// lifts energy in the afternoon slump, calms things down in the evening, and avoids repeats.
/// Pure, so it is tested with fixed inputs.
enum Coach {
    static let sittingTooLong = 60
    static let recentMemory = 6

    static func suggest(_ kind: BreakKind, _ c: CoachContext) -> Suggestion {
        let fits = catalog.filter { $0.kind == kind && ($0.hours?.contains(c.hour) ?? true) }
        let acceptable = fits.filter { !c.disliked.contains($0.id) }
        let usable = acceptable.isEmpty ? fits : acceptable
        let fresh = usable.filter { !c.recent.suffix(recentMemory).contains($0.id) }
        let pool = fresh.isEmpty ? usable : fresh
        let needsMove = (c.minutesSinceMove ?? 0) >= sittingTooLong && kind != .stretch
        let slump = (13...16).contains(c.hour)
        let evening = c.hour >= 20 || c.hour < 5

        func score(_ a: Activity) -> Int {
            var s = 0
            if needsMove && (a.tags.contains(.move) || a.tags.contains(.posture)) { s += 4 }
            if slump && a.tags.contains(.energize) { s += 2 }
            if evening && a.tags.contains(.calm) { s += 2 }
            if evening && a.tags.contains(.energize) { s -= 3 }
            if c.liked.contains(a.id) { s += 3 }
            return s
        }
        let best = pool.map(score).max() ?? 0
        let top = pool.filter { score($0) == best }
        let pick = top[((c.rotation % top.count) + top.count) % top.count]

        var reason: String?
        if needsMove && (pick.tags.contains(.move) || pick.tags.contains(.posture)), let m = c.minutesSinceMove {
            reason = "You've been sitting about \(sittingLabel(m)), so this one gets you up."
        } else if slump && pick.tags.contains(.energize) {
            reason = "A small energy lift for the afternoon dip."
        } else if evening && pick.tags.contains(.calm) {
            reason = "Something calming, since it's getting late."
        } else if c.liked.contains(pick.id) {
            reason = "One of your preferred activities."
        }
        return Suggestion(activity: pick, reason: reason)
    }

    static func sittingLabel(_ minutes: Int) -> String {
        minutes < 90 ? "\(minutes) minutes" : String(format: "%.1f hours", Double(minutes) / 60).replacingOccurrences(of: ".0 ", with: " ")
    }

    static let catalog: [Activity] = [
        // 30 seconds: eyes
        Activity(id: "eye.far", kind: .eye, title: "Look far away",
                 steps: "Find the farthest point you can see and let your eyes rest there. Soften your gaze.",
                 why: "Distant focus lets the muscles that hold close focus relax.", tags: [.eyes]),
        Activity(id: "eye.blink", kind: .eye, title: "Slow, full blinks",
                 steps: "Close your eyes gently for two seconds, then open. Ten times, slowly.",
                 why: "We blink less at screens. Full blinks spread fresh tears over your eyes.", tags: [.eyes, .calm]),
        Activity(id: "eye.palm", kind: .eye, title: "Palming",
                 steps: "Rub your palms warm, cup them over closed eyes and breathe in the dark.",
                 why: "Darkness and warmth give your eyes a complete rest.", tags: [.eyes, .calm]),
        Activity(id: "eye.window", kind: .eye, title: "Window break",
                 steps: "Stand up, walk to a window and find the farthest thing you can see.",
                 why: "Distant focus for your eyes, and a few steps for your body.", tags: [.eyes, .move]),
        Activity(id: "eye.circles", kind: .eye, title: "Eye circles",
                 steps: "Slowly trace a large circle with your eyes, three times each way. Then blink.",
                 why: "Moves your eyes through their full range after holding one position.", tags: [.eyes]),
        Activity(id: "eye.nearfar", kind: .eye, title: "Near and far",
                 steps: "Focus on your thumb at arm's length, then on something across the room. Switch five times.",
                 why: "Exercises your focusing, which stays locked at one distance while you work.", tags: [.eyes]),
        Activity(id: "eye.standtall", kind: .eye, title: "Stand and look across the room",
                 steps: "Stand up, roll your shoulders back, and rest your eyes on the far wall.",
                 why: "Eyes and posture reset in one go.", tags: [.eyes, .move, .posture]),
        Activity(id: "eye.daylight", kind: .eye, title: "Catch some daylight",
                 steps: "Look outside at the sky or the distance. Let the daylight in.",
                 why: "Daylight helps keep you alert and your body clock on time.", tags: [.eyes, .energize], hours: 7...17),

        // 1 minute: mind
        Activity(id: "mind.box", kind: .mindful, title: "Box breathing",
                 steps: "Follow the circle: in for 4, hold for 4, out for 4, hold for 4.",
                 why: "A steady rhythm gives a busy mind one simple thing to follow.", tags: [.breath, .calm], pacer: Breath.box),
        Activity(id: "mind.longout", kind: .mindful, title: "Longer out-breaths",
                 steps: "Breathe in for 4 and out for 6. Let your shoulders drop on each out-breath.",
                 why: "Slow breathing with longer exhales helps your body settle.", tags: [.breath, .calm], pacer: Breath.longOut),
        Activity(id: "mind.sigh", kind: .mindful, title: "Double in, long out",
                 steps: "Two breaths in through your nose, then one long breath out through your mouth.",
                 why: "A quick way to release tension when you feel wound up.", tags: [.breath, .calm], pacer: Breath.sigh),
        Activity(id: "mind.ground", kind: .mindful, title: "5, 4, 3, 2, 1",
                 steps: "Notice 5 things you see, 4 you can touch, 3 you hear, 2 you smell and 1 you taste.",
                 why: "Pulls your attention out of the screen and into the room.", tags: [.reflect]),
        Activity(id: "mind.scan", kind: .mindful, title: "Body scan",
                 steps: "Close your eyes. Move your attention from forehead to feet, softening each part as you go.",
                 why: "Finds the tension you've been holding without noticing.", tags: [.calm, .reflect]),
        Activity(id: "mind.good", kind: .mindful, title: "One good thing",
                 steps: "Think of one thing that went well today, and what made it happen.",
                 why: "Noticing what went well balances the mind's habit of scanning for problems.", tags: [.reflect]),
        Activity(id: "mind.intent", kind: .mindful, title: "Set your next 20 minutes",
                 steps: "Eyes closed, three slow breaths. Then name the one thing that matters most next.",
                 why: "You come back with a clear aim instead of reaching for the next tab.", tags: [.reflect, .energize], hours: 6...18),
        Activity(id: "mind.reach", kind: .mindful, title: "Standing breaths",
                 steps: "Stand up. Raise your arms as you breathe in, lower them as you breathe out.",
                 why: "Breath and movement together: calmer mind, looser body.", tags: [.breath, .move], pacer: Breath.reach),
        Activity(id: "mind.dim", kind: .mindful, title: "Wind down a notch",
                 steps: "Turn your screen brightness down a step, then take six slow breaths.",
                 why: "Dimmer light in the evening makes it easier to sleep later.", tags: [.calm, .breath], hours: 19...23, pacer: Breath.longOut),

        // 2 minutes: body and water
        Activity(id: "body.water", kind: .stretch, title: "Walk for water",
                 steps: "Refill your glass and take the long way back. Drink half of it standing.",
                 why: "Walking breaks up sitting, and you top up your water.", tags: [.move, .energize]),
        Activity(id: "body.neck", kind: .stretch, title: "Neck and shoulders",
                 steps: "Ear toward shoulder, 20 seconds each side. Then 10 slow shoulder rolls backwards.",
                 why: "Screen posture loads the neck and upper back. This releases them.", tags: [.posture, .calm]),
        Activity(id: "body.chest", kind: .stretch, title: "Open your chest",
                 steps: "Clasp your hands behind your back, lift them gently and look up. Hold, breathe, repeat 3 times.",
                 why: "Counteracts the forward hunch of working at a desk.", tags: [.posture]),
        Activity(id: "body.hips", kind: .stretch, title: "Hip flexor stretch",
                 steps: "Step one foot back into a lunge, tuck your hips and hold 30 seconds. Switch sides.",
                 why: "Long sitting tightens the front of the hips.", tags: [.move, .posture]),
        Activity(id: "body.squats", kind: .stretch, title: "Squats and calf raises",
                 steps: "10 slow squats, then 15 calf raises. Then drink some water.",
                 why: "Wakes up the big muscles and gets blood moving.", tags: [.move, .energize]),
        Activity(id: "body.wrists", kind: .stretch, title: "Wrists and hands",
                 steps: "Arm out, palm up, gently pull fingers back. Then palm down. 20 seconds each, both hands.",
                 why: "Typing and the mouse keep your forearms working the whole time.", tags: [.posture]),
        Activity(id: "body.twist", kind: .stretch, title: "Reach and twist",
                 steps: "Reach overhead and lean to each side. Then sit tall and twist gently each way.",
                 why: "Moves your spine in the directions sitting never does.", tags: [.posture, .move]),
        Activity(id: "body.stairs", kind: .stretch, title: "Take the stairs",
                 steps: "Walk up and down a flight of stairs, or march on the spot for a minute. Then water.",
                 why: "A short burst of movement is one of the best fixes for the afternoon slump.", tags: [.move, .energize], hours: 8...18),
        Activity(id: "body.fold", kind: .stretch, title: "Slow forward fold",
                 steps: "Stand, soften your knees and hang forward. Breathe slowly, then roll up one vertebra at a time.",
                 why: "A gentle stretch that also calms you down.", tags: [.posture, .calm]),
    ]
}
