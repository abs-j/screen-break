# ScreenBreak

Mac 1.4, Android 1.7.

Independent local timers for Apple silicon Macs running macOS 14+ and Android 12+. Both use local.screenbreak.fresh. No telemetry, ScreenBreak account, or device sync. The Mac app makes no network requests. Android makes them only for AI roasts, and only after you sign in to ChatGPT or save an OpenRouter key. Preferences are local. Cycle progress and missed counts live in memory and reset when the app process ends.

## Use

Open ScreenBreak.app and use the clock in the menu bar. This arm64 build is ad hoc signed and not notarized. On Android install ScreenBreak.apk, tap Enable timer, grant display over other apps, then return and tap Enable timer. Android uses an ongoing service notification. After a force stop, reopen ScreenBreak and enable the timer.

Click the Mac menu bar timer and choose Settings, or tap Settings at the top of Android. Reset session restarts the saved interval and cancels snooze without changing the next break, pause status or statistics. Enter whole numbers and Save. Restore defaults fills the fields, then Save confirms. Soft chimes are separate. Preferences stay local. An explicitly saved warning from a previous installation is preserved.

| Setting | Default | Range |
|---|---:|---:|
| Focus session | 20 min | 1–240 min |
| Floating countdown warning | 60 sec | 1–60 sec |
| Eyes | 30 sec | 5–1800 sec |
| Mind | 60 sec | 5–1800 sec |
| Move and water | 120 sec | 5–1800 sec |
| Snooze | 5 min | 1–60 min |
| Added break time after snooze | 50% | 0–200% |
| Hold to skip | 3 sec | 1–15 sec |
| Idle threshold | 120 sec | 10–1800 sec |

The warning occupies the final part of each session. With defaults it appears after 19 active minutes. Changing session length keeps time already worked. A shorter session already due starts at the next active tick. Existing breaks and snoozes keep their remaining time. Completing a break clears outstanding skips. The historical daily count remains visible. One snooze is permitted per break. Breaks close automatically.

Activity is estimated from time since input with a configurable idle threshold. Passive viewing may therefore pause the timer. Android observes touch timing via an overlay, without logging touch contents. Protected windows can suppress overlays. Deferral depends on OS signals. Mac checks the default input device and camera use. Android checks audio mode, recording activity and camera availability. Muted calls, other audio devices and unavailable cameras can give incomplete or false indications.

## Be present (Android)

Open ScreenBreak, tap **Be present: app shield**, allow usage access and turn on **Shield my chosen apps**.

1. Opening a chosen app shows an indigo shield that fills in one dot for each minute you have used that app today, with a roast and a launch delay. Pink dots are past your total at this time yesterday. Faint dots are what is left of it.
2. After the delay you can close the app or continue. Continuing means solving a challenge: math, number series, ordering, a word spelled backwards or a tile pattern. Each one is a different kind from the last, always in the same place. A wrong tap replaces it.
3. Solving it starts a timed window. A banner counts down the final 30 seconds.
4. When time is up the shield returns. Stopping earns 10 XP and extends the streak. Continuing resets the streak and uses another daily window. Closing at the first shield earns 5 XP.

| Setting | Default | Range |
|---|---:|---:|
| Time per window | 10 min | 1–120 min |
| Windows per app each day | 5 | 0–50, 0 for no limit |
| Launch delay | 10 sec | 0–120 sec, or set per app |
| Lockout hours | off, 22:00–07:00 | any range |

Windows run on clock time, including while you are in another app. The shield steps aside during calls and timed breaks. It pauses other audio while it is up. Detection uses Android usage events, so a chosen app can be visible for about a second first. Picture in picture and the second app in split screen are not covered.

Under Be present, tap **Continue with ChatGPT** to have your own ChatGPT plan write the roasts. This is OpenAI's [Sign in with ChatGPT](https://developers.openai.com/siwc/token-sharing-open-source) for locally run apps: you sign in on OpenAI's page in the browser, no API key is needed, and usage counts towards your plan. Manage or revoke it in ChatGPT settings. The newest Sol model is the default, and Model changes it. An OpenRouter key works as an alternative while you are signed out.

Each request sends the name and goals you enter, the time and date, your shielded apps by name with minutes and opens today and over the last seven full days, total phone minutes, windows used, streak and the last 12 roasts so they do not repeat. Apps you have not shielded are never named. The sign-in and key are encrypted with the Android keystore. If there is no sign-in, or the reply takes over 10 seconds, the shield shows a backup line built on the phone and says why.

## Automatic controls

On Mac, select Settings or Quick options from the status menu. On Android, use Automatic controls. Video counting, the two-second input pause and five-minute reset start enabled. Full-screen deferral, launch at login or boot and automatic chimes start disabled.

- Pause for 15, 30 or 60 minutes, or resume early. The timer freezes while paused. Pause is temporary and ends if the process exits.
- When a break falls due, wait up to 90 active seconds for a two-second gap in key presses on Mac or touches on Android. No typed text is read.
- After five minutes away, restart the focus interval without advancing the rotation. This respects longer configured idle thresholds and preserves a pending snooze or break.
- Video detection uses macOS display sleep prevention requests or Android audio marked as movie playback. Some apps prevent sleep for other reasons. Silent or unclassified video can be missed.
- Presentation mode uses frontmost window bounds on Mac and hidden status bars or attached presentation displays on Android. These are estimates. No screen image is captured. If detection is unreliable use Pause.
- For login startup, first put the Mac app in Applications, then enable Launch at login and approve it in System Settings if prompted. Android startup requires overlay access and may be restricted by manufacturer power settings.
- Preview chime works independently of automatic chimes and uses the selected app volume. System mute and media volume still apply.
- ScreenBreak keeps only the current local day's completed and skipped totals and the consecutive completion count. A skipped break ends the streak. Totals reset at local midnight and the streak carries over. Test notifications do not count. Tips alternate between general and morning, afternoon or evening suggestions.

## Build and test

Run bash mac.sh, bash android.sh and bash test.sh from this folder. Requires Xcode tools, JDK 17 and Android SDK platform 35 with build tools 35.0.0. Set ANDROID_HOME and JAVA_HOME if installed outside Homebrew defaults. Outputs appear in build/. Android generates a local development key in build/local.jks. Keep that file private for upgrades. Rebuilding from the source archive generates a different key, so it cannot update an existing installation signed with the original key. Use a separate secured release key for distribution.

Tests exercise the clock, shield rules, challenges and usage tally, not OS sensor behavior, audio or gesture rendering.

## Test break notification

Choose Test break notification in Mac Settings or the macOS status menu or on the Android home screen. Android requires display-over-other-apps access. The preview shows the saved countdown for up to ten seconds. Start shows a five-second sample of the next break. Snooze dismisses the test. An enabled timer continues normally. An Android test started with the timer stopped ends without enabling the timer. Live warnings, breaks and calls take priority.
