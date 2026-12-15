# Maestro flows

Rolabox's saved device tests: Maestro flows, run against the installed debug APK on an emulator.
The decisions behind them, and the rules they follow, are in
[ADR-009](../docs/adr/009-testing-on-the-device-and-the-qa-agent.md). This guide shows how to write
one. The examples are adapted from the flows of spike agenticQA/01.

## Where flows fit

Which kind of test owns which check (unit, screenshot, instrumented or Maestro) is decided in
ADR-009's "Which kind of test owns what". In short: a flow checks only a user's path through the
real app and the real Android, such as the permission prompt, the library scan, playback or the
media notification. "Track 3 shows `3 OF 17`" is a unit test of the formatting. "Playing a song
opens Now Playing" is a flow.

## The file

A flow has a config section, a `---` line, then a list of commands, run top to bottom. A command that fails stops the flow.

```yaml
# library/04: deny the permission twice → the Music row says to use Settings, and opens them.
# Checks: Acceptance criteria 2 and 3. Doesn't check: the Settings screen's own contents.
appId: com.eduardoflores.rolabox.debug  # the package under test
name: library-04-deny-twice             # shown in reports
tags:
  - smoke                               # a feature's main path, tagged by the developer; none means nightly
---
- runFlow: common/start-no-account.yaml # clean state, past Sign in, on the main menu
- runFlow: common/center.yaml           # open Music
- tapOn: "(Don’t allow|Deny|Deny & don’t ask again)"   # a regex: API 33+ | API 30–32
- assertVisible: "Allow music access to browse your songs. Select to ask again."
- runFlow: common/center.yaml
- tapOn: "(Don’t allow|Deny|Deny & don’t ask again)"
- assertVisible: "Allow music access in Settings. Select to open Settings."
- runFlow: common/center.yaml
- assertVisible: "App info"
```

The shared steps it uses:

```yaml
# common/start-no-account.yaml: a fresh install's state, past Sign in, on the main menu.
appId: com.eduardoflores.rolabox.debug
---
- launchApp:
    clearState: true                    # the same as a new install
    permissions:
      all: unset                        # without this, launchApp grants every permission
    arguments:
      rolabox_testhook_no_account: true # a hook that only debug builds have
- assertVisible:
    id: "device_row_label"
    text: "Shuffle Songs"
```

```yaml
# common/turn-clockwise.yaml: one wheel step clockwise (down a list).
# The wheel reads the finger's angle around its center, so a short chord across the ring turns it.
appId: com.eduardoflores.rolabox.debug
---
- swipe:
    start: 45%, 65%
    end: 59%, 66%
    duration: 400
```

The others are `open-music` (from a clean state to Music, allowing the permission), `center`, `menu` and
`turn-counterclockwise`.

## Running flows from start to finish

`run.sh` does the whole run. It needs Maestro.

```bash
.maestro/run.sh                                                   # every flow
.maestro/run.sh --include-tags smoke                              # the smoke suite
.maestro/run.sh .maestro/bug-185-shuffle-without-permission.yaml  # one flow
```

1. It uses the emulator named by `AVD`, such as `AVD=Rolabox_API_30`, and starts it if it isn't running. Without
   `AVD`, it uses the one emulator that's running, or else starts `Rolabox_API_34`. `HEADLESS=1` starts it without a
   window.
2. It runs `setup.sh` (below).
3. It runs the flows. Its arguments go to `maestro test`.
4. It shuts down the emulator it started, whether the flows passed or failed, or the run was stopped with Ctrl-C.
   An emulator that was already running is used and left running.

The emulator it starts saves nothing to its quick-boot snapshot, so each run starts from the same snapshot and
writes no new one to disk.

## Setting up an emulator

`setup.sh` takes a running emulator to Music with fixture songs, with no taps by hand.

```bash
.maestro/setup.sh
```

It installs the debug build, replaces the fixture songs, waits until Android has read them, and runs
`common/open-music.yaml`. It works on a phone too: flows clear the debug build's data, and the debug build has its
own id, `com.eduardoflores.rolabox.debug`, so the Play build's data is never touched. The fixture songs go in the
phone's `Music/RolaboxFixtures`, though, which the Play build lists too until the next `setup.sh` replaces them.
With several devices connected, set `ANDROID_SERIAL`.

The songs are the `qa` set: 3 minutes each, so none ends during a check, and "One Hour", which is an hour long. Name
another set to use it, such as `.maestro/setup.sh broken` (or `FIXTURES=broken .maestro/run.sh`) for damaged files, or `clean` for 2 s songs, to test what
happens when a song or the queue ends. The sets are described in the [README](../README.md#test-audio).

To go past Sign in by hand, from a cleared app:

```bash
adb shell am start -n com.eduardoflores.rolabox.debug/com.eduardoflores.rolabox.MainActivity --ez rolabox_testhook_no_account true
```

## The ids

| Part | Ids |
| --- | --- |
| Wheel | `wheel_center`, `wheel_menu`, `wheel_previous`, `wheel_next`, `wheel_play_pause` |
| Display | `device_display`, `device_title` (the header), `device_message`, `device_notice`, `device_cover_art` |
| Lists | `device_row` (the highlighted one is `checked: true`), `device_row_label` (its text) |
| Bar | `device_progress_bar`, `device_progress_start`, `device_progress_end` |
| Now Playing | `now_playing_position`, `now_playing_mode`, `now_playing_title`, `now_playing_artist`, `now_playing_album` |

The highlighted row's label is `id: "device_row_label"` with `childOf: { id: "device_row", checked: true }`. The
Sign in screens have ids too, such as `sign_in_offline`.

## The keywords used most

- **Config:** `appId`, `name`, `tags`, and the hooks `onFlowStart` and `onFlowComplete`.
- **Starting:** `launchApp` with `clearState` and `permissions` (each permission `grant`, `deny` or
  `unset`).
- **Acting:** `tapOn`, `swipe`, `scrollUntilVisible`, `inputText`, `pressKey`, `back`.
- **Checking:** `assertVisible`, `assertNotVisible`, and `extendedWaitUntil` for a state that takes
  a while, such as the first scan.
- **Reusing:** `runFlow` (a file, or `when:` to run only if something is visible), `repeat`,
  `runScript` (JavaScript, for small logic), and `copyTextFrom` to keep a value for later.
- **Debugging:** `takeScreenshot`.
- **Selectors:**
  - Text is a regular expression that must match the whole text, so `"Deny"` doesn't match
    `"Deny & don’t ask again"`, and `".*Deny.*"` matches both.
  - `id` is a test tag.
  - `point` is a position, in percentages.
  - `index` picks one of several matches.
  - `checked: true` is the highlighted row.
  - `childOf` narrows the search to inside another element.

## Running flows on an emulator that's already set up

```bash
maestro test .maestro --include-tags smoke      # the smoke suite (a PR also runs the flows it changes)
maestro test .maestro --exclude-tags quarantine # the nightly suite
maestro test .maestro/library-04-deny-twice.yaml
```

`maestro test <dir>` runs the flows at the top of the folder only, so `common/` isn't run on its
own. `.maestro/config.yaml` can set which flows run and which tags are included. Maestro Studio, a
separate desktop app, shows the screen's tree for writing selectors.

## How big a flow is

- One card criterion, or one short user path, per flow. A failure then names what broke.
- About 5 to 25 commands, and under 60 s. The smoke suite stays near 10 minutes.
- Steps used by more than one flow go in `common/`.
- Each flow starts from a clean state, and depends on no other flow or on the order flows run in.
- Waits are assertions (`assertVisible`, `extendedWaitUntil`), never fixed sleeps.

## Traps the spike found

| Trap | Fix |
| --- | --- |
| `launchApp` grants every permission | `permissions: { all: unset }` in every permission flow |
| The prompt's buttons differ by API level | a regex matching both: `"(Don’t allow\|Deny)"` |
| `dumpsys media_session` prints the state differently by API level | match `state=3` and `PLAYING(3)` |
| `copyTextFrom` on the highlighted row copies `""`, and the check after it passes on any screen | copy from `device_row_label`, not from `device_row` |
| A notification shade left open breaks the next flow | `adb shell cmd statusbar collapse` between flows |
| A 2 s fixture song ends before the check | the `qa` set, with songs of 3 minutes |
| ⏮ restarts the song instead of going back a song | it does that once a song is past its start, which Maestro's own delay is enough for |
