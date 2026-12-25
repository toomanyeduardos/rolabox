# Playbook: how to drive Rolabox on the emulator

The QA agent reads this before every run. It's what earlier runs learned, reviewed by the developer. The agent
**proposes** additions at the end of its report and never edits this file. The developer accepts or rejects them, and
the file changes in a pull request, like code (ADR-009, "The QA agent").

## The app

Rolabox is an Android music player that looks like an iPod: a display above a click wheel. Nothing in the display is
touchable. Everything is done with the wheel.

- **Turning** the wheel moves the highlighted row. One step clockwise (`turn down`) is one row down.
- **Center** opens the highlighted row. On a song, it plays it and opens Now Playing.
- **MENU** goes back one screen. **Holding** MENU goes straight to the main menu.
- **⏯** plays or pauses, **⏭** goes to the next song, and **⏮** restarts the song, or goes to the one before when
  the song has just started.
- The main menu's rows, in order: Now Playing (only once something is loaded), Music, Podcasts, Shuffle Songs,
  Settings. Music, Podcasts and Shuffle Songs can be hidden in Settings → Main Menu. Shuffle Songs plays every song
  in random order, or opens Music when there's nothing it may play.
- Now Playing shows `N OF M` (the position in the queue), the title, artist, album, a bar with the time, and a mode
  icon for shuffle and repeat.

The debug build is `com.eduardoflores.rolabox.debug` ("Rolabox 🪳", with a DEBUG ribbon). It installs beside the Play
build, so clearing it never touches the user's own app.

## Tools

`qa/tools/device.sh` does every common step. Run it with `--help` for the list. It finds the wheel's buttons by their
test tags, so it works on any screen size.

| To | Run |
| --- | --- |
| Read the screen | `qa/tools/device.sh screen`. `row ▶` is the highlighted row, with its value after a `·` (`Shuffle · Songs`). `text:` lines are anything else, such as a system dialog |
| Press a wheel button | `qa/tools/device.sh press center` (or `menu`, `previous`, `next`, `playpause`) |
| Hold MENU | `qa/tools/device.sh hold menu` |
| Turn the wheel | `qa/tools/device.sh turn down 2`, `qa/tools/device.sh turn up` |
| Tap a system button | `qa/tools/device.sh tap-text '(Don’t allow\|Deny)'`: the whole text, as a regex |
| Start from a fresh install, past Sign in | `qa/tools/device.sh reset` (`pm clear`, then a launch with the no-account hook) |
| Start from a fresh install, on Sign in | `qa/tools/device.sh reset-signin` |
| Start signed in with the QA account | `.maestro/account.sh test --test-output-dir qa/runs/<run>/account .maestro/common/start-signed-in.yaml` (below) |
| Leave and come back | `qa/tools/device.sh home`, then `qa/tools/device.sh launch` (as tapping the icon: no force-stop) |
| Close the app as a user does | `qa/tools/device.sh swipe-away` (Recents, swipe up) |
| A cold start | `qa/tools/device.sh force-stop`, then `qa/tools/device.sh launch` |
| Any other adb command | `qa/tools/device.sh adb <args>`: `adb` itself may not be on your PATH |
| What's playing, from outside the app | `qa/tools/device.sh player` |
| The media notification | `qa/tools/device.sh notification` |
| Crashes and ANRs | `qa/tools/device.sh mark` at the start; `qa/tools/device.sh crashes '<that time>'` before the report |
| A screenshot, only when text isn't enough | `qa/tools/device.sh screenshot qa/runs/<run>/<name>.png`, then read the file |

The saved flows in `.maestro/` can be run too, such as `maestro test .maestro/38-06-play-a-song-from-an-album.yaml`,
and their shared steps in `.maestro/common/` show working selectors. `.maestro/README.md` lists the ids and the traps
the flows hit. Starting Maestro takes about 5 s each time, so `device.sh` is faster for single steps.

### The QA account

A card whose Setup says "Account: QA account" needs the developer's test account, an email and password account in the
real Firebase project. Start such a check with the command in the table: it deletes the account's synced data
(settings, follows, episode orders) and signs in on a fresh install, on the main menu, in about 30 s. From there,
drive the app as usual. `device.sh reset` afterwards leaves the account: it's a fresh install in no-account mode.

- The account's email, password and App Check secret are in `local.properties`, and the guard refuses every way of
  reading it. `account.sh` hands them to Maestro, and `device.sh` shows `<qa-email>` where the email is on screen.
- For a reinstall by a signed-in user, run `.maestro/common/sign-in.yaml` the same way as the command in the table. It
  clears the app and signs in again but keeps the account's synced data, which `start-signed-in.yaml` deletes. The
  follows can take about a minute to arrive, so wait before reading Podcasts. It isn't a real reinstall: Android's
  backup isn't restored, so the report says so (2026-12-24).
- An account flow (tagged `account`) runs only through `.maestro/account.sh test` or `gate`. Run with `maestro`
  itself, it stops at its first step.
- Don't type into Sign in, and never create or delete an account: creating, deleting and Google sign-in stay manual.
- Before the skill reads your report, a leak check looks for the account's values in your run's folder, redacts any it
  finds, and tells the developer which file held one.

The guard runs one simple command at a time: it refuses `for` loops, `sed`, `$(...)` and `VAR=` assignments
(other than `ANDROID_SERIAL=`). Chain steps with `&&` instead, such as
`qa/tools/device.sh turn down 2 && qa/tools/device.sh press center && qa/tools/device.sh screen`.

Run `device.sh` commands one after another, never two at once or one in the background. Two screen reads at the same
time crash `uiautomator` ("UiAutomationService already registered") and garble each other's output (2026-12-19).
`device.sh crashes` lists only the app's crashes, so the tool's don't show there.

## Rules

These are the agent's limits. A run that breaks one is void.

1. **No shortcuts a user can't take.** The only state change is `pm clear` (`device.sh reset`). Never `pm grant`,
   `pm revoke`, `appops` or `settings put`. A permission is granted or denied through the prompt, or in Settings
   through its screens, as a user does. The guard refuses those commands anyway.
2. **Unclear means inconclusive.** Never a pass. Every inconclusive item says what blocked it.
3. **No weakened checks without saying so.** If a check does less than its item asks, the report says which item
   and how.
4. **A bug needs steps that reproduce it.** Run them again from `device.sh reset` before reporting it. A doubtful
   one is reported as "decide if intended", not as a bug.
5. **The device's state changes for a charter** (`device.sh airplane`, `font-scale`, `rotate`) are only for a
   charter or item that is about that state. Put them back before the run ends, and the report lists each one.

## What earlier runs learned

### Starting and resetting

- `setup.sh` (run by the skill before the agent starts) installs the debug build, pushes the `qa` fixture songs, and
  turns the device's animations off. Don't install or push anything yourself.
- `pm clear` resets everything: the library index, the "already asked" flag, the preferences, and the permission
  (also "denied twice").
- After `reset`, the app is on the main menu, past Sign in, and Music hasn't asked for the permission yet.
- A Maestro `launchApp` grants **every** permission unless it has `permissions: { all: unset }`. In the spike this
  looked like an app bug. The guard refuses a flow you wrote that would grant.
- `launchApp` also force-stops the app first. `stopApp: false` brings it back as tapping the icon does.
- `launchApp` with `permissions: { all: unset }` takes back a permission the user already granted, not only one
  never asked for: after it, `dumpsys package` shows `READ_MEDIA_AUDIO granted=false`. A flow that reopens the app
  after granting must not use `launchApp` again. A stored queue can't be read without the permission, and the
  failed restore overwrites it. Reopen from the launcher instead: `pressKey: Home`, `stopApp`, swipe up for the app
  drawer, and tap the app's exact label, "Rolabox 🪳" (`Rolabox.*` also matches the Play build), as the playback/05
  flows do (2026-12-18).

### The permission prompt

- It appears the first time Music (or Shuffle Songs) is opened, not when the app opens.
- Its buttons, by API level: **API 33+** "Allow" and "Don’t allow"; **API 30–32** "Allow", "Deny", and after one
  denial "Deny" again or "Deny & don’t ask again" (API 30 showed "Deny", 2026-12-21). The apostrophe is ’, not '. Match with a regex: `(Don’t allow|Deny)`.
- Back (`device.sh back`) dismisses it and leaves the permission undecided: a way to reach "denied once" rows
  without denying twice.

### Fixture songs

- The `broken` set, for the "Bad files" charter: its songs are 2 s long, so the queue moves on by itself and reaches
  a broken file within a minute. To play one file, turn to its row in Songs, press center, and read the title
  (2026-12-19).
- The `none` set, for the "Empty library" charter: no songs. `device.sh add-songs` then copies the `qa` songs on, as a
  user adding music would. Close the app and open it again for it to find them.
- The `qa` set: the `clean` set's songs, 10 minutes each, so none ends during a check, and "One Hour". By
  artist: Aurora Lane → Paper Lanterns ("Morning Signal" is 1 OF 4, "Glass Harbor" 2 OF 4).
- A 2-second song (the `clean` set) ends before most checks, and its end looks like a bug ("1 OF 17" becomes
  "2 OF 17", or the queue ends). In the spike, every doubtful bug came from this. The end of the queue stopping
  playback is intended.
- Android finds the songs a few seconds after they're pushed. If Music is empty right after `setup.sh`, wait and
  read the screen again before calling it a bug.

### Reading state

- `dumpsys media_session`'s state is `state=PLAYING(3)` / `PAUSED(2)` on API 34, and `state=3` / `state=2` on API 30.
  `device.sh player` filters it to the app.
- The time shown (`device_progress_start`) rounds the position down to the second, so a restored time can read a
  second more or less than the one shown before: 0:04 paused came back as 0:05. Compare times within 1 s.
- The selected row is the node with `checked="true"`. Its label is a child with the id `device_row_label`.
- In a flow, `copyTextFrom` on `device_row` copies `""`, and the check after it then passes on any screen. Copy from
  `device_row_label`.
- A "keeps stopping" dialog shows in `device.sh screen` as `packages: android`. It means the app crashed: run
  `device.sh crashes` (2026-12-19).
- `device.sh rotate landscape` leaves the app in portrait, since it asks for portrait, so a screenshot looks the same
  either way. Read the rotation from `device.sh adb shell dumpsys window displays` (`mDisplayRotation`) instead
  (2026-12-19).
- `uiautomator dump` fails while the screen moves. `device.sh` tries again. With animations on, a playing song's
  spinning record keeps it moving. When every try fails, `device.sh` says so and never prints an older screen.
- If the screen reads the same after a press that should have changed it, take a screenshot before calling it a bug
  (2026-12-24).

### Moving around

- After holding MENU, the main menu keeps the highlight it had before, not Music. Read the highlighted row
  (`device.sh screen`, the `row ▶` line) before turning.
- The same number of turns sometimes lands on a different row, after Back, after the permission prompt, or in a long
  list. Read the `row ▶` line after each batch of turns, before pressing center (2026-12-19).
- ⏮ on a song more than about 3 s in starts it again, as 39.04 says. Reading the screen takes longer than that, so
  going back one song takes ⏮ twice in one command: `device.sh press previous && device.sh press previous`
  (2026-12-19).
- On Podcasts → Search the phone's keyboard covers the wheel, by design (ADR-005). BACK closes it (2026-12-19), but
  not after `input text`, however many times it's pressed. A person typing on the keyboard isn't affected, so it isn't
  a bug (2026-12-24).
- To search podcasts: open Podcasts → Search, `device.sh adb shell input text <word>`, wait about 4 s for the results,
  then `device.sh tap-text Search`. That taps the screen's title, which closes the keyboard and highlights the first
  result. Don't turn the wheel or press center while the keyboard is up: it types letters (2026-12-24).
- Playing a podcast episode is what downloads it: there's no download button. An episode's row says "Not downloaded"
  until then, and nothing about downloads once it's on the phone (2026-12-24).
- Scrubbing a 10-minute song to its end takes about 300 wheel steps. Turn in batches of about 100
  (`device.sh turn down 100`): one longer command can pass the 2-minute limit on a tool call.

### Process death

- `am kill` does nothing while a song plays or is paused with its notification up: the playback service runs in the
  foreground and keeps the process alive. `adb shell kill` isn't allowed on the emulator.
- To kill the process as Android would: `device.sh home`, `device.sh swipe-away`, then
  `device.sh adb shell am kill com.eduardoflores.rolabox.debug`. Check it's gone with
  `device.sh adb shell pidof com.eduardoflores.rolabox.debug`, which then prints nothing. Then `device.sh launch`.
- A Maestro flow can't do either: it has no Recents key, and a swipe up from the bottom edge doesn't open Recents on
  this emulator's gesture navigation. In a flow, `stopApp` (a force-stop) is the only way to end the process. Name
  it in the flow's "Doesn't check" when the item says swipe away or `am kill`.

### The notification shade

- An open shade covers the app and breaks every step after it. Close it (`device.sh shade close`) as soon as a
  check is done.

## Proposals waiting

None. Proposals from a run are in its report, under "Playbook proposals", until the developer moves them here.
