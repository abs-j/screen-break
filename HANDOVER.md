# Handover

## Objective
Android 1.7: roasts that are personal, time aware and different each time, written by the user's own ChatGPT plan. Builds on the Be present shield from 1.5 and its 1.6 redesign.

## Decisions
- Roasts use OpenAI's official Sign in with ChatGPT for locally run apps, with a loopback callback on the phone. OpenRouter stays as an alternative, then on-device backup lines.
- The newest Sol model is the default. In a side by side sample it wrote sharper roasts than Luna.
- Each roast gets the name, goals, exact time, today and the last seven full days, one of 12 rotating angles, and the last 12 roasts to avoid.
- The user chose the "Every minute" look in indigo and rejected moving buttons and puzzles.
- The user asked for no emulator testing. Test on the phone.
- On 26 December 2026 the user reversed this: Away owns launch delays, and all of ScreenBreak's Android features were merged into Away 1.1.0 (`abs-j/away-blocker`, branch `claude/merge-screenbreak`). Make Android changes there. The Mac app stays here.

## Verified (2026-12-25)
- `./test.sh` passes, including PKCE, ID token signature and the loopback callback.
- `./android.sh` builds and verifies 1.7.
- The roast prompt gives varied, accurate lines from sample numbers, run through Codex on the Mac.
- 1.7 is installed on the user's Galaxy S23. Permissions are kept, the shield service restarted, and there were no crashes.

## Not verified
- How the new Be present settings look on the phone. It was locked at install time.
- The ChatGPT sign-in, model list and a live roast on the phone. The user must complete the sign-in.

## Known issues
- Android defaults the `wait` option to true (`Home.java`, `Rest.java`), while AGENTS.md requires false. This predates 1.5.
- Time spent on the shield counts as time in the app, because Android sees the app as open underneath.
- Sign in with ChatGPT is a preview, so OpenAI may change it.

## Next
If `adb devices` is empty while the phone is plugged in, run `adb kill-server`. The user opens Be present and taps Continue with ChatGPT and Test a roast.
