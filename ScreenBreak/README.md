# ScreenBreak

A macOS menu bar app that cheers you on to take short breaks, counting only the time you are actually at the screen.

## A session

| When | Break | Default length |
|---|---|---|
| After 20 minutes | Eye break | 30 s |
| 20 minutes later | Mind break, often with a breathing pacer | 1 min |
| 20 minutes later | Move and water break | 2 min |

Then round again.

- **A suggestion for every break.** A local coach picks from about 25 activities: distant focus, palming and blinking for the eyes; box breathing, longer out-breaths, grounding and reflection for the mind; neck, chest, hip and wrist stretches, squats and walks for the body. It picks by break type, time of day (energizers in the afternoon dip, calming ones in the evening) and how long you have sat (after an hour without moving, even the short breaks get you standing). It avoids repeating the last six. The break screen says why it picked one when there is a notable reason.
- **Unobtrusive timing.** The menu bar counts down the last minute. When a break is due it waits for a 3 second pause in your typing, for up to 90 seconds, so it does not cut you off mid-sentence. Watching video with your hands off does not wait.
- **Breaks wait for you.** The countdown runs to zero and stays there until you click anywhere. The next 20 minutes start at your click.
- **Skipping is deliberate.** Skip needs a 3 second press-and-hold; Esc does nothing. A skip ends your run of breaks in a row, and the day's skips show on later breaks as a fresh chance.
- **Snooze costs a little.** One snooze per break (default 5 minutes), and the break comes back 50% longer.
- **Silent:** breaks have no sounds or notifications. Only the optional bedtime reminder uses a notification.
- **Calls:** while any app uses the microphone or camera, a break waits until that stops.
- **Smart counting (default):** the timer runs while you use the keyboard or mouse, or while a video is playing. With neither for 2 minutes it pauses. **Screen on** and **Input only** modes are also available.
- **Time away:** a short absence only pauses. 5 minutes or more restarts the current 20 minutes (and counts as having moved), and 15 minutes or more starts a fresh session. A break that is already open stays open.

Intervals and lengths are adjustable in Settings. The suggestions are general wellbeing habits, not medical advice.

## Install

1. Run `./build.sh --dmg`, then open `dist/ScreenBreak-2.0.0.dmg` and drag ScreenBreak to Applications.
2. The app is signed ad hoc, not notarized. On first launch, right-click the app and choose Open, then confirm.
3. Look for the eye icon in the menu bar.

If the icon is missing, the menu bar is probably full. On a Mac with a notch, items that do not fit are hidden behind it. Quit another menu bar app or Cmd-drag icons off the bar.

## Menu

The menu bar shows minutes to the next break, or the break countdown .

| Item | Does |
|---|---|
| Skip this break / Snooze | Answer the open break |
| Today | Breaks taken and skipped, and your run of breaks in a row |
| Take an eye / mind / move and water break now | Opens that break; the session carries on after it |
| Restart session | Back to the start, with the eye break next |
| Pause / Resume | Stops the timer |
| Settings… (Cmd-,) | Session lengths, counting mode, away rules, launch at login |

## Build and test

Requires macOS 13+ and the Swift toolchain (Command Line Tools is enough; Xcode is not needed).

```bash
./build.sh          # builds build/ScreenBreak.app
./build.sh --dmg    # also builds dist/ScreenBreak-<version>.dmg
./test.sh           # runs the simulated-clock self-tests
```

The tests drive the timer engine with a fake clock, so they cover the session order, typing-pause wait, call, away, snooze, streak, coach and stats rules without waiting in real time. They do not cover the UI, notifications or the overlay.

To preview a break screen (it does not touch your stats), run one of `eye`, `mindful` or `stretch`. The countdown is 5 seconds unless you add a length, such as `--demo mindful 30`:

```bash
pkill -x ScreenBreak; open build/ScreenBreak.app --args --demo eye
```

The version is in `VERSION`. To sign with a Developer ID instead of ad hoc, run `SIGN_IDENTITY="Developer ID Application: Your Name (TEAMID)" ./build.sh --dmg`. Notarization is a separate step (`xcrun notarytool`) and needs a paid Apple Developer account.

## Layout

```
Sources/ScreenBreak/
  Engine.swift        timers, away detection, break outcomes
  Prefs.swift         settings and defaults
  Stats.swift         daily taken/skipped counts, run of breaks in a row
  Coach.swift         activity catalog and the context-aware picker
  Tips.swift          headlines, cheers, wind-down timing
  AppDelegate.swift   menu bar item, menu, bedtime reminder
  Overlay.swift       full-screen break, breathing pacer, hold-to-skip
  SettingsView.swift  Settings and Welcome windows
  SelfTest.swift      tests (run with --selftest)
scripts/make-icon.swift   draws the app icon
```

## Data

Settings, the last 60 days of break counts, your run of breaks and the last few suggestions are stored in `~/Library/Preferences/com.local.screenbreak.plist`. Nothing leaves your Mac.
