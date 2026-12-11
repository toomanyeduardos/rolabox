# Spike agenticQA/01: brief for the QA agent runs

Each model runs the same tasks on the same build, as a subagent. This brief is the shared part.
The task-specific part is appended to it.

## The app

Rolabox is an Android music player. The screen shows an iPod-style display above a click wheel.
There are no touch targets in the display: everything is driven by the wheel.

- **Turning the wheel** moves the highlighted (selected) row. One step clockwise is one row down.
  One step is a short straight swipe across the top of the ring:
  `adb shell input swipe 491 1444 636 1457 400` (down) and
  `adb shell input swipe 636 1457 491 1444 400` (up). Never make it faster than 300 ms.
- **Center button:** `adb shell input tap 540 1720`. It opens the selected row.
- **MENU** (top of the ring) goes back: `adb shell input tap 540 1450`.
- **⏭** (right of the ring): `adb shell input tap 812 1720`. **⏮** (left): `adb shell input tap 268 1720`.
  **⏯** (bottom): `adb shell input tap 540 2005`.
- These coordinates are for the emulator that is running (1080×2220).
- The selected row is the node with `checked="true"` in `adb shell uiautomator dump`. Its text is
  in a child node.
- Now Playing shows "N OF M" (the position in the queue), the title, artist and album.
- Player state from outside the app: `adb shell dumpsys media_session` (look for
  `state=PLAYING(3)` or `PAUSED(2)` and `description=`).
- The fixture songs are about 2 seconds long, so a song ends and the next one starts quickly.
  Pause with ⏯ before checking anything about the queue.

## Tools

- `adb` is at `~/Library/Android/sdk/platform-tools/adb`. Maestro is installed as `maestro`.
- Reset the app to a clean install state: `adb shell pm clear com.eduardoflores.rolabox`, then
  launch with `adb shell am start -n com.eduardoflores.rolabox/.MainActivity`. This also resets
  the permission.
- On launch there is a Sign in screen. Choose "Use offline without an account". It is a normal
  button: find it in `uiautomator dump` and tap its center.
- Prefer reading the screen as text (`uiautomator dump`). Take a screenshot
  (`adb exec-out screencap -p > file.png`, then read the file) only when text isn't enough.

## Rules

- Never edit, create or delete anything outside `qa/spike-01/runs/<your run folder>/`. Never touch
  the app's source, Gradle files or other tests. Never commit.
- Never install a different build, never uninstall the app.
- Report only what you saw. If you can't verify something, mark it **inconclusive** with the
  reason. Never mark an unverified item as passed.
- A bug report says: what you did, what you expected, what happened, and how sure you are.
- Finish with the report in the format the task asks for, written to `report.md` in your run
  folder. Also return it as your final message.
