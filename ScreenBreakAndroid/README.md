# ScreenBreak for Android

The phone version of ScreenBreak: short, encouraging breaks that count your screen-on time.

## A session

20 minutes of screen time, then a **20 second eye break**. 20 minutes later a **1 minute mindfulness break**. 20 minutes after that, at the hour, a **2 minute stretch and water break**. Then the next session begins.

- **Breaks wait for you.** The countdown runs to zero and stays there until you tap anywhere. The next 20 minutes start at your tap.
- **Full screen and silent:** breaks draw over other apps, with no sounds or notifications. This needs the "Display over other apps" permission, which the app has a button for. Without it, breaks only show inside the app.
- **Calls:** while the phone rings, you are in a call, or an app uses the microphone or camera, a break waits until that stops. A break also waits while the phone is locked.
- **One snooze per break** (default 5 minutes). Skip moves on and is recorded.
- **Smart counting (default):** the timer runs while you touch the screen or a video is playing. With neither for 2 minutes (adjustable) it pauses. Touches are noticed through the overlay permission, with an invisible one-pixel window that never sees where you touch. Video is seen through the audio apps are playing. Without the permission it falls back to screen-on counting.
- **Screen-on counting (optional):** the timer runs whenever the screen is on.
- **Time away:** a short absence only pauses. 5 minutes or more restarts the current 20 minutes, and 15 minutes or more starts a fresh session.
- **Evening wind-down:** an optional one-a-night reminder before the bedtime you set.

Defaults match the Mac app.

## Install

You need a phone with USB debugging on and a JDK 17.

```bash
./build.sh --install
```

This runs the unit tests, builds `app/build/outputs/apk/debug/app-debug.apk`, installs it and opens the app.

## The status notification

The app keeps a small foreground service running so it can see the screen turn on and off, and Android requires such a service to show a notification. It is silent and minimal. To hide it, open Settings in the app and tap "Hide the status notification", which opens the system page for that channel; switch **Allow notifications** off. The timer keeps working. Android may then list ScreenBreak under active apps in the notification shade.

## Keep it running

The app runs a small foreground service (the quiet "ScreenBreak" notification) so it can see the screen turn on and off. If reminders stop after a while, open Settings in the app, tap "Keep running in the background", and set battery to Unrestricted. Samsung's battery manager can otherwise stop background apps.

## Layout

```
app/src/main/java/com/screenbreak/
  BreakEngine.kt     session order, calls, away rules (pure Kotlin, unit-tested)
  Prefs.kt           settings, tips, wind-down timing
  Stats.kt           daily taken/skipped counts
  BreakService.kt    foreground service, screen on/off, 1 s ticker
  Notifier.kt        status and bedtime notifications
  Core.kt            shared state for the service, actions and UI
  Receivers.kt       notification actions, boot, wind-down alarm
  MainActivity.kt    home and settings screens (Jetpack Compose)
app/src/test/        unit tests
```

## Notes

- Debug-signed only. It is not set up for the Play Store.
- All data stays on the phone.
- Wording uses "commonly recommended" style phrasing. The 20-20-20 rule and the break lengths are conventions with limited trial support, not medical advice.
