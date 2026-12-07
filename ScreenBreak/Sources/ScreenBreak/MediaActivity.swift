import Foundation
import IOKit.pwr_mgt

/// Detects video playback without any permission. Browsers, QuickTime, Netflix and meeting apps ask macOS to
/// keep the display awake while video plays, and release that request when it stops or is paused.
enum MediaActivity {
    private static let displayAssertions = ["PreventUserIdleDisplaySleep", "NoDisplaySleepAssertion"]

    static func videoPlaying() -> Bool {
        var unmanaged: Unmanaged<CFDictionary>?
        guard IOPMCopyAssertionsStatus(&unmanaged) == kIOReturnSuccess,
              let status = unmanaged?.takeRetainedValue() as? [String: Any] else { return false }
        return displayAssertions.contains { (status[$0] as? Int ?? 0) > 0 }
    }
}
