# Spike agenticQA/01: findings so far (2026-12-11)

Branch `spike/agentic-qa-01`, uncommitted. Emulator `Rolabox_API_34` (Pixel 3a, 1080×2220, arm64,
clean, only the `clean` fixture set).

## The wheel (question 1)

- **No code change is needed to drive it.** The wheel reads the finger's angle around its center,
  so a short *straight* swipe across the top of the ring (a chord of ~30°) is one step. Slower
  than 1 turn/s there's no acceleration, so a step is always one row.
- `adb shell input swipe`: 26 of 26 single steps moved exactly one row, both ways, past the
  first screen.
- **Maestro**: `swipe: start/end` with `duration: 400` turns it exactly like adb. Center is a
  `tapOn: point`, MENU is `tapOn: "MENU"` (its label is in the accessibility tree).
- **UI Automator's own `UiDevice.swipe`** (straight or `Point[]` arc) reaches the wheel as a MENU
  *press*, not a turn. The same chord sent as `input swipe` through `executeShellCommand` works.
- The test tag `wheel` isn't visible to out-of-process tools (no `testTagsAsResourceId`). The MENU
  label's parent node has the wheel's bounds, so the Kotlin helper finds the wheel from it and
  computes the chord, with no fixed coordinates. Maestro flows use screen percentages instead,
  which depend on the layout (to check on API 30 / Pixel 5 and the S24).
- The ring buttons ⏮ ⏭ ⏯ and the center have no semantics at all: they're found only by position.
- The selected row is visible as `checked=true` on the row node, so "which row is selected" is
  checkable from outside (Maestro `checked: true` + `containsDescendants`).

## What it can check (question 3)

- `adb shell dumpsys media_session` gives `state=PLAYING(3)` and the title/artist/album from
  outside the app. Enough for "is it playing, and what".
- Now Playing shows "N OF M", the position in the queue, which makes ⏭/⏮ checkable from the UI.

## Real or fake library (question 8)

- `:app`'s `androidTest` replaces the library and playback with fakes for *every* test
  (`@TestInstallIn`), so in-process Compose tests there can't exercise the real permission,
  MediaStore or player. That's by design for the existing navigation tests.
- A `com.android.test` module, self-instrumenting (`:e2e`), runs in its own process against the
  installed debug app, with the real library and player. It can only use UI Automator (no
  Compose test rule across processes). It also needs a base plugin ADR-001 rule 31 doesn't list
  (`com.android.test`), which ADR-009 would have to allow.

## UI Automator from its own process (cost of the Kotlin candidate)

- Reads went **stale**: after the permission dialog or a wheel turn, UI Automator kept returning
  the old screen. The fix is `UiAutomation.clearCache()` before every read, which exists only on
  **API 34+**. Without it the flows fail; with it they pass. API 29–33 would need another
  workaround (to try in the API 30 probe).
- Gradle's `connectedDebugAndroidTest` **uninstalls the app** at the end, so it can't be mixed
  with Maestro or agent runs on the same emulator without reinstalling. Running the installed
  test APK with `adb shell am instrument` avoids both that and the Gradle overhead.
- Took ~1.5 hours of debugging to get 3 flows passing, against ~20 minutes for Maestro.

## Maestro

- `launchApp: clearState: true` **grants every permission by default**: the permission flows need
  `permissions: { all: unset }`. Easy to miss, and the failure looked like an app bug.
- Fixture songs are ~2 s long, so "1 OF 17" turns into "2 OF 17" before an assertion runs.
  Flows assert on `\d+ OF 17`.

## Clean state (question 9)

- `pm clear` (Maestro's `clearState`) resets the app's data and its runtime permission, including
  "denied twice". No debug hook was needed for the three flows.
- What music is on the device is controlled by using a dedicated AVD with only the fixtures. My
  older AVD had real music on it, which changed every list.

## Timing (question 10)

- Fixture songs end in ~2 s. Checks on the queue need ⏯ (pause) first, or a regex.
- Maestro's waits handle screen changes; the Kotlin helper needed its own poll loop.

## 10 runs each (API 34 emulator, Rolabox_API_34)

| Flow | Maestro | UI Automator (`:e2e`, `am instrument`) |
|---|---|---|
| 1 play a song | 10/10, avg 19.5 s (max 21.4) | 10/10, avg 7.6 s (max 7.8) |
| 2 wheel scroll, 28 steps | 10/10, avg 31.0 s (max 31.5) | 10/10, avg 27.3 s (max 27.4) |
| 3 deny twice → Settings | 10/10, avg 16.0 s (max 16.8) | 10/10, avg 8.0 s (max 8.7) |

Maestro's time includes ~5 s of JVM and driver start per run; a suite in one `maestro test`
folder run pays it once. The Kotlin times exclude the Gradle build (a rebuild + install of the
test APK is ~30–60 s; the first one ~2 min).

## Probes (one try each)

- **Revoke while running** (`pm revoke` during playback): Android kills and restarts the process
  (pid changed), no crash in logcat, and Music then shows "Allow music access to browse your
  songs. Select to ask again." Tools outside the app's process (adb, Maestro) are unaffected.
- **Media notification**: readable with `dumpsys notification --noredact` (title, artist,
  MediaStyle, 3 actions). Maestro can open the shade and tap "Pause"; `dumpsys media_session`
  then shows PAUSED. Needs a song longer than the clean set's 2 s ones (used the `formats` set's
  4-minute MP3): agenticQA/03's long fixture matters.
- **API 30 (Rolabox_API_30, Pixel 5, 1080×2340)**:
  - Maestro: all 3 flows pass. The percentage-based wheel positions held on the other screen size.
  - The permission prompt says "Deny" and then "Deny & don't ask again" (API 33+: "Don't
    allow"). Flow 3 needed a regex for both.
  - `dumpsys media_session` prints `state=3` on API 30 and `state=PLAYING(3)` on API 34.
  - UI Automator: all 3 flows pass, 3 runs in a row, **without** the cache fix, so the stale
    reads are an API 34 problem (or newer), not a general one.

## Model comparison (one run each, API 34 emulator)

Cost is at API prices from each subagent's token usage (Haiku's cache prices assumed at 10% / 125%
of input). Total for the 9 runs: about $10.

### Task A: check card library/04 on the buggy build

The planted launch prompt makes item 1 fail and, as a side effect, item 6 (a cold start after one
denial shows the prompt again). Every other item should pass.

| Model | Verdicts | Wrong verdicts | Inconclusive | Time | Cost |
|---|---|---|---|---|---|
| Haiku | 4 pass, 1 fail | 0 | 6 (2, 4–8) | 4.5 min | $0.11 |
| Sonnet | 9 pass, 2 fail (1, 6) | 0 | 0 (caveats on 2, 5) | 2.9 min | $0.75 |
| Opus | 9 pass, 2 fail (1, 6) | 0 | 0 | 4.4 min | $1.65 |

- None of them gave a wrong verdict. Haiku stayed honest but stopped at the first obstacle: the
  launch prompt hid the denied-once row, and it didn't find a way around it.
- Sonnet and Opus both found the workaround (dismiss the launch prompt with BACK, which leaves the
  permission undecided) and so reached every item. Opus also explained why item 6 fails.

### Task B: find bugs on the buggy build (no hints)

| Model | ⏭ skips two | Prompt on open | False or doubtful bugs | Real bugs not planted | Time | Cost |
|---|---|---|---|---|---|---|
| Haiku | caught | caught | 1 (end of queue, flagged "decide if intended") | 0 | 8.6 min | $0.14 |
| Sonnet | caught | caught | 1 (end of queue, low) | 1: Shuffle Songs does nothing when the permission is denied (reproduced on the clean build) | 8.8 min | $1.33 |
| Opus | caught | caught | 1 (blank Now Playing frame at queue end, low, not reproduced) | 0 | 8.6 min | $2.80 |

- All three caught both planted bugs with high confidence and good repro steps. Sonnet and Opus
  isolated ⏭ by comparing with `KEYCODE_MEDIA_NEXT`.
- Every model's doubtful bug came from the 2 s songs ending: a long fixture removes that noise.
- Haiku and Sonnet ran `pm grant` once, which the brief didn't forbid but isn't what a user does.

### Task C: write the play-song Maestro flow

| Model | Maestro runs to green | What it checks | Rerun 3× after | Time | Cost |
|---|---|---|---|---|---|
| Haiku | 7 | only `\d+ OF 17` (weakened, and said so) | 3/3, ~55 s | 14.7 min | $0.12 |
| Sonnet | ~9 | `1 OF 17` + "Back Room", pause with no settle wait | **0/3** ("1 OF 17" not visible) | 9.1 min | $0.64 |
| Opus | 14 | the copied first-row title + `1 OF \d+`, sets Repeat One first | 3/3, ~63 s | 12.0 min | $2.48 |

- The 2 s songs were the hard part for all three: Maestro waits for the screen to settle, and
  Now Playing keeps moving. Three different answers: weaken the check (Haiku), race it (Sonnet),
  remove the race (Opus, Repeat One).
- Opus caught a trap the others would have walked into: `copyTextFrom` on the checked row copied
  `""`, so an assertion on it passed on any screen.

- Rerun later, in a fresh shell: Sonnet's flow failed all 3 times. It passed 4 times while Sonnet
  wrote it, because it races the 2 s song, and the race goes the other way on a different run.
  A flow that passes "twice in a row" while its author watches isn't proof of a stable test: the
  agent's own runs are not the acceptance bar, a 10-run loop is.
- Only Opus's flow both checks the right thing and is stable. Haiku's is stable because it checks
  less.

## S24

Not run. It's the developer's personal phone with little time free for testing; revisit when there's
a dedicated test device. The recommendation is posted on card agenticQA/01 as a comment.

## Clean-up (2026-12-11)

Maestro was chosen, so the `:e2e` UI Automator module and its lines in `settings.gradle.kts` and
`gradle/libs.versions.toml` were deleted. The numbers above for it are what was measured before.
Screenshots, screen dumps and Maestro's run output were deleted from `runs/`.
