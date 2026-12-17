import AppKit
import SwiftUI
import ServiceManagement
import UserNotifications

/// Launch-at-login toggle shared by the Settings and Welcome windows.
struct LaunchAtLoginToggle: View {
    @State private var enabled = SMAppService.mainApp.status == .enabled
    @State private var error: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Toggle("Launch at login", isOn: Binding(
                get: { enabled },
                set: { on in
                    do {
                        if on { try SMAppService.mainApp.register() } else { try SMAppService.mainApp.unregister() }
                        error = nil
                    } catch {
                        self.error = "Could not change login item: \(error.localizedDescription)"
                    }
                    enabled = SMAppService.mainApp.status == .enabled
                }))
            if let error { Text(error).font(.caption).foregroundStyle(.red) }
        }
    }
}

struct SettingsView: View {
    @AppStorage("breakEveryMinutes") private var breakEveryMinutes = 20
    @AppStorage("eyeSeconds") private var eyeSeconds = 30
    @AppStorage("mindfulSeconds") private var mindfulSeconds = 60
    @AppStorage("stretchSeconds") private var stretchSeconds = 120
    @AppStorage("sessionResetMinutes") private var sessionResetMinutes = 15
    @AppStorage("windDown") private var windDown = false
    @AppStorage("bedtimeMinutes") private var bedtimeMinutes = 1350
    @AppStorage("windDownLead") private var windDownLead = 60
    @AppStorage("idleSeconds") private var idleSeconds = 30
    @AppStorage("smartIdleSeconds") private var smartIdleSeconds = 120
    @AppStorage("snoozeMinutes") private var snoozeMinutes = 5
    @AppStorage("countMode") private var countMode = "smart"
    @AppStorage("waitForPause") private var waitForPause = false
    @AppStorage("preBreakPillSeconds") private var preBreakPillSeconds = 30
    @AppStorage("deferFullscreenApps") private var deferFullscreenApps = false
    @AppStorage("chimeEnabled") private var chimeEnabled = true
    @AppStorage("chimeVolume") private var chimeVolume = 0.35
    @AppStorage("autoResumeAfterBreak") private var autoResumeAfterBreak = false
    @AppStorage("holdToSkipSeconds") private var holdToSkipSeconds = 3.0

    @State private var showClearStatsAlert = false
    private let chimeTester = ChimePlayer()

    private func lengthPicker(_ title: String, _ value: Binding<Int>, _ options: [Int]) -> some View {
        Picker(title, selection: value) {
            ForEach(options, id: \.self) { Text(durationLabel(seconds: $0)).tag($0) }
        }
    }

    private var bedtimeBinding: Binding<Date> {
        Binding(
            get: {
                Calendar.current.date(bySettingHour: bedtimeMinutes / 60, minute: bedtimeMinutes % 60, second: 0, of: Date()) ?? Date()
            },
            set: {
                let c = Calendar.current.dateComponents([.hour, .minute], from: $0)
                bedtimeMinutes = (c.hour ?? 22) * 60 + (c.minute ?? 30)
            })
    }

    var body: some View {
        Form {
            Section {
                Picker("Count", selection: $countMode) {
                    Text("Smart").tag("smart")
                    Text("Screen on").tag("screen")
                    Text("Input only").tag("active")
                }
                .pickerStyle(.segmented)
                .labelsHidden()
            } header: {
                Text("Count time")
            } footer: {
                Text(countMode == "smart"
                     ? "Timers run while you use the keyboard or mouse, or while a video is playing. With neither, they pause."
                     : countMode == "screen"
                     ? "Timers run whenever the screen is on, even if you are not typing. "
                     : "Timers run only while you use the keyboard or mouse. Video that you are just watching does not count.")
            }
            Section {
                Stepper("A break every \(breakEveryMinutes) min", value: $breakEveryMinutes, in: 5...60, step: 5)
                lengthPicker("1. Eye break", $eyeSeconds, [20, 30, 60])
                lengthPicker("2. Mind break", $mindfulSeconds, [30, 60, 120, 180, 300])
                lengthPicker("3. Move and water", $stretchSeconds, [60, 120, 180, 300, 600])
                Toggle("Wait for a pause in my typing", isOn: $waitForPause)
                Picker("Pre-break countdown", selection: $preBreakPillSeconds) {
                    Text("Off").tag(0)
                    Text("15 seconds before").tag(15)
                    Text("30 seconds before").tag(30)
                    Text("45 seconds before").tag(45)
                    Text("1 minute before").tag(60)
                }
                Toggle("Auto-resume when countdown ends", isOn: $autoResumeAfterBreak)
                Toggle("Also defer during fullscreen apps", isOn: $deferFullscreenApps)
            } header: {
                Text("Your session")
            } footer: {
                Text("The three breaks take turns, each with a suggestion picked for the time of day, how long you've been sitting, and your thumbs-up/down feedback. With auto-resume off, breaks wait for your click once the timer reaches zero.")
            }
            Section {
                if countMode == "smart" {
                    Stepper("Idle after \(smartIdleSeconds) s with no input or video", value: $smartIdleSeconds, in: 30...600, step: 15)
                } else if countMode == "active" {
                    Stepper("Away after \(idleSeconds) s without input", value: $idleSeconds, in: 15...300, step: 5)
                }
                Stepper("Start a fresh session after \(sessionResetMinutes) min away", value: $sessionResetMinutes, in: 10...120, step: 5)
            } header: {
                Text("Time away")
            } footer: {
                Text("A short absence only pauses the timer. 5 minutes or more restarts the current stretch of screen time.")
            }
            Section {
                Toggle("Remind me to wind down before bed", isOn: $windDown)
                    .onChange(of: windDown) { on in
                        if on { UNUserNotificationCenter.current().requestAuthorization(options: [.alert]) { _, _ in } }
                    }
                DatePicker("Bedtime", selection: bedtimeBinding, displayedComponents: .hourAndMinute)
                    .disabled(!windDown)
                Stepper("Remind me \(windDownLead) min before", value: $windDownLead, in: 15...180, step: 15)
                    .disabled(!windDown)
            } header: {
                Text("Evening")
            } footer: {
                Text("One notification a night. A consistent bedtime and a dim, cool room are the sleep habits with the best support.")
            }
            Section {
                Toggle("Soft harmonic break chimes", isOn: $chimeEnabled)
                if chimeEnabled {
                    HStack {
                        Text("Chime volume")
                        Slider(value: $chimeVolume, in: 0.05...1.0)
                        Button("Test") {
                            chimeTester.playStartChime(volume: chimeVolume)
                        }
                        .controlSize(.small)
                    }
                }
            } header: {
                Text("Cues & Sound")
            } footer: {
                Text("Gentle synthesized start and completion chimes, generated locally without external audio files.")
            }
            Section {
                Picker("Snooze length", selection: $snoozeMinutes) {
                    ForEach([1, 2, 5, 10, 15], id: \.self) { Text("\($0) min").tag($0) }
                }
                Picker("Hold-to-skip duration", selection: $holdToSkipSeconds) {
                    Text("2 seconds").tag(2.0)
                    Text("3 seconds").tag(3.0)
                    Text("5 seconds").tag(5.0)
                }
            } header: {
                Text("Snooze & Friction")
            } footer: {
                Text("Each break can be snoozed once, and comes back 50% longer. Skipping requires holding the button and ends your run of breaks in a row.")
            }
            Section {
                LaunchAtLoginToggle()
                HStack {
                    Button("Restore defaults") { Prefs.reset() }
                    Spacer()
                    Button("Clear stats", role: .destructive) { showClearStatsAlert = true }
                }
            } header: {
                Text("General & Privacy")
            } footer: {
                Text("100% private and local: settings, streaks, and activity feedback stay in ~/Library/Preferences/com.local.screenbreak.plist with zero network requests.")
            }
        }
        .formStyle(.grouped)
        .frame(minWidth: 440, idealWidth: 460, maxWidth: 520, minHeight: 520, idealHeight: 680, maxHeight: 820)
        .alert("Clear local stats?", isPresented: $showClearStatsAlert) {
            Button("Cancel", role: .cancel) {}
            Button("Clear", role: .destructive) { Stats.clearAll() }
        } message: {
            Text("This clears your daily break counts, streak, and activity reactions while keeping your settings.")
        }
    }
}

struct WelcomeView: View {
    let start: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            Image(nsImage: NSApp.applicationIconImage)
                .resizable().frame(width: 96, height: 96)
            Text("Welcome to ScreenBreak").font(.title.bold())
            VStack(alignment: .leading, spacing: 10) {
                Label("Every 20 minutes of screen time, a break: 30 seconds for your eyes, then 1 minute for your mind, then 2 minutes to move and drink water. Then round again.", systemImage: "eye")
                Label("Each break suggests something to do, picked for the time of day and how long you've been sitting.", systemImage: "sparkles")
                Label("The menu bar counts down the last minute, with a pre-break countdown before your break starts.", systemImage: "bell.badge")
                Label("Snoozing makes a break longer. Skipping takes a 3 second hold. Build a run of breaks in a row.", systemImage: "flame")
                Label("Look for the eye icon in your menu bar.", systemImage: "bell")
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            LaunchAtLoginToggle()
            Button("Get started", action: start)
                .keyboardShortcut(.defaultAction)
                .controlSize(.large)
        }
        .padding(28)
        .frame(width: 460)
    }
}
