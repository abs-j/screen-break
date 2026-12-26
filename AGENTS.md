# ScreenBreak — Agent Instructions

## Authoritative Codebase
- Use the ScreenBreak apps in this repository (Mac v1.4, Android v1.7):
  - macOS menu bar app: `Mac/` (bundle ID `local.screenbreak.fresh`, installed at `/Applications/ScreenBreak.app`, opaque dark teal-to-navy radial overlay)
  - Android app: `Android/` (retired: its features moved to Away, `abs-j/away-blocker`; make Android changes there)
  - Tests: `Tests/`
- Keep `/Applications/ScreenBreak.app` as the only ScreenBreak app installed on this Mac (do not keep duplicate builds in other directories).

## Key Requirements
- **Settings via Menu Bar:** The macOS status bar menu (`◷`) must always include **Settings…** (`⌘,`) opening the Settings window cleanly on the active Space.
- **No Waiting for Typing Pause by Default:** `"wait"` defaults to `false` so breaks begin immediately when due unless explicitly enabled in Settings / Quick options.
- **Always Commit & Push:** Commit and push all changes to GitHub (`origin/main`) at the end of every session.

## Android
- `Rest` is the break timer service. `Guard` is the Be present shield service, `Veil` its screen, `Dots` the minute dots on it, `Present` its settings.
- `Gate`, `Puzzle`, `Tally`, `Facts` and `Oauth` hold shield rules, challenges, usage totals, roast context and sign-in checks. Keep them free of Android classes so `test.sh` can run them.
- All preferences share one file, `local`. Check for an existing key before adding one: `wait` is already the typing pause option.
- Roast requests may name only shielded apps, never other installed apps.
- `Chat` signs in to ChatGPT and calls the public Responses API with the owner's plan. Follow developers.openai.com/siwc/token-sharing-open-source. Never use `chatgpt.com/backend-api` or another app's client ID, and never log tokens.
- `build/owner/name.txt` (not in git) prefills the owner's name. Keep personal details out of the repo.
- `./android.sh` builds `build/ScreenBreak.apk`, signed with `build/local.jks` (not in git). Updating an installed copy needs that same key, so in a new worktree copy it from the main checkout's `build/` first.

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
