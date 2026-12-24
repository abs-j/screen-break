# Handover

## Objective
Android 1.5 added Be present: a shield over chosen apps with a launch delay, an accountability roast, a challenge and timed windows. 1.6 redesigns its screens.

## Decisions
- The user chose the "Every minute" look in indigo: one dot per minute today. All shield screens share it.
- The user rejected moving buttons and puzzles. Close, Continue and the challenge stay in fixed places.
- Built in ScreenBreak, not the Away launcher. The user plans to remove launch delays from Away. Until then both delays apply to apps opened from Away.
- Roasts go through OpenRouter with an on-device fallback.
- Timed eye, mind and movement breaks are unchanged and still close by themselves.

## Verified (2026-12-24)
- `./test.sh` passes.
- Android 16 emulator: shield, challenges, 30 second banner, time up, stop, XP, daily cap, lockout, restart after an app update, rejected key fallback.
- 1.6 is installed on the user's Galaxy S23. Permissions are granted, and the shield service restarted after the update.

## Not verified
- A successful AI roast, which needs the user's OpenRouter key.
- How the 1.6 screens look on the S23 itself.

## Known issue
- Android defaults the `wait` option to true (`Home.java`, `Rest.java`), while AGENTS.md requires false. This predates 1.5.
- Time spent on the shield counts as time in the app, because Android sees the app as open underneath.

## Next
The user opens a shielded app to check the new look, and taps Test a roast to confirm the AI key works.
