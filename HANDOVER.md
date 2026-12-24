# Handover

## Objective
Android 1.5 adds Be present: a shield over chosen apps with a launch delay, an accountability roast, a challenge at a random spot, and timed windows.

## Decisions
- Built in ScreenBreak, not the Away launcher. The user plans to remove launch delays from Away. Until then both delays apply to apps opened from Away.
- Roasts go through OpenRouter with an on-device fallback.
- Timed eye, mind and movement breaks are unchanged and still close by themselves.

## Verified (2026-12-24)
- `./test.sh` passes.
- Android 16 emulator: shield, challenges, 30 second banner, time up, stop, XP, daily cap, lockout, restart after an app update, rejected key fallback.
- Installed over 1.4 on the user's Galaxy S23. It opens without crashing.

## Not verified
- A successful AI roast, which needs the user's OpenRouter key.
- The shield on the S23 itself, which needs the user to allow usage access.

## Known issue
- Android defaults the `wait` option to true (`Home.java`, `Rest.java`), while AGENTS.md requires false. This predates 1.5.

## Next
The user allows usage access, turns the shield on, saves a key and taps Test a roast.
