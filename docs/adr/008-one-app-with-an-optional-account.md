# ADR-008: One app with Firebase built in, and an optional account

- **Status:** Accepted. Rules 6 and 9 partly superseded by [ADR-048](048-app-check.md): App Check's
  token is fetched only as part of a Firebase request these rules allow, and sends nothing by itself.
- **Date:** 2026-09-24
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-09-26:** Updated module and class names for the per-area layout in
  [ADR-003](003-module-boundaries.md): `:core:auth` is now `:core:auth:impl`, its Hilt module is
  `core.auth.impl.di.AuthModule`, `AuthRepository` is in `:core:auth:api`, `:core:sync` is split
  into `:core:sync:api` and `:core:sync:impl`, and the `@TestInstallIn` modules are in `:app`'s
  androidTest sources. The decision is unchanged.
- **Revised 2026-09-28:** `SyncManager` was renamed `SyncRepository`, and the cloud flavor now binds
  a real implementation ([ADR-011](011-preferences-sync.md)): `NoOpSyncRepository` in offline,
  `WorkManagerSyncRepository` in cloud. [ADR-010](010-firestore-security-rules.md) chose Firestore
  for synced data (Consequences). The decision is unchanged.
- **Revised 2026-09-28:** The `offline` and `cloud` build flavors are replaced by one app that
  always includes Firebase and the account features. Offline is now a choice the user makes in the
  app, not a build variant. The repo checks in a placeholder `google-services.json` that points at
  no real project, so every build works with no setup, and a real one stays local and git-ignored.
  Offline mode makes no Firebase requests, and this ADR now says who enforces that. The title and
  file name changed (was "Offline and cloud build flavors, with Firebase only in cloud",
  `008-offline-and-cloud-flavors.md`), and every section was rewritten. Why: Rolabox is one product
  with an optional account, and the flavors didn't match that. The default build never showed the
  sign-in flow, and every backend-specific module had two source sets and two CI jobs to keep in
  step. The two-flavor design is kept under Alternatives considered.
- **Revised 2026-09-29:** Conformance no longer says the Sign in screen is a placeholder, since email
  and password sign-in is built. The decision is unchanged.
- **Revised 2026-09-28:** The flavors are gone (`m1/flavor-removal`), so rules 1, 2, 4, 5, 6, 8 and
  10 now hold, and their tags say how each is checked. Rule 7 waits for the sign-in UI, which
  doesn't exist yet, so it points at that ticket now. Migration and Conformance describe what was
  done. The decision is unchanged.
- **Revised 2026-09-29:** Rule 7 is built, so it is no longer `[planned]`. Google sign-in turns
  offline mode off before the Credential Manager step ([ADR-009](009-ui-bound-sdks.md), rule 5),
  and `SignInFlowTest` covers it. Migration step 8 and
  Conformance now say so. The decision is unchanged.
- **Revised 2026-09-29:** A sign-in now turns offline mode off right before its first Firebase
  request, not before the provider's account picker, and turns it back on if the sign-in fails
  (Decision, rule 7, Migration step 8, Conformance). The picker runs while offline mode may still be
  chosen: it's a Play services call the user started, not a Firebase request, so rule 6 still holds.
  Why: signing in from offline mode is part of v1. With the old order, a user who cancelled the
  picker was left signed out with offline mode off, so the app opened on Sign in the next time.
  Every sign-in (Google, email and password, and creating an account) goes through the same rule,
  where before only Google sign-in turned offline mode off.
- **Revised 2026-09-30:** Rule 6 has one exception: the password reset email the user asks for from
  the Reset password screen (Decision, rule 6). It is a single request to Firebase Auth while the user
  is signed out, sent only when the user taps Send or Resend. Why: a user who has forgotten their
  password is signed out by definition, so the reset can't wait for a sign-in, and rule 7 doesn't
  cover it because it doesn't sign anyone in. It reads nothing from the account and opens no
  session, so it doesn't turn offline mode off. No other signed-out request is added.
- **Revised 2026-10-06:** Module names updated for the layout of
  [ADR-020](020-modules-by-product-area.md), now that the code has moved (37.07b). Conformance: the
  tests of rule 7 moved with the use cases to `:auth:data:impl`
  ([ADR-021](021-data-flow-through-layers.md)), and rule 6 is now tested in two modules, because
  sync no longer reads the auth state or the offline-mode choice itself: `:auth:data:impl` tells it
  who to sync for. The decision is unchanged.

- **Revised 2026-10-26:** Conformance names where the tests of rules 6 and 8 are, now that the
  Firestore mapping of the preferences is in `:common:userdata:network:impl` and their `Syncer` in
  `:common:userdata:impl` ([ADR-022](022-data-source-sub-parts.md), 39.05a). The decision is
  unchanged.
- **Revised 2026-11-03:** The library downloads missing covers from the Cover Art Archive
  ([ADR-027](027-artwork-from-the-internet.md)), the first request that isn't Firebase. Rule 6 now
  says that offline mode makes no request of any kind: no Firebase request, and no artwork download.
  A signed-out user who hasn't chosen offline mode can still download covers, since nothing about
  their account is sent.
- **Revised 2026-11-11:** "Offline mode" is renamed **no-account mode**, and it now means what it
  was meant to mean: using Rolabox without an account, not without the network. In no-account mode
  the app makes no Firebase request (no auth, no Firestore, no sync), exactly as before. Any other
  request (Cover Art Archive, and later the podcast directory, feeds and episode downloads) is made
  as it is when signed in, which reverses the revision of 2026-11-03 (Decision, rules 6 and 8 to 10,
  new rules 11 and 12). The UI says "Use without an account", the code says `noAccountModeChosen`,
  and the stored key is renamed from `offline_mode_chosen` to `no_account_mode_chosen` with a
  one-time migration (The name, rule 11, `[planned]` for account/02). A new section lists what still
  needs a connection. The title and file name changed (was "One app with Firebase built in, and
  offline mode as a user choice", `008-one-app-with-offline-mode.md`). Context, Decision,
  Consequences, Rules and Conformance use the new term; Migration is the record of
  `m1/flavor-removal` and is left as it was written. Why: podcasts can't work under "no request of
  any kind" (search, feeds and downloads all need the internet), covers shouldn't be blocked either,
  and the choice on the Sign in screen was always about the account. "Offline" also reads as "no
  connection", which Rolabox already uses for that ([ADR-002](002-offline-first-data-flow.md)).
- **Revised 2026-11-16:** Crashlytics is the second exception to rule 6
  ([ADR-030](030-crash-reporting.md)): it sends crash reports, ANRs, the non-fatal errors ADR-030
  lists, and a session event on every launch, from every user, in no-account mode and while signed
  out (Decision, rules 6 and 9). Why: a crash report holds nothing of the account, the library or the
  preferences, and reports only from signed-in users would miss most crashes, including every crash
  on the Sign in screen. Rule 9 now points at ADR-030 as the ADR it asks for. No other Firebase
  product is added.
- **Revised 2026-11-16 (second):** The podcasts' requests are decided by
  [ADR-031](031-podcasts.md), which this ADR's table and its paragraph on messages named as
  podcasts/01: Apple's directory, the feeds, the episodes and their images, all made as when signed
  in, and the follows, which sync only with an account. The decision is unchanged.

## Context

Rolabox is one product. A user can sign in, so their preferences follow them across devices
([ADR-011](011-preferences-sync.md)), or use the app without an account. That second path is
**no-account mode** (`UserDataRepository.observeNoAccountModeChosen`), chosen from the "Use without
an account" link on the Sign in screen. Both paths are in the same app, and the user picks one at
runtime.

The first version of this ADR modeled the two paths as two builds: an `offline` flavor with no
Firebase code, and a `cloud` flavor with Firebase and the account screens. That kept Firebase out of
a fresh clone's build, but it cost more than expected:

- **The default build hid the product.** `offline` was the default flavor in the IDE and in CI, and
  it never shows Sign in. The flow most users see first was only visible after adding a
  `google-services.json` and switching flavors.
- **Everything backend-specific existed twice.** `:app`, `:auth:data:impl` and `:common:sync:impl`
  each had `src/offline` and `src/cloud`, with Hilt modules declared twice under the same name.
  `ResolveStartDestinationUseCase` needed an `accountsAvailable` flag only because of the build.
- **CI and tasks doubled.** Every Android module built both flavors, and CI ran one job per flavor.

Firebase still has the constraints that led to the flavors:

- The `com.google.gms.google-services` Gradle plugin needs a `google-services.json`. Without one,
  the build fails.
- The file names a Firebase project. It isn't secret (it ships in every APK, see
  [ADR-010](010-firestore-security-rules.md)), but a committed real file would make every clone and
  fork build against the maintainer's project and quota without noticing.
- CI has no Firebase config, and shouldn't need a secret to build a pull request.

And the product adds one: a user who chose to use the app without an account expects nothing to
reach Firebase: no account is created, nothing is stored in the cloud, and nothing is synced. With
Firebase always in the APK, that can't come from the build anymore. It has to come from the code.

That expectation is about the account, not about the network. Rolabox reaches other services that
have nothing to do with an account: the Cover Art Archive for missing covers
([ADR-027](027-artwork-from-the-internet.md)), and, with podcasts, a podcast directory, the shows'
feeds and their episodes. None of them sends anything about the user's account, and a player with
podcasts can't work without them. The choice was first called "offline mode", and on 2026-11-03 it
was read literally, as "no request of any kind". That blocked covers, and would block podcasts
entirely, for a user who only declined an account.

## Decision

We will build **one app**. Firebase, Play services and the account features are always in it.
Whether the app talks to Firebase is decided at runtime by the user's choice, and the app doesn't
know at build time whether it will be used with an account.

**No product flavors.** The `backend` flavor dimension and the `offline` and `cloud` flavors are
removed from the convention plugins ([ADR-004](004-convention-plugins.md)). Each module has only the
`debug` and `release` build types, so task names are `testDebugUnitTest` and `lintDebug` everywhere.

**Firebase is an ordinary dependency.** Modules that use Firebase or Play services declare them with
`implementation`, like any other library. `:app` depends on `:auth:ui:impl` with
`implementation`. There are no `src/offline` or `src/cloud` source sets: code that differed by
flavor becomes one implementation in `src/main`. `:auth:data:impl` binds `FirebaseAuthRepository`,
and `:common:sync:impl` binds `WorkManagerSyncRepository`. `SignedOutAuthRepository`,
`NoOpSyncRepository` and the offline `SignInContent` go away.

**The start destination is decided at runtime.** `ResolveStartDestinationUseCase` loses its
`accountsAvailable` parameter:

- signed in → Home;
- no-account mode chosen → Home;
- otherwise → Sign in.

**`google-services.json`: a committed placeholder, and an optional local real file.**

| File | Path | In git | Points at |
| --- | --- | --- | --- |
| Placeholder | `app/google-services.placeholder.json` | Yes | `demo-rolabox`, no real project |
| Real config | `app/google-services.json` | Never | The developer's own Firebase project |

- **The placeholder makes every build work.** It's a valid config for the package name
  `com.eduardoflores.rolabox`, with project ID `demo-rolabox`, an all-zero project number and app
  ID, and an API key that is obviously fake. Firebase reserves `demo-` project IDs for local
  emulators, so they can never belong to a real project. It's the same project ID the rules tests
  use ([ADR-010](010-firestore-security-rules.md)). It also has a fake web OAuth client, so the
  `default_web_client_id` resource that sign-in needs ([ADR-009](009-ui-bound-sdks.md)) is
  generated and the code compiles.
- **Its name keeps the two files apart.** The google-services plugin only looks for files named
  `google-services.json`, so it never picks up the placeholder by itself. And the placeholder
  doesn't match the `google-services.json` ignore pattern, so it stays tracked. A developer adding
  their real file creates a new, ignored file. They never edit a tracked one, so `git commit -a`
  can't publish it.
- **The build picks the real file when it's there.** The `rolabox.android.application.firebase`
  convention plugin checks for `app/google-services.json`. If it exists, the google-services plugin
  uses it as usual. If it doesn't, the convention plugin hands the placeholder to the
  `process<Variant>GoogleServices` tasks. It never copies the placeholder into `app/`, where it
  would look like a real config. The build logs which of the two it used. `app/google-services.json`
  is the only place the real file is read from: the build fails if it finds a
  `google-services.json` under `app/src/`, instead of silently ignoring it.
- **The real file is kept out of git twice.** `.gitignore` covers `google-services.json` at any
  path, and CI fails if any tracked file has that name. The ignore rule stops an accidental
  `git add`, and the CI check catches a forced one.
- **With the placeholder, the app works without an account and sign-in fails.** Firebase
  initializes from the placeholder, so the app builds, starts, and works fully in no-account mode,
  covers included. Any Firebase request
  fails, because there's no backend behind `demo-rolabox`. Sign-in shows an error on the Sign in
  screen, and sync never runs because nobody is signed in. To use accounts, a developer adds their
  own real file (README, "Building with Firebase").

**The name.** The choice is called **no-account mode**, because that is what it is: the user uses
Rolabox without an account. "Offline" stays the word for having no connection, as in
"offline-first" ([ADR-002](002-offline-first-data-flow.md)) and "a device is offline"
([ADR-011](011-preferences-sync.md)), and is never used for the choice.

| Where | Name |
| --- | --- |
| UI (the Sign in link) | "Use without an account" |
| ADRs and docs | no-account mode |
| Code | `observeNoAccountModeChosen()`, `setNoAccountModeChosen(chosen)`, `noAccountModeChosen` |
| Stored key (DataStore) | `no_account_mode_chosen` |

The stored key is renamed too, so the code, the ADRs and the stored data say the same thing. The
local data source of the preferences migrates it once: when `offline_mode_chosen` is present, its
value is written to `no_account_mode_chosen` and the old key is removed, before the choice is first
read. A user who chose offline mode before the update is still in no-account mode after it, and
opens on Home. The key is local-only ([ADR-011](011-preferences-sync.md), rule 10), so no synced
data and no Firestore rule change. Messages about having no connection, such as the Reset password
screen's "You're offline", keep the word, since that's what they mean.

**No-account mode makes no Firebase request.** While no-account mode is chosen, and while the user
is signed out, nothing in the app talks to Firebase: nothing is fetched, nothing is saved to the
cloud, and no calls are made or received. There are two exceptions. The password reset email the
user asks for from the Reset password screen asks Firebase Auth to send a link and reads nothing back
about the account. And Crashlytics sends crash reports and a session event from every user
([ADR-030](030-crash-reporting.md)), holding nothing of the account, the library or the preferences.
Preferences are still saved locally, to DataStore. The code guarantees this
in four places:

- **Sync checks before it runs.** `SyncRunner` runs its `Syncer`s only when the user is signed in
  and no-account mode isn't chosen. It checks both, not just one. The sync triggers request no work
  in no-account mode. Sync already does nothing while signed out
  ([ADR-011](011-preferences-sync.md)).
- **No-account mode and a signed-in user never coexist.** No-account mode can only be chosen while
  signed out, from the Sign in screen. A sign-in the user starts turns no-account mode off right
  before its first Firebase request, and turns it back on if that sign-in fails, so a user who had
  no account stays in no-account mode. A provider's account picker that comes first, such as
  Credential Manager's ([ADR-009](009-ui-bound-sdks.md)), runs while no-account mode may still be
  chosen, and cancelling it changes nothing. So Firebase Auth never holds a user in no-account
  mode, and never refreshes a token.
- **Firebase connections are created lazily.** Initializing the SDK isn't a request.
  `FirebaseInitProvider` creates `FirebaseApp` from the config at process start, and that only
  reads resources. Creating `FirebaseAuth` and reading its cached user, which the start destination
  and the sync triggers do, only reads local storage. Both are allowed in no-account mode. Any
  Firebase object that can open a connection (today, `FirebaseFirestore`) is injected through
  `Provider` or `Lazy`, and created only by a sync that passed the checks above.
- **Only Firebase products that wait to be called.** Auth and Firestore make requests only when our
  code calls them. A product that sends data by itself (Analytics, Crashlytics, Cloud Messaging,
  Remote Config, Performance Monitoring) needs its own ADR, or a revision of this one, saying how it
  stays silent in no-account mode, or why it doesn't. Crashlytics doesn't, and
  [ADR-030](030-crash-reporting.md) says why and what it may send.

Messages between the app and Google Play services on the device, such as checking that Play services
is available, aren't network requests and aren't covered. Credential Manager's Google sign-in does
reach the network, but it isn't a Firebase request, and it only runs when the user starts it. The
Firebase sign-in that follows it is what follows the sign-in rule above.

**Every other request is made with or without an account.** A request that isn't Firebase, such as
a cover from the Cover Art Archive ([ADR-027](027-artwork-from-the-internet.md)), or later a podcast
search, a feed or an episode download, is made in no-account mode and while signed out, exactly as
it is when signed in. Its own rules still apply (ADR-027's setting for covers, for example), but
the account choice isn't one of them. Such a request never sends anything that identifies the
account (the uid, the email or an ID token), whether or not the user is signed in, so what it
sends is the same in both modes. Which services are used, and what each sends, is decided in the
ADR of the area that calls it.

**What needs a connection.** With no connection, everything on the phone keeps working: the
library, playback, covers already on the phone or downloaded, and every preference. What needs one:

| Needs | Works in no-account mode | Decided in |
| --- | --- | --- |
| Signing in, creating an account, the password reset email | Starting it ends no-account mode (rule 7), except the reset email | This ADR, [ADR-009](009-ui-bound-sdks.md), [ADR-013](013-account-linking.md) |
| Syncing preferences, and later podcast follows | No: an account is what sync is for | [ADR-011](011-preferences-sync.md), [ADR-022](022-data-source-sub-parts.md) |
| Downloading missing covers | Yes | [ADR-027](027-artwork-from-the-internet.md) |
| Podcast search, feeds and episode downloads | Yes | [ADR-031](031-podcasts.md) |

How a screen tells the user that it has no connection is decided by the area that owns the screen,
not here. Sync and the cover download wait for a connection in the background and say nothing. A
screen the user is looking at, such as podcast search (frame 33 of the device designs), shows its
own message, as [ADR-031](031-podcasts.md) decides.

**One CI build.** CI builds, tests and lints the one app with the placeholder, with no secrets, so
pull requests from forks run everything. Hilt checks the full graph, Firebase bindings included,
on every run.

## Alternatives considered

- **Two build flavors, `offline` and `cloud` (this ADR's first version).** Chosen because it kept
  Firebase and Play services out of the default APK, let a fresh clone build with no config at all,
  and made "this build has no accounts" a fact of the classpath that CI could check. We changed
  because it doesn't match the product: Rolabox is one app where the account is a user choice. The
  default build hid the sign-in flow, backend code lived in two source sets per module, the start
  destination needed a build flag, and every module built and tested twice.
- **One app, with account features hidden when the placeholder config is detected at runtime.**
  Forks without a config would see no broken sign-in. But the app would behave differently depending
  on how it was built, which is the kind of split this revision removes, and "is this config real?"
  would be a runtime state to detect and test. A failing sign-in in a build with no backend is
  honest enough.
- **Commit the maintainer's real `google-services.json`.** No placeholder, and sign-in works in
  every clone. But every clone and fork would build against the maintainer's Firebase project and
  quota without noticing.
- **The placeholder at `app/google-services.json`, overwritten locally with the real one.** No
  convention plugin logic. But the real file would show up as a change to a tracked file, and one
  `git commit -a` would publish it. `git update-index --skip-worktree` hides the change, but it's
  per clone and easy to forget.
- **Generate the placeholder during the build instead of committing it.** Nothing extra in the
  repo. But its contents would be hidden in build code, and a committed file is easier to read,
  review and diff.
- **No placeholder: the build fails without a real file, or warns
  (`missingGoogleServicesStrategy`).** Keeps fake config out of the repo. But a fresh clone
  wouldn't build, or would crash at startup when Firebase initializes. The goal is that every build
  works from the IDE with no setup.
- **A real `google-services.json` stored as a CI secret.** It adds nothing to a build check, since
  no test talks to Firebase, and secrets aren't available to pull requests from forks.
- **Turn off Firebase's automatic initialization, and initialize it only when the user signs in.**
  Stricter: no Firebase code would run in no-account mode at all. But every Firebase entry point
  would have to wait for initialization. And initializing makes no requests, so the rule "no
  Firebase request in no-account mode" holds without it.
- **Keep "no request of any kind" in no-account mode (the revision of 2026-11-03).** Easy to state,
  and a user who wants the phone silent gets it. But it ties two separate things to one switch: not
  having an account, and not using the network. Podcasts can't work under it, covers stop for no
  reason the user chose, and a user who wants an account-free player with podcasts can't have one.
  A switch for "no network at all", if one is ever wanted, is its own setting and its own decision.
- **Keep the name "offline mode", and only redefine it.** No rename and no migration. But the name
  would say the opposite of the rule: an "offline mode" that downloads covers and podcasts. It
  already misled the revision of 2026-11-03.
- **Rename the code and the UI, but keep the stored key `offline_mode_chosen`.** No migration and
  no risk of losing the choice. But the stored data would keep the old meaning's name forever, and
  every reader of the local data source would need a comment explaining it. The migration is one
  key in one local data source, with a test.
- **A new ADR that partly supersedes this one,** instead of a revision. Cleaner when the meaning of
  a rule changes. But before 1.0 [ADR-000](000-record-architecture-decisions.md) prefers revisions,
  so the current rules aren't spread over two records, and this ADR already changed title once for
  the same reason.
- **Other names: "guest" or "local only".** "Guest" suggests something temporary or limited, and
  no-account mode is neither. "Local only" describes where the data stays, but reads as "no network"
  too, which is the confusion being removed.

## Consequences

- One app, one set of source sets, and one CI build. The sign-in flow is part of the default build
  in the IDE, and `accountsAvailable` is gone.
- **Firebase and Play services are always in the APK.** The APK and its method count grow for every
  user, including those who never sign in.
- **There's no network-SDK-free build anymore.** A build with no Google libraries (for example, for
  F-Droid) would need a new decision.
- **Every build carries a `google-services.json`**, the placeholder or a real one. A build from a
  fork without its own config starts and works without an account, but sign-in fails with an error.
- **"No-account mode makes no Firebase request" is now a property of the code, not of the build.**
  CI used to prove the offline app had no Firebase on its classpath. Now the guarantee rests on the
  checks in the sync and sign-in paths, their tests, and code review. A new Firebase call added
  without the checks would break it, and only a test or a reviewer would notice.
- Devices without Google Play services get the same APK. No-account mode doesn't use Play services,
  so it should work there, and sign-in won't. Nobody has tested it yet.
- **No-account mode isn't a way to keep the phone off the network.** It downloads covers, and later
  podcasts, whenever a connection is there. A user who wants no downloads turns off Online Artwork
  ([ADR-027](027-artwork-from-the-internet.md)). There is no single "no network" switch, and adding
  one would be a new decision.
- **A non-Firebase service sees requests from users with and without an account alike,** and can't
  tell them apart (rule 12). Each such service is chosen in its own area's ADR, which says what it
  sends.
- **The rename touches stored data.** A user upgrading from a build before account/02 keeps their
  choice only because of the migration (rule 11). If it failed, they would open on Sign in once, and
  could choose no-account mode again; nothing else is lost.
- CI still proves only that the app builds and its Hilt graph is complete, not that it works
  against a real Firebase project. That needs a manual run with a real config.
- Because the placeholder uses the `demo-rolabox` project, a later change could point debug builds
  at the Firebase emulator. That's not part of this decision.
- Which Firebase product stores synced data, and how `SyncRepository` syncs it, are decided in
  [ADR-010](010-firestore-security-rules.md) and [ADR-011](011-preferences-sync.md).

**Migration (done in `m1/flavor-removal`).** The steps that removed the flavors, kept for the
record:

1. Remove `configureBackendFlavors()` and `Flavors.kt` from the convention plugins, the flavor
   handling in `RolaboxModuleGraphConventionPlugin` and `ModuleGraphTask`, and the
   `isCloudConfiguration` check (old rule 2) from `ModuleRules.kt`. `unitTest` runs
   `testDebugUnitTest`.
2. Change every `cloudImplementation` to `implementation` (Firebase BoM, Firebase Auth, Firestore,
   WorkManager, `lifecycle-process`, `kotlinx-coroutines-play-services`, `:auth:ui:impl`).
3. Move `src/cloud` code into `src/main` in `:app`, `:auth:data:impl` and `:common:sync:impl`. Delete
   `src/offline`: `SignedOutAuthRepository`, `NoOpSyncRepository`, the offline `SignInContent` and
   the duplicate Hilt modules.
4. Remove `accountsAvailable` from `ResolveStartDestinationUseCase` and `StartupModule`, and update
   their tests.
5. Add `app/google-services.placeholder.json` (the CI job's current placeholder, with project ID
   `demo-rolabox` and a fake web OAuth client). Change `rolabox.android.application.firebase` to use
   `app/google-services.json` when it exists and the placeholder otherwise, log which one it used,
   and fail on a `google-services.json` under `app/src/`. Remove its offline-task and
   missing-config handling.
6. Add `google-services.json` to the root `.gitignore`, and a CI step that fails when
   `git ls-files '*google-services.json'` lists anything.
7. CI: drop the "Offline app has no Firebase" step and the `cloud` job, and change the build job's
   tasks to `assembleDebug` and `lintDebug`. The `firestore-rules` job is unchanged.
8. Make offline mode make no Firebase requests, with tests: `SyncRunner` checks offline mode as well
   as auth (test: offline mode, no `Syncer` runs), the triggers request nothing in offline mode
   (test), `FirebaseFirestore` is injected lazily (test: offline mode, never created), and starting
   a sign-in turns offline mode off before its first Firebase request, and back on if it fails
   (test). The last part was built with the Google sign-in UI (rule 7).
9. Update README ("Building the cloud flavor" becomes "Building with Firebase") and the
   conformance notes of ADR-002 and this ADR.

## Rules

1. `[enforced]` There are no product flavors. The convention plugins configure none, and the build
   fails if a module declares a flavor dimension.
2. `[convention]` Firebase, Play services and the account features are ordinary `implementation`
   dependencies. Code isn't split by backend: there are no `src/offline` or `src/cloud` source sets.
3. `[convention]` The google-services plugin is applied only through
   `rolabox.android.application.firebase`.
4. `[convention]` The committed placeholder is `app/google-services.placeholder.json`, and its
   project ID is `demo-rolabox`, never a real project. The build uses `app/google-services.json`
   when it exists, and the placeholder otherwise.
5. `[enforced]` `google-services.json` is never committed. `.gitignore` covers it at any path, and
   CI fails if a tracked file has that name.
6. `[convention]` While no-account mode is chosen, or while the user is signed out, the app makes no
   Firebase request, except the password reset email that the user asks for from the Reset
   password screen (`AuthRepository.sendPasswordResetEmail`), and Crashlytics, which sends what
   [ADR-030](030-crash-reporting.md) allows from every user. `SyncRunner` runs `Syncer`s only for a
   signed-in user who hasn't chosen no-account mode, and the sync triggers request nothing in
   no-account mode. Requests that aren't Firebase (the Cover Art Archive,
   [ADR-027](027-artwork-from-the-internet.md), and later the podcast directory, feeds and episode
   downloads) are made in no-account mode and while signed out as they are when signed in: the
   account choice never stops them. Tests cover each.
7. `[convention]` No-account mode can only be chosen while signed out. Every sign-in the user starts
   turns it off before its first Firebase request, and turns it back on if the sign-in fails.
8. `[convention]` Firebase objects that can open a connection (`FirebaseFirestore`) are injected
   through `Provider` or `Lazy`, and are never created in no-account mode. Initializing
   `FirebaseApp` and reading `FirebaseAuth`'s cached user are allowed at any time.
9. `[convention]` Only Firebase products that make requests when our code calls them are used. A
   product that sends data by itself needs an ADR saying how it stays silent in no-account mode, or
   why it doesn't and what it sends. Crashlytics is the one such product, under
   [ADR-030](030-crash-reporting.md).
10. `[convention]` The start destination is Home when signed in or when no-account mode is chosen,
    and Sign in otherwise. No build setting changes it.
11. `[planned]` (account/02) The choice is called no-account mode: "Use without an account" in the
    UI, `noAccountModeChosen` in the code, and `no_account_mode_chosen` as its stored key. The local
    data source of the preferences moves a stored `offline_mode_chosen` to the new key, and removes
    it, before the choice is first read, with a test. "Offline" is used only for having no
    connection.
12. `[convention]` A request that isn't Firebase never sends anything that identifies the account
    (the uid, the email or an ID token), whether or not the user is signed in.

**Conformance.** Rule 1 is checked by the Android convention plugins when the build is configured
(`enforceNoProductFlavors` in `ModuleRules.kt`). Rule 5 is checked by the "No Firebase config
committed" step in [CI](../../.github/workflows/ci.yml). `rolabox.android.application.firebase`
picks the config (rule 4), and fails the build on a `google-services.json` under `app/src/`. Rule 6
is covered in two places, since auth decides who sync runs for
([ADR-020](020-modules-by-product-area.md), rule 18): `AuthSyncUserProviderTest` in
`:auth:data:impl` covers that nobody is synced for while signed out or in no-account mode, and
`SyncTriggersTest` and `SyncRunnerTest` in `:common:sync:impl` cover that sync then requests and
runs nothing. Rule 8 is covered by `FirestorePreferencesNetworkDataSourceTest` in
`:common:userdata:network:impl`: Firestore is created by the data source's first call and not
before, and only the `Syncer` that the runner runs calls it
([ADR-022](022-data-source-sub-parts.md), rule 6). Firestore is a dependency of `:network:impl`
modules only, which `ModuleRules.kt` checks (ADR-022, rule 3). They check the sync path, which is
the only code that calls Firestore today. A new Firebase call elsewhere isn't covered by any test.
Rule 7 is covered by `SignInUseCaseTest` and `SignUpUseCaseTest` in `:auth:data:impl`, which every
sign-in goes through. No-account mode is chosen only from the Sign in screen, which is shown only
while signed out. Rule 6's non-Firebase part is covered by the tests of the cover download's pass
and work in `:device:library:impl` (ADR-027, rule 3): they run in no-account mode as when signed in.
Until account/02 they still check the old rule, and stop in offline mode. Rule 11 waits for
account/02, which renames the code and adds the migration and its test. Rule 12 is reviewed: the one
non-Firebase request today, MusicBrainz and the Cover Art Archive, sends only an album's title and
artist and MusicBrainz's ids (ADR-027, rule 2).
