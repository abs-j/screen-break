# ScreenBreak — Agent Instructions

## Authoritative Codebase
- Use **ScreenBreak v1.4** in this repository:
  - macOS menu bar app: `Mac/` (bundle ID `local.screenbreak.fresh`, installed at `/Applications/ScreenBreak.app`, opaque dark teal-to-navy radial overlay)
  - Android app: `Android/`
  - Tests: `Tests/`
- Keep `/Applications/ScreenBreak.app` as the only ScreenBreak app installed on this Mac (do not keep duplicate builds in other directories).

## Key Requirements
- **Settings via Menu Bar:** The macOS status bar menu (`◷`) must always include **Settings…** (`⌘,`) opening the Settings window cleanly on the active Space.
- **No Waiting for Typing Pause by Default:** `"wait"` defaults to `false` so breaks begin immediately when due unless explicitly enabled in Settings / Quick options.
- **Always Commit & Push:** Commit and push all changes to GitHub (`origin/main`) at the end of every session.

## Validation & Build (macOS)
```bash
./test.sh          # run macOS cycle, timing, preview, and reset tests
./mac.sh           # build build/ScreenBreak.app
```
To update the installed macOS app after building:
```bash
pkill -x ScreenBreak || true
rm -rf /Applications/ScreenBreak.app
cp -R build/ScreenBreak.app /Applications/ScreenBreak.app
open /Applications/ScreenBreak.app
```
