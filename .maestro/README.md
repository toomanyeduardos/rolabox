# Maestro flows

Rolabox's saved device tests: Maestro flows, run against the installed debug APK on an emulator, and some of them
against a release build before each production release.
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
appId: ${MAESTRO_APP_ID || 'com.eduardoflores.rolabox.debug'}   # the package under test; release.sh sets the release build's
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
# common/start-no-account.yaml: a fresh install's state, past Sign in, on the main menu. This is its debug branch; on a
# release build, which has no hook, it selects "Use offline without an account" instead.
appId: ${MAESTRO_APP_ID || 'com.eduardoflores.rolabox.debug'}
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
    waitToSettleTimeoutMs: 500          # don't wait for a ticking clock to stop
```

The others:

| Step | What it does |
| --- | --- |
| `open-music` | from a clean state to Music, allowing the permission |
| `play-a-song` | from a clean state to Now Playing, playing "Morning Signal", 1 of 4 of Aurora Lane's Paper Lanterns |
| `highlight` | turns the wheel until the row named `ROW` is highlighted (`runFlow` with `env: { ROW: Settings }`) |
| `center`, `menu`, `hold-menu` | press center, press MENU, hold MENU (straight to the main menu) |
| `open-now-playing` | from anywhere while something is loaded, to Now Playing through the main menu's row |
| `turn-counterclockwise` | one wheel step up a list |
| `reopen-from-launcher` | closes the app and opens it from the launcher, keeping the permission's answer, which `launchApp` would change |
| `close-notification-shade` | swipes the shade closed; a flow that opens it runs this in `onFlowComplete` |

Every press of a wheel button has `waitToSettleTimeoutMs: 500` and `retryTapIfNoChange: false`. Without the first, a
press waits for Now Playing's clock to stop. Without the second, Maestro presses again when it sees no change, which
on the wheel is a second press.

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
With several devices connected, set `ANDROID_SERIAL`. `APK=<path> .maestro/setup.sh` installs that build instead of
building one, such as a build of another branch, and `OPEN_MUSIC=no` stops before opening Music.

The songs are the `qa` set: 10 minutes each, so none ends during a check, even on CI's slow emulator, and "One Hour", which is an hour long. Name
another set to use it, such as `.maestro/setup.sh broken` (or `FIXTURES=broken .maestro/run.sh`) for damaged files, or `clean` for 2 s songs, to test what
happens when a song or the queue ends. `none` leaves the device with no songs, to check an empty library: it stops
before opening Music, and fails on a device that has music of its own. The sets are described in the [README](../README.md#test-audio).

It also turns the device's animations off (the three animation scales in developer options), as UI tests usually
run. While a song plays the header's record spins, so the screen never stands still, and Maestro waits seconds
before every tap for it to. With animations off, the app's reduce-motion path keeps it still. `run.sh` puts a
device's own values back when it ends, unless it started the emulator itself. After `setup.sh` on its own, turn them
back on in developer options.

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
  `unset`). A flow that launches with `clearState` itself, rather than through `common/start-no-account.yaml`, puts the
  launch and the check of its first screen in a `retry`, since CI's emulator sometimes kills that launch.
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

## The 10-run gate

A new or changed flow counts only after it passes 10 runs in a row, run apart from the attempts that wrote it
(ADR-009 rule 15), whether a developer or the QA agent wrote it. A flow that passes while it's being written can still
race the app, as one in the spike did: it passed 4 times as it was written, then failed 3 reruns of 3. `gate.sh` runs
the gate on the device that's connected and set up:

```bash
.maestro/gate.sh .maestro/podcasts-05-podcasts-opens.yaml
```

It stops at the first run that fails, and prints one line per run and a last line, `gate: passed 10 of 10 …` with the
total and the fastest and slowest runs, or `gate: failed at run 7 of 10 …`. A failed run's log, Maestro's output with
its screenshot, and the device's logcat are kept in `build/maestro-gate/<flow>/run-<n>/` (`--out` names another
folder). `--runs n` changes the count, for a quick try; only 10 counts. A flow tagged `permission` passes it on
`Rolabox_API_30` too.

On `Rolabox_API_34`, `podcasts-05` passed 10 of 10 in 3 min 42 s (2026-12-18). A flow that plays a song takes about
12 to 17 minutes (the playback/05 flows, 2026-12-18), and one that steps through several songs, or runs in an
emulator's slow spell, up to about 35.

## Account flows

Flows tagged `account` sign in with the QA account, an email and password account in the real Firebase project kept
for tests. Every other flow goes past Sign in without an account. They run only on your machine, since CI has no
credentials and a placeholder Firebase config.

**Setting up.** Put the account in `local.properties`, which Git ignores, with a fixed App Check debug secret:

```properties
rolabox.qa.email=…
rolabox.qa.password=…
rolabox.qa.appCheckDebugSecret=…   # any UUID, registered in the Firebase console (README, "App Check")
```

Build and set the emulator up as usual (`setup.sh`): the debug build then uses that App Check secret. `setup.sh` also
mutes the two SDK log tags that would write the account to logcat: App Check's debug provider logs the secret, and
Firebase Auth logs the email of every sign-in. `app/google-services.json` must be the real one.

**Running.** Always through `account.sh`, which hands the account to Maestro and checks for leaks afterwards. It doesn't
start an emulator as `run.sh` does: start one and run `setup.sh` first, or it stops and says no device is connected. Nothing
else runs them: `run.sh` with no arguments and every CI job leave out the tag `account`, `gate.sh` refuses an account
flow, and one started any other way stops at its first step, `reset-account.yaml`, which finds no account:

```bash
.maestro/account.sh test .maestro --include-tags account   # every account flow
.maestro/account.sh gate .maestro/<flow>.yaml              # the 10-run gate for one
.maestro/account.sh check qa/runs/<run>                    # only the leak check, on output written elsewhere
```

A flow reads the account as `${MAESTRO_QA_EMAIL}` and `${MAESTRO_QA_PASSWORD}`. Maestro gives a flow every environment
variable whose name starts with `MAESTRO_`, so the values are never on a command line. Type the password with a
`label`, so Maestro prints the label in its place.

**Shared steps.** An account flow starts with both, in this order:

- `common/reset-account.yaml` deletes the account's synced data in Firestore: its preferences, podcast follows,
  episode orders and episode progress. Its script, `account.js`, signs in as the account through Firebase's REST APIs, with an App Check
  token for the fixed secret, and the security rules let an owner delete their own documents, so no admin key is
  needed. A new kind of synced data is added to the script's list, or flows find it left from the run before. It runs
  first, since a signed-in app would sync the old data straight back.
- `common/sign-in.yaml` clears the app, signs in on Sign in, and waits for the main menu.

`common/wait-for-sync.yaml` waits, up to a minute, until a synced preference has the value the app writes, read from
Firestore. A flow that clears the app after changing a setting waits for it first, or the change may not have left the
phone. `common/wait-for-progress.yaml` waits the same way for an episode's position. All three are `account.js`, whose
`ACTION` is `reset`, `wait` or `wait-for-progress`.

| Flow | Checks | Runs in |
| --- | --- | --- |
| `m6-12-setting-back-after-clear` | a setting changed, the app cleared and signed in again: the setting is back | about 1 min 45 s |
| `podcasts-14-listening-back-after-clear` | an episode paused, the app cleared and signed in again: it is in Now Playing, paused at the same place | about 3 min |
| `m1-25-sign-out-returns-to-sign-in` | Sign out returns to Sign in, and the next launch is Sign in too | about 1 min |

When App Check refuses the secret, the reset fails with `HTTP 403, App attestation failed`: the secret isn't
registered for the `.debug` app.

**The leak check.** Maestro records the text a flow types in its own output (`commands.json`, `maestro.log`, and the
screen hierarchy of a failed step), so `account.sh` replaces the email, password and App Check secret there with
`<qa-email>`, `<qa-password>` and `<qa-app-check-secret>`, in place, and in what Maestro prints. The run fails if one of
them is in the device's log, or in what Maestro or `gate.sh` printed, and `check` fails on a file that holds one.
Screenshots aren't read, and one taken on Sign in shows the email. Maestro's driver on the device sometimes logs a
screen element with its text, the typed email among them, so `account.sh` mutes its log tag for the run and puts it back
after. A leak in the device's log is printed with the value redacted, so the line shows which tag wrote it.

## Flows on a release build

R8 minifies only the release build, so a keep rule it lacks breaks Hilt, Room, Firebase or Media3 there and nowhere
else. Before each production release, the flows tagged `release` run on a release build signed with the upload key
(ADR-009, "Flows on a release build"). They replace the release smoke test that was done by hand.

```bash
.maestro/release.sh                                          # build the release APK, run every release flow
.maestro/release.sh gate .maestro/playback-08-shuffle-and-repeat.yaml   # the 10-run gate on the release build
```

- **The build.** `release.sh` runs `assembleRelease` with the four `rolaboxUpload*` properties from
  `~/.gradle/gradle.properties` (ADR-008), and stops if the APK is signed with the debug key. `APK=<path>` runs one
  built before.
- **An emulator only.** It refuses a phone: the Play build there has the release build's id, so a flow would clear
  your data. `setup.sh` uninstalls the release build already on the emulator, which may be signed with another key,
  and the debug build, so the launcher shows one Rolabox.
- **The app id.** Every flow's `appId` is `${MAESTRO_APP_ID || 'com.eduardoflores.rolabox.debug'}`. `release.sh` sets
  `MAESTRO_APP_ID=com.eduardoflores.rolabox`; nothing else does. Maestro passes a flow only the environment variables
  that start with `MAESTRO_`.
- **Past Sign in.** A release build has no test hook, so `common/start-no-account.yaml` selects "Use offline without an
  account" when `MAESTRO_APP_ID` is the release build's. A release flow names no hook itself and isn't an account flow:
  `ci.sh` fails when one does.
- **Joining the tag.** A flow is tagged `release` after it passes the 10-run gate on the release build too
  (`release.sh gate`), and on the debug build as usual.
- **What stays manual** before a release, on the "Release checks" card: installing from Play's closed-testing track,
  sign-in with Google and with a password, a setting syncing to another device, signing out, deleting an account, Online
  Artwork downloading a cover, a test crash reaching Crashlytics deobfuscated, and the pre-launch report.

The release build uses the real Firebase config, so a crash during a run reaches Crashlytics like a user's.

| Flow | What it checks on the release build |
| --- | --- |
| `m1-25-use-offline-without-an-account` | first launch shows Sign in, and "Use offline without an account" reaches the main menu |
| `library-04-deny-then-ask-again` | the music permission, then the scan fills Music |
| `38-06-play-a-song-from-an-album` | browsing to an album and playing a song |
| `37-09-albums-songs-and-genres` | Albums, Songs and Genres open and list the library |
| `39-02-pause-resume-previous-next` | pause, resume, ⏮ and ⏭ |
| `playback-03-background-notification` | playback in the background, and the media notification's controls |
| `playback-08-shuffle-and-repeat` | shuffle and repeat |
| `playback-05-playing-song-restored-after-kill` | the song comes back after the app is killed |
| `podcasts-05-podcasts-opens` | Podcasts opens |

## In CI

[`device-tests.yml`](../.github/workflows/device-tests.yml) runs the flows on an emulator in GitHub Actions, through
`ci.sh`. It isn't part of `./gradlew check`, and it uses no secrets: the debug build, past Sign in with the launch
extra.

| When | Job | Emulator | Flows |
| --- | --- | --- | --- |
| Every pull request | `Flows (smoke)`, which must pass to merge | API 34, Pixel 3a | the smoke suite, then every flow the pull request adds or changes that isn't smoke. A change in `common/` runs every flow |
| Every night at 09:00 UTC, and from the Actions tab (Run workflow) | `Flows (full)` | API 34, Pixel 3a | every flow |
| The same | `Flows (permission)` | API 30, Pixel 5 | the flows tagged `permission`, since the prompt is worded differently there |

No job runs a flow tagged `quarantine` or `account`, and `ci.sh` fails before any flow runs if a flow tagged `account`
is also tagged `smoke` or `permission`, or a flow tagged `release` is also tagged `account` or names a test hook. When a job fails, its `device-tests-<job>` artifact holds Maestro's JUnit
report, each failed flow's screenshot and logs, and the run's logcat.

`ci.sh` takes the same steps on any running emulator, so a CI run can be repeated locally:

```bash
.maestro/ci.sh smoke origin/main   # the smoke suite, and the flows changed since main
.maestro/ci.sh permission          # on Rolabox_API_30
```

**Maestro's version.** CI installs exactly `rolabox.maestroVersion` from `gradle.properties`, and fails if it gets
another. `setup.sh` warns when the one on your machine differs. Updating Maestro is a pull request that changes that
line and passes the smoke suite.

**Tags.** `smoke` puts a flow in every pull request (below). `permission` marks a flow that checks the permission
prompt, which also runs on API 30. `quarantine` takes a flaky flow out of every run (ADR-009, "Flaky tests"). `account`
marks a flow that signs in with the QA account, which runs only on your machine (above). `release` marks a flow that
also runs on a release build, before each production release (above).

## The smoke suite

Every flow tagged `smoke` covers the main path of one user-facing feature (ADR-009, "What makes a flow smoke").
[`qa/coverage.md`](../qa/coverage.md) maps each card to its flows. On `Rolabox_API_34` the suite took about 6 minutes (2026-12-15). In some runs every wheel press waited about 10 s for the screen to settle, and the suite took 9 to 13 minutes. That cleared up without any change, so it is the emulator or the Mac under load, not a flow.

| Flow | Card |
| --- | --- |
| `m1-25-use-offline-without-an-account` | M1 Use offline without an account (taps the real button; the only flow that does) |
| `38-06-play-a-song-from-an-album` | 38.06 song click and the Now Playing row, through 37.09's Music screens |
| `39-02-pause-resume-previous-next` | 39.02 ⏯, with 38.06's ⏭ and 39.04's ⏮ |
| `playback-08-shuffle-and-repeat` | playback/08 Shuffle Songs, and Shuffle and Repeat in Settings |
| `playback-03-background-notification` | playback/03 playing after Home, and the media notification's buttons |
| `39-07-setting-survives-restart` | 39.07 a setting kept across a restart (Main Menu → Podcasts Off) |
| `podcasts-05-podcasts-opens` | podcasts/05 Podcasts with no shows |
| `library-04-deny-then-ask-again` | library/04 denied once, then asked again and allowed |

A card with an M-number has no area number, so its flow uses the milestone and its Trello number, as a bug card does.

## How big a flow is

- One card criterion, or one short user path, per flow. A failure then names what broke.
- About 5 to 25 commands, and under 60 s. A flow that plays a song spends about 40 s getting there from a clean
  install, so those run to about 90 s. The smoke suite stays near 10 minutes.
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
| On CI's emulator, the swipe that opens the notification shade is sometimes lost | pull again in a `repeat` while the notification isn't visible, then assert it (`playback-03`) |
| On CI's emulator, a system app sometimes stops responding after boot, and its "isn't responding" dialog covers the app | `ci.sh` turns Android's error dialogs off (`settings put global hide_error_dialogs 1`) before setup |
| On CI's emulator, a launch with `clearState` is sometimes killed as it starts (removing the old task times out and Android kills the app), and the screen stays empty | every launch with `clearState` and the check of its first screen are in a `retry` (`start-no-account`, `m1-25`) |
| A 2 s fixture song ends before the check | the `qa` set, with songs of 10 minutes (3 minutes ran out once on CI, in `playback-03`) |
| ⏮ restarts the song instead of going back a song | it does that once a song is past its start, which Maestro's own delay is enough for |
| Every tap waits seconds while a song plays (the header's record spins, so the screen never settles) | `setup.sh` turns the device's animations off |
| A tap that changes nothing visible is pressed again | `retryTapIfNoChange: false` on every wheel press |
| Back from Home, the app opens on the main menu, not where it was | `launchApp` force-stops the app first, a cold start; `stopApp: false` brings it back as tapping the icon does |
| ⏮ around 3 s goes back or restarts depending on Maestro's speed | pause first, so the time stands still at a known value |
| `Math.random()` in a script gives the same value in every run (3 runs of 3 on 2026-12-18) | don't use it for anything that should vary between runs |
