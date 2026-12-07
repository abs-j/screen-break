import AppKit

if CommandLine.arguments.contains("--selftest") { exit(runSelfTest() ? 0 : 1) }

let app = NSApplication.shared
app.setActivationPolicy(.accessory)
let delegate = AppDelegate()
app.delegate = delegate
app.run()
