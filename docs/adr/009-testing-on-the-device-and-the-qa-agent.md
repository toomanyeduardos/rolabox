# ADR-009: Testing on the device and the QA agent

- **Status:** Accepted
- **Date:** 2026-12-11
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-14:** agenticQA/03 built the tags, the hook and the release check. A screen's own fields are
  tagged in its module, not in the design system (rule 7). `pm clear` is the state reset, so the launch extra that
  goes past Sign in is the only hook. Rule 9 is now enforced, and rule 19 is a convention.
- **Revised 2026-12-15:** Smoke now holds the main path of every user-facing feature, not only the paths without
  which the app is unusable. Rolabox has one developer and no QA team, so the suite that runs on every pull request
  is in practice the one that gets run, and a narrow smoke suite would leave most features checked only nightly.
  Rule 23 is removed and replaced by rule 25 (agenticQA/05).
- **Revised 2026-12-15:** The debug build's id is `com.eduardoflores.rolabox.debug`, so it installs beside the Play
  build and flows never clear the Play build's data. The example flow's `appId` is updated; no rule changes
  (agenticQA/11).
- **Revised 2026-12-16:** agenticQA/06 built the CI: `device-tests.yml` runs `.maestro/ci.sh` on an emulator. CI
  installs Maestro from `rolabox.maestroVersion`, so rule 2 is now enforced. Rules 5 and 24 are now conventions, since
  the workflow is what they describe and merging is blocked by a required check in the repository's settings. The
  permission flows that run on API 30 are the ones tagged `permission` (rule 27), and the device tests use no secret
  (rule 26).
- **Revised 2026-12-18:** agenticQA/07a built the QA agent. It is three skills, not one: `rolabox-qa` checks cards,
  `rolabox-qa-explore` explores, and `rolabox-qa-criteria` drafts the criteria that older cards lack, so more than the
  back-filled cards can be checked. A guard hook refuses the agent's writes outside `qa/runs/` and its shortcuts on
  the device, and CI tests the guard, so rule 10 is now enforced. CI also fails when `qa/runs/` holds a tracked file
  or isn't ignored, so rule 14 is now enforced. The skill's own session, not the agent, writes `findings.md`,
  `explore-log.md` and Trello, and files a bug only when the developer says yes. Each bug carries a severity, S1 to
  S4, defined in `qa/severity.md`.
- **Revised 2026-12-18:** agenticQA/07b lets the QA agent turn the items a check passed into saved flows. A second
  subagent, `rolabox-qa-flows`, drafts them in its run's folder, behind the same guard, and the skill's session copies
  a flow into `.maestro/` only after it passes the 10-run gate and the developer chooses to save it. A flow that failed
  the gate is then never in `.maestro/`, and the agents still write nothing outside `qa/runs/`, so rule 10 now says
  that. Before the gate, a draft must fail once with its main assertion changed: the spike's flows passed on screens
  they didn't check. `.maestro/gate.sh` runs the gate, for agents' flows and developers' alike. Opus writes a flow only
  when the developer chooses it, after two failed attempts. Rules 28 and 29 are new.
- **Revised 2026-12-20:** agenticQA/10 adds flows that sign in, with a QA account: sync, sign-out and the other paths
  that no-account mode can't reach were checked only by hand. They run only on the developer's machine, through
  `.maestro/account.sh`, never in CI, so CI's device tests still use no secret. Rule 26 now says so: it is about the
  flows CI runs. The account's credentials are only in the git-ignored `local.properties`. The QA agent may use the
  account, but only through scripts that read the credentials for it, and its guard refuses every way of reading
  them. Rules 30 to 33 are new (below, "Flows with the QA account").
- **Revised 2026-12-20:** agenticQA/09 replaces the release smoke test that launch/15 did by hand with flows run on a
  release build. Every flow ran only on the debug build, and R8 can break Hilt, Room, Firebase or Media3 only in a
  minified build, so the checks that matter most before production were the ones nobody automated. Flows tagged
  `release` run before each production release on a release build signed with the upload key, on the developer's
  machine and an emulator. They get past Sign in the way a user does, since a release build has no test hook. Every
  flow now takes its app id from `MAESTRO_APP_ID`. Rules 34 to 37 are new (below, "Flows on a release build").

## Context

Only the developer tests Rolabox. Unit tests (ADR-001, ADR-002) and screenshot tests (ADR-004) run
on the JVM with fakes and call screens directly. They can't reach Android's own UI (the permission
prompt, system settings, the media notification), the real library scan, or playback across a
restart. Those flows are checked by hand, on manual test cards (library/04, playback/03,
launch/15), on one phone.

The agentic QA epic (agenticQA/00) adds two things:

- An AI agent that runs the app on an emulator, checks finished cards against their acceptance
  criteria, explores for new bugs, and files them.
- Saved tests that replay in CI with no AI.

Spike agenticQA/01 (December 2026) tried both on the emulator, and measured:

- **The tools.** Maestro and Compose + UI Automator (in a `com.android.test` module) each ran the
  same 3 flows 30 of 30 times, on API 34 and API 30.
  - Maestro took about 20 minutes to write them and needs no build between tries.
  - UI Automator ran faster, but took about 1.5 hours to write, needed a Gradle build and install
    for every try, and read stale screens on API 34 unless its cache was cleared before every read.
- **The wheel.** It can be tested as it is. A straight swipe across the top of the ring turns it
  one step, and its buttons and center are point taps. No accessibility actions or key handling are
  needed.
- **The models.** Haiku, Sonnet and Opus each checked a card, explored with two planted bugs, and
  wrote a test.
  - Sonnet matched Opus on every verdict at about half the cost, and found a real bug.
  - Haiku left most items inconclusive and weakened its test.
  - Only Opus wrote a test that held up when rerun. Sonnet's passed 4 times while it was writing
    it, then failed 3 of 3 reruns.
- **How agents fail.** Two of three agents ran `pm grant` to get past a state a user can't skip.
  Agents weaken a check rather than fail it, and an agent's "it passed" isn't proof.
- **Flakiness.** The 2 s fixture songs caused the one flaky test and every doubtful bug report.

No ADR owns device tests or the QA agent. ADR-004 owns only screenshot tests, so this is a new area
(ADR-000, "When to write what", step 4).

## Decision

### The tool: Maestro, with adb for checks

We will write saved device tests as **Maestro** flows: YAML files run by the Maestro CLI against
the installed debug APK. The agent drives the app with Maestro too. It checks what the screen
doesn't show with adb:

- `uiautomator dump`: the screen's tree.
- `dumpsys media_session`: the player's state and current item.
- `dumpsys notification --noredact`: the media notification.
- logcat: crashes and ANRs.

There is no `com.android.test` module, so ADR-001 rule 31's three base plugins are unchanged.

Maestro is installed outside Gradle, so its version isn't in `gradle/libs.versions.toml`. It is
the `rolabox.maestroVersion` property in `gradle.properties`. CI installs exactly that version, by
setting `MAESTRO_VERSION` for Maestro's install script, and a developer installs the same one
locally. Updating Maestro is a pull request that changes the property and passes the smoke suite.

### Which kind of test owns what

Rolabox has four kinds of test. Each check goes to the cheapest one that can see what it checks, so
a Maestro flow only checks what none of the others can.

| | Unit tests | Screenshot tests | Instrumented tests | Maestro flows |
| --- | --- | --- | --- | --- |
| Rules in | ADR-001, ADR-002 | ADR-004 | ADR-001 | this ADR |
| Where | each module's `src/test` | each module's `src/test` (`PreviewSnapshotTest`) | `src/androidTest` | `.maestro/` |
| Runs on | the JVM | the JVM (Paparazzi) | a device, inside the app's process | a device, outside the app |
| The app | one class, with fakes | one preview | the real code, with fakes bound by `@TestInstallIn` | the real debug APK, with nothing faked |
| Run by | `check`, CI on every PR | `check`, CI on every PR | the developer, before a release | CI on every PR (smoke) and nightly |
| Takes | milliseconds | seconds | seconds per test | 15 to 60 s per flow |

What each one owns:

- **Unit tests own logic.**
  - ViewModels' states, repositories, use cases and mappers.
  - Errors turned into types.
  - What a wheel event does on a screen.
  - Text formatting, such as `3 OF 17`.
- **Screenshot tests own how things look.**
  - Every preview, in light, dark and at font scale 1.5 (ADR-004).
  - They check pixels, never behaviour.
- **Instrumented tests own wiring inside the app that needs Android but not the real data.**
  - The assembled Hilt graph (`AssembledGraphTest`).
  - Navigation between screens, with a fake library (`DeviceNavigationTest`).
  - The playback service (`PlaybackServiceTest`).
  - A screen's touch and keyboard handling (`SignInScreenTest`).
- **Maestro flows own a user's path through the real app and the real Android.**
  - The permission prompt and system settings.
  - The real library scan of real files.
  - Playback as the system reports it.
  - The media notification.
  - A restart or a cleared app.
  - Several screens in a row, as the user moves through them.

A flow never checks again what a lower kind already checks. If a flow fails on logic, the fix comes
with a unit test that would have caught it.

### Where tests live, and their names

- Flows are in `.maestro/` at the root. Steps shared between flows are in `.maestro/common/`, and
  aren't run as tests themselves.
- A flow is named after the card it covers: `<area>-<NN>-<what>.yaml`, such as
  `library-04-deny-twice.yaml`. A bug card with no area number uses its Trello number:
  `bug-185-shuffle-without-permission.yaml`.
- A flow's first comment names the card and the criterion it checks, and anything in that criterion
  it doesn't check.

### Two tiers, neither in `check`

- **Smoke:** flows tagged `smoke`, the main path of each user-facing feature. They run on every pull request, on an API 34
  emulator in GitHub Actions, and a failure blocks the merge. What makes a flow smoke is in "How
  the suite grows".
- **Full suite:** every flow except quarantined ones. It runs nightly on API 34. The permission
  flows, tagged `permission`, also run on API 30, where the prompt's wording is different.
- **Not in `check`.** Nothing that needs a device or an emulator is part of `./gradlew check`, which
  stays a JVM-only build that runs anywhere.
- **No AI in CI.** The QA agent never runs in CI. CI runs only saved flows, which use no AI and
  cost nothing.

### How the suite grows

The suite is built up card by card, and kept. It isn't written once, and it isn't thrown away
after a feature ships.

- **New code is checked by itself first.** While a card is built, the developer or the QA agent
  checks its Acceptance criteria and Should NOT items on the device. A check done by the agent
  costs AI each time it's repeated, so what's worth keeping becomes a saved flow, which then runs
  for free.
- **A user-facing card ships with its flows.** A card that changes what the user sees or does is
  Done when its checkable criteria have flows, in the same pull request or in a follow-up the card
  links to. Otherwise the card says why it has none, for example audio output or a Bluetooth
  headset, which stay manual. A card that changes no behaviour, such as a refactor or a build
  change, needs no flow: the existing suite is its check.
- **`qa/coverage.md` maps each card to its flows,** so a gap is visible.
- **A new flow runs nightly by default.** It joins smoke only when the developer tags it, for the
  reason below.

**What makes a flow smoke.** Smoke answers "does each feature still work?", not only "is the app
broken?". It holds the main path of every user-facing feature, for example:

- launch to the main menu, and the music permission flow;
- browsing the library and playing a song;
- pause, resume, ⏮ and ⏭, shuffle and repeat;
- playback in the background, with the media notification;
- settings kept across a restart;
- opening Podcasts.

Edge cases, variants of a path already in smoke, error paths, and the permission flows on API 30
run nightly.

**Why smoke is broad.** A team with QA can keep smoke to "is the app unusable?", because testers
and a nightly triage catch the rest. Rolabox has one developer. The pull request job is the check
that is actually watched, and a nightly failure may sit for days, so a feature whose main path is
only in nightly is close to untested. Smoke is broad on purpose, and the cost is a slower pull
request job.

The smoke suite stays near 10 minutes. If it grows past that, its flows are made shorter or the
job is split across emulators before a feature's main path is moved to nightly.

### What a pull request runs

A pull request runs two sets of flows, in the smoke job:

- **The smoke suite,** to show nothing core broke.
- **Every flow the pull request adds or changes.** The job finds the changed `.maestro/*.yaml`
  files and runs them too, so new code's flows run in the pull request that brings them, not first
  that night. A change to a file in `.maestro/common/` runs every flow, since any of them may use
  it.

Running a flow in its pull request doesn't replace the 10-run gate: the gate is how the flow got
there.

Everything else runs nightly. That is where a change that breaks an older flow outside smoke shows
up. A nightly failure gets a Backlog card the next day, or falls under the flaky-test rule if it
has no code cause.

There is no selection of "the flows this change affects". Maestro can't tell which flows a code
change touches, and a hand-kept map from modules to flows would go stale. The nightly run covers
that gap. If the full suite grows past about 30 minutes, this is revisited.

### What a flow looks like, and how it runs

A flow is a YAML file. It has a config section, a `---` line, then commands run top to bottom, and
the first command that fails stops it. Text selectors are regular expressions that match the whole
text.

```yaml
# library/04: deny the permission twice → the Music row says to use Settings.
# Checks: Acceptance criteria 2 and 3. Doesn't check: the Settings screen's own contents.
appId: ${MAESTRO_APP_ID || 'com.eduardoflores.rolabox.debug'}   # release.sh sets the release build's
name: library-04-deny-twice
tags:
  - smoke
---
- launchApp:
    clearState: true                    # a fresh install's state
    permissions:
      all: unset                        # otherwise Maestro grants every permission
    arguments:
      rolabox_testhook_no_account: true # past Sign in, in debug builds only
- tapOn:
    id: "wheel_center"                  # a test tag; opens Music
- tapOn: "(Don’t allow|Deny|Deny & don’t ask again)"   # API 33+ | API 30–32
- assertVisible: "Allow music access to browse your songs. Select to ask again."
- tapOn:
    id: "wheel_center"
- tapOn: "(Don’t allow|Deny|Deny & don’t ask again)"
- assertVisible: "Allow music access in Settings. Select to open Settings."
```

Flows run in five ways. Each needs the debug APK installed on a running emulator or device, with
the fixture songs pushed, except the release run, which installs the release APK on an emulator.

| Who | When | How |
| --- | --- | --- |
| The developer | while writing a flow, or on demand | `maestro test .maestro/library-04-deny-twice.yaml`, or `maestro test .maestro --include-tags smoke` |
| CI, smoke job | every pull request, and it blocks the merge | a GitHub Actions job boots an API 34 emulator, installs the debug APK, pushes fixtures, and runs `--include-tags smoke`, then each flow the pull request adds or changes |
| CI, nightly job | every night, and by hand from the Actions tab | the whole suite with `--exclude-tags quarantine` on API 34, then the permission flows on API 30 |
| The developer, on a release build | before each production release | `.maestro/release.sh` builds the release APK, installs it on an emulator and runs the flows tagged `release` (below, "Flows on a release build") |
| The QA agent | on demand, when the developer runs the `rolabox-qa` skill | it runs flows and ad hoc Maestro commands while it checks a card or drafts a flow, and the skill runs the 10-run gate on the flows it drafts |

The full guide is in [`.maestro/README.md`](../../.maestro/README.md). It covers:

- shared steps;
- the keywords and selectors used most;
- how big a flow is;
- the traps the spike found.

### How the device is exposed to tests

Test tags are added to the wheel's buttons and center, the display's rows and Now Playing's fields.
The app's root sets `testTagsAsResourceId`, so Maestro sees each tag as an `id`. A tag is defined with
what it tags: the device's parts in `:common:designsystem` (ADR-005 rule 23), and a screen's own
fields, such as Now Playing's title, in that screen's module. Turning the wheel stays a swipe, in
screen percentages.

No accessibility actions and no D-pad or key handling are added for tests. Making the wheel usable
with TalkBack is an accessibility decision for ADR-004, made for its users, not for tests. ADR-004
and ADR-005 are unchanged.

### Debug-only test hooks

Tests need to start from a known state and get past Sign in without real credentials.

- **State reset needs no hook.** `pm clear`, which is Maestro's `clearState`, clears the library index, the
  "already asked" flag, the preferences and the permission.
- **Past Sign in is the one hook.** A launch with the boolean extra `rolabox_testhook_no_account` makes the choice
  that "Use offline without an account" makes, before the app decides where to start. It is an extra because a flow
  can't run adb, and `clearState` would clear anything set before the launch.

Hooks live only in debug source sets, and each has a string that starts with `rolabox_testhook`. R8
renames classes but keeps that string, so `checkReleaseApkTestHooks` looks for it in the release APK,
and `checkReleaseBundleTestHooks` in the bundle, and fails the build when it's there.

### The QA agent

The agent is three skills in `.claude/skills/`, run locally and on demand, never in CI:

- `rolabox-qa` checks a card, or a sweep of the Done cards whose last check is oldest.
- `rolabox-qa-explore` explores one area of `qa/charters.md`.
- `rolabox-qa-criteria` drafts the checkable sections for cards that lack them. It needs no device, and the
  developer approves each card before it is written.

The two device skills run one subagent, `rolabox-qa` in `.claude/agents/`, with limited tools. After a check,
`rolabox-qa` also offers to save the items that passed as flows, and runs a second subagent, `rolabox-qa-flows`, to
draft them (below). Each skill's own session prepares the device, reads the agents' reports, writes the notes, copies
the flows that pass the gate into `.maestro/`, and does everything on Trello. `qa/README.md` lists the skills and how
a run works.

- **What it may write:** only its run's folder in `qa/runs/`: its report, and the flows it drafts. It never edits
  the app's or any module's sources or build files, `.maestro/`, or the notes in `qa/`. It files bugs and never fixes
  them. A guard hook, `.claude/hooks/rolabox-qa-guard.py`, runs before each of the subagents' tool calls. It refuses
  every write outside `qa/runs/`, commands off its list and the shortcuts below, and `rolabox-qa-guard-test.sh` tests
  it in CI.
- **What it may change on the device:** only `pm clear`, the same reset a user gets from "Clear
  storage". It never uses `pm grant`, `pm revoke` or settings changes to get past a state, unless
  the item it checks is about that state.
- **Honest verdicts.** Each item is pass, fail or inconclusive.
  - An item that isn't clear is inconclusive, never a pass, and says what blocked it.
  - A check weaker than its item is named in the report, with how it's weaker.
  - A bug is filed only with steps the agent has run again. A doubtful one is filed as "decide if
    intended".
- **Its notes are in the repo, and reviewed.**
  - `qa/playbook.md` says how to drive this app. The agent reads it before every run. It proposes
    additions in its report and never writes them itself; the developer accepts them in a pull
    request, like code. Agents learn wrong lessons, such as `pm grant` as a shortcut, and saved
    automatically those would become rules.
  - `qa/findings.md`, `qa/explore-log.md`, `qa/charters.md` and `qa/coverage.md` are committed.
  - Run reports go in `qa/runs/`, which is gitignored: the result lands on the Trello card and in
    `findings.md`. Screenshots and Maestro output are never committed.
  - The agent doesn't use Claude's own memory, which is per machine and reviewed by nobody.

### What the agent checks, and where bugs go

The agent checks a card's **Acceptance criteria** and **Should NOT** sections, written to the card
template from agenticQA/04. That template also has **Setup** and **Stays manual** sections. The
agent comments its result on the card and sets the card's QA label: ✅ QA verified, ❌ QA failed, or ❓ QA
inconclusive when nothing failed but an item couldn't be settled. A bug it finds is shown to the developer first,
since an agent's bug may be intended behaviour. The ones the developer approves go to Backlog, written to the
"Template: bug" card, with the 🪳 Bug label and a link to the card they came from. Each also gets a severity label,
S1 🔥 Critical to S4 💬 Cosmetic, defined in `qa/severity.md`: the agent proposes one, the developer confirms it, and
a crash or an ANR is always S1. An S1 goes to the top of Up Next instead of Backlog.

### Which model does which job

| Job | Model |
| --- | --- |
| Check a card | Sonnet |
| Explore for bugs | Sonnet |
| Write a saved flow | Sonnet behind the 10-run gate; Opus after two failed attempts, when the developer chooses it |

Haiku isn't used: it gave up at the first obstacle and weakened checks. These choices come from one
run per model. A model is changed for a job only after a new measurement, with agenticQA/08's
planted bugs, shows it does at least as well.

### The 10-run gate

A flow written or changed by anyone, agent or developer, counts only after **10 passing runs in a
row**, run apart from the attempts that wrote it. If it fails, it goes back with the failing run's
output. The developer reviews every flow in its pull request, and decides whether it joins the
smoke suite. `.maestro/gate.sh` runs the gate on the device that's set up, stops at the first run that fails, and
keeps that run's log, screenshot and logcat.

### How the agent saves a flow

An agent's "it passed" isn't proof: in the spike, a flow passed 4 times while it was written, then failed 3 reruns of
3. Agents also weaken a check to reach green, and a `copyTextFrom` assertion passed on any screen. So a flow the agent
writes goes through these steps, each run by the skill's session, not by the agent:

1. The developer picks which passed items get a flow. An item a unit or screenshot test owns gets none.
2. `rolabox-qa-flows` drafts each flow in its run's folder, where `common/` links to `.maestro/common/`, so the draft
   is the file that will be saved. It runs each draft until it passes 3 times in a row, and writes a copy whose main
   assertion expects something the app doesn't show. Its report names what each flow checks only in part, and the
   suite it proposes.
3. The skill reads each draft against its item, and runs the copy, which must fail at that assertion.
4. The skill runs the gate. A flow that fails goes back to the writer with the failing run, once. After a second
   failure, the developer chooses Opus, takes the flow over, or drops it.
5. The developer sees each flow that passed, with its gate result, and chooses to save it as nightly or smoke, or not
   to save it. A saved flow is copied unchanged, and `qa/coverage.md` and the card's Flows section name it.

The agent never changes `.maestro/common/` or a saved flow. A shared step it needs is a proposal in its report.

### Flaky tests

A flow that fails twice in CI with no code cause is tagged `quarantine`, which takes it out of both
suites, and gets a Backlog card. The developer fixes it, and it rejoins after passing the 10-run
gate again, or deletes it.

### Flows with the QA account

Signing in, sync and signing out need an account in the real Firebase project. A QA account, an email and password
account that the developer created for testing and nothing else, signs in. Its email, password and a fixed App Check
debug secret, registered once in the Firebase console, are in the developer's git-ignored `local.properties`.

- **Where they run.** A flow that signs in is tagged `account` and runs only through `.maestro/account.sh`, on the
  developer's machine. `account.sh` reads the credentials and hands them to Maestro as `MAESTRO_QA_*` environment
  variables, so no flow names them. CI never runs an account flow: it holds no credential (rule 26), and every run of
  `ci.sh` leaves the `account` tag out.
- **A clean start.** An account flow starts with `common/start-signed-in.yaml`. Its first step signs in through
  Firebase's REST API, as the account itself, and deletes the account's synced documents. No service account key is
  needed: the Firestore rules let a user delete their own data. Then it signs in on a fresh install.
- **The App Check secret.** A debug build reads the secret from `local.properties` and puts it in the debug provider's
  store, so a cleared app keeps a registered token. Without the key, as in CI, the provider makes up its own secret,
  as before. The provider stays in debug source sets only (ADR-003).
- **Nothing in a log or a report.** The App Check debug provider logs its secret, and Firebase Auth logs the email of
  every email sign-in. `.maestro/setup.sh` mutes those two log tags on the emulator, and `account.sh` mutes Maestro's
  on-device driver during a run. `account.sh` fails a run whose device log or printout holds a credential, and
  redacts Maestro's own output, which records what a flow types. `account.sh check <path>` runs the same search on
  any file or folder.
- **The QA agent.** It may sign in with the QA account, through `account.sh`, but never sees the credentials. Its
  guard refuses every read of `local.properties` (Read, Grep, a shell command, a glob, a recursive search) and every
  mention of the credentials' names, and refuses an account flow run without `account.sh`. `qa/tools/device.sh`
  shows `<qa-email>` where the email is on screen. The skills run `account.sh check` on a run's folder before reading
  its reports, and once more when the run finishes.
- **Still manual.** Creating and deleting an account, and Google sign-in, which needs a Google account on the device.

### Flows on a release build

The debug build isn't minified. R8 renames and removes code in the release build only, so a missing keep rule for
Hilt, Room, Firebase or Media3 shows up only there, and only when that code runs. The release smoke test that checked
it (launch/15) was done by hand before each production release.

- **What runs.** Flows tagged `release`: the main paths that launch/15 checked by hand, such as getting past Sign in
  without an account, the music permission and scan, playing a song, the media notification, shuffle and repeat, and
  resuming after the app is killed. A flow keeps its other tags, so it still runs on the debug build in CI.
- **On which build.** `.maestro/release.sh` builds `assembleRelease`, minified and signed with the upload key from
  the developer's `~/.gradle/gradle.properties` (ADR-008), installs it with `setup.sh`, and runs the `release` flows
  with `MAESTRO_APP_ID` set to the release build's id. Every flow takes its app id from `MAESTRO_APP_ID`, which is the
  debug build's id unless `release.sh` sets it. Maestro hands a flow only the environment variables that start with
  `MAESTRO_`.
- **Where.** On the developer's machine, on an emulator, before each production release. Never in CI, which holds no
  upload key (ADR-008), and never on a phone: the Play build there has the same id, so the run would clear its data,
  and the install would fail on its different signing key.
- **No hook.** A release build has no test hook (rule 9), so `common/start-no-account.yaml` gets past Sign in by
  selecting "Use offline without an account", as a user does, when the run is on a release build. A release flow names
  no hook itself, and isn't an account flow: the QA account's App Check secret is for the debug provider, which a
  release build doesn't have.
- **The gate.** A flow joins the `release` tag only after it passes the 10-run gate on a release build too, since R8
  changes timing as well as code.
- **Still manual.** Installing from Play's closed-testing track, sign-in, a test crash reaching Crashlytics
  deobfuscated, and the pre-launch report. They need Play, a real account, or Firebase's console.

## Alternatives considered

- **Compose + UI Automator in a `com.android.test` module.** Native Kotlin, faster runs, and it can
  check state inside the app. But each try needs a Gradle build and install, which makes the
  agent's write-run-fix loop 30 to 60 s slower. It took about four times as long to write the same
  flows, read stale screens on API 34, and would need a fourth base plugin (ADR-001 rule 31). It
  wins where internals matter. Rolabox's device flows are about what the user sees, which Maestro
  and `dumpsys` cover.
- **Compose tests in `:app`'s `androidTest`.** These replace the library and the permission with
  fakes (ADR-001 rule 39), so they can't test the real permission path or scan. A revoke also kills
  the process they run in.
- **Plain adb scripts as the saved-test format.** No dependency, but no selectors and no waiting,
  so every script would build them again. adb stays the agent's checking tool, not a test format.
- **Custom accessibility actions or D-pad keys on the wheel.** They'd make flows independent of
  coordinates, and actions would help TalkBack users. The spike showed tests don't need either,
  and adding them for tests would change the device's input (ADR-005) for the wrong reason. Test
  tags give stable selectors at no cost to the design.
- **Paid device clouds (Maestro Cloud and the like).** They cover real phones, but cost money each
  month. GitHub's hosted runners are free for a public repository and support KVM, so an emulator
  runs at a usable speed.
- **Running the agent in CI.** It would check every pull request, but it costs AI on every run, and
  its verdicts need a person to read them. Saved flows give CI the same checks for free once they
  exist.
- **Running only the flows a change affects.** It would give faster feedback on large suites, but
  Maestro has no way to know which flows a code change reaches. A map from modules to flows, kept
  by hand, would drift. Smoke on every PR plus the full suite nightly costs one night's delay for a
  break outside smoke, which a suite this size can afford.
- **Running the full suite on every pull request.** It catches everything before merging, but each
  flow added makes every pull request slower. Smoke plus changed flows keeps the PR job near
  10 minutes however the suite grows.
- **Smoke as only the paths without which the app is unusable.** The rule until 2026-12-15. It
  keeps the pull request job fast, and suits a team whose testers and nightly triage catch the
  rest. With one developer, most features would be checked only by a nightly run that may go
  unread for days.
- **Account flows in CI, with the credentials as a GitHub secret.** Sync would be checked on every pull request. But
  CI would hold a credential to the real Firebase project, and a pull request's code, flows included, could send it
  anywhere. Flows from forks couldn't run at all, and a shared account would race between parallel runs.
- **The Firebase Auth and Firestore emulators.** No real account and no secret, and CI could run them. But the debug
  build would need a second backend wired in for tests, and the flows would no longer check what users run against:
  the real rules, App Check, and Google's sign-in service.
- **Resetting the account with a service account key.** Admin access deletes anything, including the account's
  data in a broken shape. But a key with admin rights over production on a laptop is a worse secret than the test
  account's own password, which can reach only its own data.
- **Letting the QA agent read the credentials.** It would sign in by typing, like a user. But what an agent reads
  ends up in its transcript, its report and the model's provider's logs, and a report goes to Trello.
- **Running release flows on the build Play makes, from the closed-testing track.** It checks exactly what users
  install. But the APK has to be fetched from Play after each upload, and a problem is found only after the bundle is
  uploaded. The local build is minified the same way, by the same R8 rules, before anything is uploaded.
- **A minified build type signed with the debug key.** No upload key needed, so CI could run it. But it's a third
  build type whose R8 setup could drift from release's, and a check of a build that never ships proves less than one of
  the build that does.
- **Keeping the release smoke test manual.** No new script, but it was the check that ran least often, and only once
  a release was already on its way.
- **Letting the agent save what it learns.** Less upkeep, but in the spike agents drew wrong
  lessons that would have become rules. The playbook is reviewed like code instead.

## Consequences

- Core flows are checked on every pull request, on a real Android, for free.
- Adding a flow needs no build and no Kotlin: an agent writes, runs and fixes one in seconds.
- Flows see only the screen and what `dumpsys` prints. A bug inside the app that shows nothing on
  screen is for unit tests.
- Presses find the wheel's buttons by test tag. Turning it is still a swipe in percentages, which breaks if the wheel
  moves.
- Maestro is a second toolchain outside Gradle, with its own version to keep current, and Java 17
  on the machine running it.
- Audio output, Bluetooth, battery, and phones other than the emulator stay manual. agenticQA/09
  writes down each manual item and why.
- A minified build's main paths are checked before each release, by a script rather than by hand. It still runs only
  when the developer runs it, and it can't run in CI without the upload key there.
- Every flow costs CI time. Smoke covers every feature's main path, so the pull request job is
  slower than a minimal smoke suite would be, and its 10 minutes are watched.

## Rules

1. `[convention]` Saved device tests are Maestro flows in `.maestro/`, with shared steps in
   `.maestro/common/`. There is no `com.android.test` module.
2. `[enforced]` CI installs exactly the Maestro version in `rolabox.maestroVersion`, in
   `gradle.properties`: the device tests' "Install Maestro" step fails when the installed version differs.
3. `[convention]` A flow is named `<area>-<NN>-<what>.yaml` after the card it covers, and its first
   comment names the card, the criterion it checks, and what it doesn't check.
4. `[convention]` Nothing that needs a device or an emulator runs in `./gradlew check`.
5. `[convention]` Flows tagged `smoke` run on an emulator on every pull request, and block merging. The
   full suite, and the permission flows on API 30, run nightly. `device-tests.yml` runs them, and its
   `Flows (smoke)` check is required on `main`.
6. `[convention]` Every flow that involves a permission launches with `permissions: { all: unset }`.
7. `[convention]` Test tags for the device's parts are defined in `:common:designsystem`, with the
   parts, and those of a screen's own fields in the screen's module. No accessibility action or input
   handling is added to the device for tests.
8. `[convention]` Test hooks live only in debug source sets.
9. `[enforced]` No release contains a test hook: `checkReleaseApkTestHooks` and
   `checkReleaseBundleTestHooks` fail when one contains `rolabox_testhook`, which every hook has a
   string that starts with (`ReleaseTestHooks.kt`).
10. `[enforced]` The QA agent's subagents can write only `qa/runs/`. Its guard hook refuses every other write, and
    `rolabox-qa-guard-test.sh`, which CI runs, fails when the guard lets one through. `qa/README.md` has the live
    check: asking the agent to edit app code, and seeing it refused.
11. `[convention]` The QA agent files bugs and never fixes them. The only state change it makes on
    the device is `pm clear`, unless the item it checks is about that state.
12. `[convention]` An item the agent can't settle is inconclusive, never a pass, and names what
    blocked it. A check weaker than its item is named in the report.
13. `[convention]` The agent proposes playbook changes in its report. `qa/playbook.md` changes only
    in a pull request the developer reviews.
14. `[enforced]` `qa/runs/` is gitignored, and screenshots and Maestro output are never committed. CI's "No QA run
    output committed" step fails when a file in `qa/runs/` is tracked or the folder isn't ignored.
15. `[convention]` A new or changed flow counts only after 10 passing runs in a row, run apart from
    the attempts that wrote it.
16. `[convention]` The model for a QA job changes only after a new measurement shows the new one
    does at least as well.
17. `[convention]` A flow that fails twice in CI with no code cause is tagged `quarantine` and gets
    a Backlog card. The developer fixes it, and it passes rule 15 again before it rejoins, or
    deletes it.
18. `[convention]` The agent checks a card's Acceptance criteria and Should NOT sections, from the
    card template (agenticQA/04).
19. `[convention]` The app's root sets `testTagsAsResourceId`, so flows select the device's parts by
    `id`.
20. `[convention]` Each check goes to the kind of test that owns it, in "Which kind of test owns
    what": logic in unit tests, looks in screenshot tests, wiring with fakes in instrumented tests,
    and only a user's path through the real app and Android in a Maestro flow.
21. `[convention]` A flow starts from a clean state, depends on no other flow, and waits with
    assertions, never with fixed sleeps.

22. `[convention]` A card that changes what the user sees or does is Done when its checkable
    criteria have flows, or when the card says why it has none. `qa/coverage.md` maps each card to
    its flows.
23. (Removed 2026-12-15: smoke is no longer limited to the paths without which the app is
    unusable. Rule 25 replaces it.)
24. `[convention]` The pull request job runs the smoke suite and every flow the pull request adds or
    changes, and every flow when a file in `.maestro/common/` changes (`.maestro/ci.sh`).
25. `[convention]` A new flow runs nightly unless the developer tags it `smoke`. Smoke holds the main
    path of every user-facing feature. Edge cases, variants and error paths run nightly. The smoke
    suite stays near 10 minutes, and past that its flows are shortened or the job is split before a
    feature's main path leaves smoke.
26. `[enforced]` The device tests CI runs use no secret: they run the debug build in no-account mode, and CI's
    "No secrets in CI" step fails when `device-tests.yml` names one. Flows that sign in run only locally (rule 30).
27. `[convention]` A flow that checks the permission prompt is tagged `permission`, and the nightly run on
    API 30 runs those flows.
28. `[convention]` A flow an agent drafts reaches `.maestro/` only when the skill's session copies it, unchanged,
    after it passes the 10-run gate and the developer chooses to save it. An agent never changes `.maestro/common/` or
    a saved flow.
29. `[convention]` Before its gate, an agent's flow is run once with its main assertion changed to expect what the app
    doesn't show, and it must fail at that assertion.

30. `[enforced]` A flow that signs in uses the QA account, is tagged `account`, and runs only through
    `.maestro/account.sh`, on the developer's machine, never in CI. `ci.sh` leaves the tag out of every run and fails
    when a flow is tagged both `account` and `smoke` or `permission`. `gate.sh` refuses an account flow, and run
    without `account.sh`, one fails at its first step.
31. `[enforced]` The QA account's credentials are only in the git-ignored `local.properties`, read only by
    `.maestro/account.sh`, `qa/tools/device.sh` and the debug build. A flow gets them only as `MAESTRO_QA_*`
    variables, and never names them. The QA agent never reads them: its guard refuses every read of
    `local.properties` and every mention of their names, and `rolabox-qa-guard-test.sh`, which CI runs, fails when the
    guard lets one through.
32. `[convention]` No credential of the QA account is in a log, a report or Maestro's output. `account.sh` fails a run
    whose device log or printout holds one and redacts the rest, and the QA skills run `account.sh check` on a run's
    folder before reading its reports.
33. `[convention]` An account flow starts with `common/start-signed-in.yaml`, which deletes the account's synced data
    and signs in on a fresh install, so it depends on no earlier run (rule 21). Creating or deleting an account, and
    Google sign-in, stay manual.

34. `[convention]` Before each production release, the flows tagged `release` run on a release build, minified and
    signed with the upload key, through `.maestro/release.sh`, on the developer's machine and on an emulator. Never in
    CI, and never on a phone.
35. `[enforced]` A flow tagged `release` names no test hook and isn't tagged `account`: `ci.sh` fails before any flow
    runs when one does. It gets past Sign in through `common/start-no-account.yaml`, which selects "Use offline without
    an account" on a release build.
36. `[convention]` Every flow and shared step takes its app id from `MAESTRO_APP_ID`, which is the debug build's id
    unless `release.sh` sets the release build's.
37. `[convention]` A flow joins the `release` tag only after it also passes the 10-run gate on a release build.

**Conformance.** Rule 9 is enforced by the build, and rules 2, 10, 14, 26, 30, 31 and 35 by CI. The rest are for review, which
`/adr-enforcer` helps with.
