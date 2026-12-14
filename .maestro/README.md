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
appId: com.eduardoflores.rolabox        # the package under test
name: library-04-deny-twice             # shown in reports
tags:
  - smoke                               # only for core paths, by the developer; none means nightly
---
- runFlow: common/start-offline.yaml    # clean state, past Sign in, on the main menu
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
# common/start-offline.yaml: a fresh install's state, past Sign in, on the main menu.
appId: com.eduardoflores.rolabox
---
- launchApp:
    clearState: true                    # the same as a new install
    permissions:
      all: unset                        # without this, launchApp grants every permission
- tapOn: "Use offline without an account"
- assertVisible: "Shuffle Songs"
```

```yaml
# common/turn-clockwise.yaml: one wheel step clockwise (down a list).
# The wheel reads the finger's angle around its center, so a short chord across the ring turns it.
appId: com.eduardoflores.rolabox
---
- swipe:
    start: 45%, 65%
    end: 59%, 66%
    duration: 400
```

Once agenticQA/03 adds test tags, `tapOn: { id: "wheel_center" }` replaces `tapOn: { point: … }`,
and a flow still works when the layout moves.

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

## Running flows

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
| `copyTextFrom` on the highlighted row copies `""`, and the check after it passes on any screen | select the row's child with `text: ".+"` |
| A notification shade left open breaks the next flow | `adb shell cmd statusbar collapse` between flows |
| A 2 s fixture song ends before the check | a long fixture song (agenticQA/03); until then, Repeat One |
