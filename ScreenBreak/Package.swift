// swift-tools-version:5.9
import PackageDescription
let package = Package(
    name: "ScreenBreak",
    platforms: [.macOS(.v13)],
    targets: [.executableTarget(name: "ScreenBreak", path: "Sources/ScreenBreak")]
)
