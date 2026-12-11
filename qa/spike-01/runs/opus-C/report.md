# Task C report (opus-C): Maestro flow "play-song"

## Result

`qa/spike-01/runs/opus-C/play-song.yaml` passes **3 times in a row** (final version, 3 of 3
runs, each about 2 to 2.5 minutes). After each run I checked from outside Maestro: the screen
showed `1 OF 17` / `Back Room` / Mireille Okafor / Two Rooms, and `dumpsys media_session` showed
`state=PAUSED(2)`, `description=Back Room, Mireille Okafor, Two Rooms`.

## How many runs it took

14 `maestro test` invocations in all, over 4 versions of the flow:

| Version | Runs | Outcome |
| --- | --- | --- |
| 1: straight path, pause right after play | 1 | Passed, but see problem 1 and 2: the pass was partly vacuous and the pause landed 15 ms before the song ended |
| 2: shorter settle timeouts on the play/pause taps, log the copied title | 5 + 3 | 5 YAML parse failures (my `: ` inside an unquoted string), then 3 passes, which the log showed were vacuous (empty title) |
| 3: fixed the title copy | 2 | Both failed: Now Playing showed `2 OF 17` and `3 OF 17` |
| 4 (final): Repeat set to One before playing | 3 | 3 passes |

## What was hard

1. **The title copy was silently empty.** `copyTextFrom: { childOf: { checked: true } }`
   copied `""`, because the selected row has children with no text. The last assertion,
   `assertVisible: ${output.firstSong}`, then passed on any screen. I only found it by logging the
   value with `console.log` and reading `~/.maestro/tests/<run>/maestro.log`. Fix: add
   `text: ".+"` to the selector, and an `assertTrue: ${output.firstSong.length > 0}` guard.
2. **The 2-second songs race Maestro.** A `tapOn` on Now Playing took between under 1 s and
   **5.2 s** to return (Maestro waits for the hierarchy to settle, and Now Playing's progress bar
   never does), even with `waitToSettleTimeoutMs: 200` and `retryTapIfNoChange: false`. The
   first song ended and the queue moved on before the pause tap. Timing tweaks only reduced the
   odds. The fix that removes the race: the flow sets **Settings > Repeat** to **One** before it
   opens Music, so song 1 keeps playing until the pause. This adds steps the task didn't list
   (between Sign in and Music); the steps the task asks for are all still there in order.
3. **YAML quoting.** `${console.log('First song: ' + ...)}` fails to parse because of `: `;
   Maestro only reports `Parsing Failed at file:58:40`.
4. **Wheel-only UI.** There's nothing to tap by text in the display, so the flow drives by
   point taps and swipes, and checks after each move that the right row is selected with
   `text: X, childOf: { checked: true }`, so a missed wheel step fails at that step and not later.
5. Each run is slow (about 2 to 2.5 min), mostly Maestro's hierarchy waits on the animated screens.

## Notes

- The flow leaves the app with Repeat = One; `launchApp: clearState: true` resets it on the
  next run.
- No app bugs were seen on this path. The permission prompt appeared the first time Music was
  opened, granting it went straight to the Music menu, and the first song (Back Room) played at
  `1 OF 17`.
- Hardcoded coordinates are for the 1080x2220 emulator from the brief.

## Final flow

```yaml
# From a clean install state: get past Sign in without an account, open Music, grant the
# music permission, open Songs, play the first song and check Now Playing shows it.
#
# The device is driven only by the click wheel. Coordinates are for a 1080x2220 screen:
#   center 540,1720   MENU 540,1450   play/pause 540,2005
#   one wheel step clockwise (one row down): swipe 491,1444 -> 636,1457 in 400 ms
# The selected row is the node with checked=true; its title is a child with text.
appId: com.eduardoflores.rolabox
---
# clearState wipes the app's data; "all: unset" leaves the permission ungranted so the
# real system prompt appears when Music is opened.
- launchApp:
    clearState: true
    permissions:
      all: unset

# Sign in: continue in no-account mode.
- tapOn: "Use offline without an account"

# Main menu, with Music selected on arrival.
- extendedWaitUntil:
    visible:
      text: "Music"
      childOf:
        checked: true
    timeout: 10000
- assertVisible: "Rolabox"

# Set Repeat to One first. The fixture songs are ~2 s long, and Maestro can take several
# seconds to return from a tap while Now Playing animates, so with Repeat Off the queue moves
# on to song 2 or 3 before the flow can pause. Repeat One keeps song 1 playing.
# Main menu: Music, Podcasts, Shuffle Songs, Settings -> three steps down.
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- assertVisible:
    text: "Settings"
    childOf:
      checked: true
- tapOn: { point: "540,1720" }
# Settings: Shuffle, Repeat -> one step down. Center cycles Off -> One -> All.
- assertVisible:
    text: "Shuffle"
    childOf:
      checked: true
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- assertVisible:
    text: "Repeat"
    childOf:
      checked: true
- tapOn: { point: "540,1720" }
- assertVisible: "One"
# MENU back to the main menu, then three steps up to Music.
- tapOn: { point: "540,1450" }
- assertVisible: "Rolabox"
- swipe: { start: "636,1457", end: "491,1444", duration: 400 }
- swipe: { start: "636,1457", end: "491,1444", duration: 400 }
- swipe: { start: "636,1457", end: "491,1444", duration: 400 }
- assertVisible:
    text: "Music"
    childOf:
      checked: true

# Open Music. The system permission prompt appears the first time Music is opened.
- tapOn: { point: "540,1720" }
- extendedWaitUntil:
    visible:
      id: "com.android.permissioncontroller:id/permission_allow_button"
    timeout: 10000
- tapOn:
    id: "com.android.permissioncontroller:id/permission_allow_button"

# The scan starts on its own and the Music menu appears: Artists, Albums, Songs, Genres.
- extendedWaitUntil:
    visible:
      text: "Artists"
      childOf:
        checked: true
    timeout: 10000
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- swipe: { start: "491,1444", end: "636,1457", duration: 400 }
- assertVisible:
    text: "Songs"
    childOf:
      checked: true
- tapOn: { point: "540,1720" }

# Songs list: the first song is selected on arrival. Remember its title. Some children of the
# selected row have empty text, so require at least one character, or the copy is "" and the
# last assertion would pass on any screen.
- assertVisible: "Songs"
- copyTextFrom:
    text: ".+"
    childOf:
      checked: true
- evalScript: ${output.firstSong = maestro.copiedText}
- evalScript: "${console.log('First song = ' + output.firstSong)}"
- assertTrue: ${output.firstSong.length > 0}

# Play it, then pause so the screen holds still for the checks.
- tapOn: { point: "540,1720" }
- assertVisible: "Now Playing"
- tapOn: { point: "540,2005" }

# Now Playing shows the first song, at position 1 of the queue.
- assertVisible: "Now Playing"
- assertVisible: "1 OF \\d+"
- assertVisible: ${output.firstSong}
```
