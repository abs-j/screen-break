# ScreenBreak — Agent Instructions

## Authoritative Codebase
- Use the Antigravity-maintained **ScreenBreak 2.1.1+** codebase in this repository:
  - macOS menu bar app: `ScreenBreak/` (bundle ID `com.local.screenbreak`, installed at `/Applications/ScreenBreak.app`)
  - Android app: `ScreenBreakAndroid/`
- Do not restore, merge, or install the superseded v1.4 rewrite (`local.screenbreak.fresh`) or keep duplicate `ScreenBreak.app` bundles outside `/Applications/ScreenBreak.app` and `ScreenBreak/build/ScreenBreak.app`.

## Key Requirements
- **Settings via Menu Bar:** The macOS status bar menu must always include an enabled **Settings…** (`⌘,`) item that reliably opens and focuses the `ScreenBreak Settings` window on the active Space.
- **Always Commit & Push:** Commit and push all changes to GitHub (`origin/main`) at the end of every session. Never leave completed work uncommitted.

## Validation & Build (macOS)
```bash
cd ScreenBreak
./test.sh          # run simulated-clock & menu self-tests
./build.sh         # build ScreenBreak/build/ScreenBreak.app
```
To update the installed macOS app after building:
```bash
pkill -x ScreenBreak || true
rm -rf /Applications/ScreenBreak.app
cp -R ScreenBreak/build/ScreenBreak.app /Applications/ScreenBreak.app
open /Applications/ScreenBreak.app
```
