# ScreenBreak

A private, local screen break app that helps you rest your eyes, mind and body while you work.

Every 20 minutes of real screen time you get a break, rotating **30 seconds for your eyes, 1 minute for your mind, 2 minutes to move and drink water**. Each break suggests something worth doing, picked for the time of day and how long you've been sitting.

- **Unobtrusive:** the menu bar counts down the last minute, and a due break waits for a pause in your typing (up to 90 s) so it never cuts you off mid-sentence.
- **Hard to dodge, kindly:** skipping needs a 3 second hold, a snooze makes the break 50% longer, and you build a run of breaks in a row.
- **Context-aware coach:** energizers for the afternoon dip, calming ones in the evening, and after an hour without moving even the short breaks get you standing. A breathing pacer guides the mind breaks.
- **Smart counting:** pauses when you step away, keeps counting while you watch video, holds breaks during calls (mic or camera in use).
- **Private:** no accounts, no network, no analytics. Everything stays on your device.

| Platform | Folder | Status |
|---|---|---|
| macOS 13+ (menu bar app) | [`ScreenBreak/`](ScreenBreak) | 2.0, full feature set above |
| Android 12+ | [`ScreenBreakAndroid/`](ScreenBreakAndroid) | 1.2, APK in Releases (20 s eye break, no coach yet) |

## Download

From **[Releases](https://github.com/abs-j/screen-break/releases/latest)**:

- **Mac:** `ScreenBreak-2.0.0.dmg`. Drag it to Applications, then right-click the app and choose Open on first launch (it is not notarized).
- **Android 12+:** `ScreenBreak-Android-1.2.0.apk`. Open it on your phone and allow the install. Then grant "Display over other apps" in the app. Not on the Play Store.

## Build from source (macOS)

```bash
cd ScreenBreak
./build.sh --dmg   # builds build/ScreenBreak.app and dist/ScreenBreak-<version>.dmg
./test.sh          # simulated-clock self-tests
```

Needs the Swift toolchain (Command Line Tools is enough). The app is signed ad hoc, so on first launch right-click it and choose Open. See [`ScreenBreak/README.md`](ScreenBreak/README.md) for details.

The suggestions are general wellbeing habits, not medical advice.

## License

MIT
