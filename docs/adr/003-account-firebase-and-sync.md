# ADR-003: One app with an optional account, Firebase, sync, backup and account deletion

- **Status:** Accepted
- **Date:** 2026-09-28
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-008 (one app with an optional account),
  ADR-010 (Firestore security rules), ADR-011 (preferences sync), ADR-013 (account linking),
  ADR-036 (Android backup), ADR-037 (deleting an account) and ADR-048 (App Check), with every later
  revision applied (ADR-000). Rules 1 to 12 keep their former ADR-008 numbers.

## Context

Rolabox works fully without an account. An account exists so a user's preferences and podcast
follows follow them across phones, through Firebase (Auth and Firestore) on the Spark plan, with no
server code. Users who never want an account must be able to use the app without Firebase seeing
them, and forks and CI must build without a real Firebase project.

Synced data has to merge when two phones change it offline, must be protected per user on the
server, must come back sensibly after Android restores a backup to a new phone, and must be
deletable by the user, as Play requires, from inside the app. Firestore and Auth should also refuse
requests that don't come from a genuine copy of the app.

## Decision

### One app; the account is a runtime choice

There are no product flavors. Firebase, Play services and the account features are ordinary
`implementation` dependencies, and whether the app talks to Firebase is the user's choice at
runtime. The start destination is Home when signed in or when **no-account mode** is chosen, and
Sign in otherwise. ("Offline" means having no connection, never the choice.)

**`google-services.json`.** A committed placeholder, `app/google-services.placeholder.json`, points
at `demo-rolabox` (a project ID Firebase reserves for emulators) with a fake web OAuth client, so
every build, CI and forks included, compiles and runs fully in no-account mode; any Firebase request
fails. `rolabox.android.application.firebase` uses the real `app/google-services.json` when it
exists, the placeholder otherwise, logs which, and fails on a `google-services.json` under
`app/src/`. The real file is git-ignored at any path, and CI fails if one is tracked.

**No-account mode makes no Firebase request.** While no-account mode is chosen, or the user is
signed out, nothing talks to Firebase, with two exceptions: the password reset email the user asks
for, and Crashlytics (ADR-002), which holds nothing of the account. It is guaranteed in four places:

- **Sync checks before it runs**: `SyncRunner` runs `Syncer`s only for a signed-in user who hasn't
  chosen no-account mode, and the triggers request nothing in no-account mode.
- **The two never coexist**: no-account mode is chosen only while signed out, and a sign-in turns
  it off right before its first Firebase request and back on if it fails. A provider's account
  picker that comes first changes nothing if cancelled.
- **Connections are created lazily**: initializing `FirebaseApp` and reading Auth's cached user only
  read local storage. `FirebaseFirestore` is injected through `Provider` or `Lazy` and created only
  by a sync that passed the checks.
- **Only Firebase products that wait to be called.** A product that sends data by itself needs this
  ADR to say how it stays silent, or why not. Crashlytics is the one such product. App Check fetches
  a token only as part of a Firestore or Auth request this ADR already allows.

**Every other request is made with or without an account.** A request that isn't Firebase (covers,
podcast search, feeds, episodes) is made the same way signed in, signed out or in no-account mode,
and never sends anything that identifies the account. Which services are used is decided by the
area's ADR.

### Accounts are linked by email

Firebase's "one account per email" setting stays on. Google sign-in with an email that has a
password account links to it without asking for the password: the uid, and the synced data, stay
the same. The app doesn't handle collisions. If that password account's email was never verified,
Firebase drops the password login; we accept it rather than leave a password an unverified stranger
might hold.

### Firestore, protected by rules tested against the emulator

All user data lives under `users/{uid}`, readable and writable only by that user. The rules in
`firebase/firestore.rules` deny by default, subcollections included, and every document type has a
field allowlist (`hasOnly`) with type and size checks. Tests in `firebase/test` use
`@firebase/rules-unit-testing` against the emulator, in a `demo-rolabox` project, in CI with no
secrets. Rules are deployed only from the repo with `npm run deploy:rules -- --project <id>`, which
runs the tests first; `npm run rules:check` compares the deployed rules before a release.
`.firebaserc` is never committed.

### Sync: per field, last-write-wins

- **Every synced value carries when it changed**: `SyncedValue<T>(value, updatedAt)`, epoch
  milliseconds from the changing device, stored in the same atomic write as the value, locally and
  remotely.
- **`LastWriteWins`** keeps the more recent value per field. A field never set has no value and
  never wins (a new phone can't overwrite the cloud with defaults); a value from before timestamps is
  `Epoch`; on a tie the remote wins. Collections merge item by item with `mergeById`, with
  tombstones for removals. A fixed set of switches, such as the main menu's rows, is a field each.
- **A run** reads the local data, merges it with the remote copy in a Firestore transaction that
  writes back only what the remote lost, and applies the result locally, resolving each field
  against what's stored at that moment, in one atomic update.
- **Preferences** are one document, `users/{uid}/settings/preferences`, a map per field
  `{ value: <enum name>, updatedAt }`. Enum names are never renamed. The device's settings are
  preferences: `:common:userdata` stores them and they sync, so they work without an account. A
  preference that describes this installation and not the user's taste (whether no-account mode was
  chosen, whether episodes may use mobile data) doesn't sync and has no timestamp. The fields, their
  values and their defaults are listed in [`docs/features/settings.md`](../features/settings.md).
  The rules reject unknown values, a timestamp more than a day ahead of the server, one older than
  the stored one, and removed fields.
- **When**: on sign-in, two seconds after local changes settle, and when the app comes to the
  foreground. Each request replaces unique WorkManager work that waits for a connection. Local
  storage is the offline queue. Transient failures retry with backoff. Signing out keeps local data.

### Backup: only what can't be rebuilt

Android backs up an include-list: the preferences' DataStore file and the podcasts' database (with
its `-wal` and `-shm`). The library index, artwork, episode audio, Media3's cache and every SDK's
state are left out: they're rebuilt, downloaded again, or belong to the install. The same list is
used for cloud backup, device transfer and full backup. A restore arrives signed out, and signing in
merges with Firestore as any sign-in does. A preference that is about one phone must be harmless
when restored on another (the audio permission is stored as this install's time, not `true`).

### Deleting an account

From Settings → Account → Delete account, with no server code: the signed-in user
**re-authenticates** (password or Google, through `FirebaseUser.reauthenticate`), then
`SyncRepository.deleteRemoteData(uid)` pauses sync for that user and runs every `Syncer`'s
`deleteRemote(uid)`, then the Auth user is deleted, then Credential Manager is cleared and
`ActivityManager.clearApplicationUserData()` erases everything on the phone and closes the app.
`DeleteAccountUseCase` (`:auth:data:impl`) owns the order. A failure before the Auth user is deleted
keeps the account, with sync paused while the screen is open, and retrying repeats every step safely.
Cloud deletes list from the server and give each write a time limit, so offline is never reported as
done. Only the owner may delete their documents, and sync itself never deletes one.

### App Check guards Firestore and Auth

Release builds install the Play Integrity provider, debug builds the debug provider (a
`debugImplementation` dependency), from `:common:appcheck:impl`'s source sets. `AppCheckInitProvider`
installs it before `Application.onCreate`, with an `initOrder` below `FirebaseInitProvider`, with
automatic refresh off, so a token is fetched only for a request Firestore or Auth already makes.
Enforcement is turned on in the console after the metrics: Firestore first, then Authentication.

## Alternatives considered

- **Product flavors with and without Firebase.** Two apps to build, test and ship, and code split by
  source set; the user can't change their mind without reinstalling.
- **A real Firebase config committed, or none at all.** The first publishes a project; the second
  breaks every fork and CI build.
- **Signed-in users only.** Excludes users who want no account, which the product promises.
- **Asking for the password when Google links to an existing email, or separate accounts.** More
  friction, or the same person with two sets of data.
- **Whole-document last-write-wins, or server-side merges.** The first loses a field changed on
  another phone; the second needs server code, which the Spark plan rules out.
- **A queue of pending operations.** Local storage with timestamps already is one, and it survives
  the process dying.
- **Backing up everything, or nothing.** Restores stale indexes and SDK state, or loses settings and
  follows on a new phone.
- **Deleting the account through a Cloud Function or a web form.** Needs a server or leaves the
  user's phone signed in to a deleted account.
- **App Check with automatic refresh, or as a `ProcessStartTask`.** Refresh sends requests in
  no-account mode; the task set's order is undefined, so sync could start first.

## Consequences

- One build, one CI job with no secrets, and pull requests from forks run everything.
- With the placeholder, sign-in fails. To use accounts, a developer adds their own config (README).
- A new Firebase call outside the sync path isn't covered by any test: reviews check it.
- Two phones can disagree until sync runs, and a clock that's badly wrong can win a field.
- A kind of synced data can't be added without its rules, their tests, and how it's deleted.
- A restored phone signs in again and rebuilds its library index.
- Deleting an account closes the app, and the next launch is a first run.
- An enforced product rejects a developer's debug build until its debug secret is registered.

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
   Firebase request, except the password reset email that the user asks for from the Reset password
   screen (`AuthRepository.sendPasswordResetEmail`), and Crashlytics, which sends what ADR-002
   allows from every user. An App Check token is fetched only as part of a request this rule
   allows. `SyncRunner` runs `Syncer`s only for a signed-in user who hasn't chosen no-account mode,
   and the sync triggers request nothing in no-account mode. Requests that aren't Firebase are made
   in no-account mode and while signed out as they are when signed in: the account choice never
   stops them. Tests cover each.
7. `[convention]` No-account mode can only be chosen while signed out. Every sign-in the user starts
   turns it off before its first Firebase request, and turns it back on if the sign-in fails.
8. `[convention]` Firebase objects that can open a connection (`FirebaseFirestore`) are injected
   through `Provider` or `Lazy`, and are never created in no-account mode. Initializing
   `FirebaseApp` and reading `FirebaseAuth`'s cached user are allowed at any time.
9. `[convention]` Only Firebase products that make requests when our code calls them are used. A
   product that sends data by itself needs a revision of this ADR saying how it stays silent in
   no-account mode, or why it doesn't and what it sends. Crashlytics is the one such product, under
   ADR-002.
10. `[convention]` The start destination is Home when signed in or when no-account mode is chosen,
    and Sign in otherwise. No build setting changes it.
11. `[planned]` (account/02) The choice is called no-account mode: "Use without an account" in the
    UI, `noAccountModeChosen` in the code, and `no_account_mode_chosen` as its stored key. The local
    data source of the preferences moves a stored `offline_mode_chosen` to the new key, and removes
    it, before the choice is first read, with a test. "Offline" is used only for having no
    connection.
12. `[convention]` A request that isn't Firebase never sends anything that identifies the account
    (the uid, the email or an ID token), whether or not the user is signed in.
13. `[enforced]` Any path without a `match` block in `firebase/firestore.rules` is denied, including
    subcollections under `users/{uid}`. The rules tests check this.
14. `[enforced]` A document under `users/{uid}` can be read or written only by the user whose auth
    UID is `{uid}`. The rules tests check this.
15. `[convention]` Each allowed document type has a field allowlist (`hasOnly`) and type and size
    checks for each field, with emulator tests for the allowed and denied cases, added in the same
    PR as the rule.
16. `[convention]` All synced data lives under `users/{uid}`. Shared or top-level collections need a
    revision of this ADR.
17. `[convention]` Rules are changed only in `firebase/firestore.rules`, and deployed from there with
    `npm run deploy:rules`, never edited in the console. Before a release, `npm run rules:check`
    passes against the production project.
18. `[convention]` `.firebaserc` is never committed, just like a real `google-services.json`
    (rule 5).
19. `[convention]` Every synced value carries an `updatedAt` from the device that changed it, stored
    in the same atomic write as the value, in milliseconds.
20. `[convention]` Conflicts are resolved with `LastWriteWins`: per field for records, and per item,
    with tombstones for removals, for collections. Merges run on the device.
21. `[convention]` Applying remote data locally resolves each field or item against what's stored at
    that moment, in the same atomic update as the write.
22. `[convention]` Remote writes happen in a Firestore transaction that merges with the current
    remote data, and write only what changed.
23. `[enforced]` Rules reject a synced field with an unknown value, a timestamp more than a day ahead
    of the server, a timestamp older than the stored one, or a removed field. The rules tests check
    this.
24. `[convention]` Synced enum values are stored by name, and a name is never renamed or reused.
25. `[convention]` `SyncRunner` runs `Syncer`s only for a signed-in user who hasn't chosen no-account
    mode, and the triggers request no work in no-account mode (rule 6). Tests cover both.
26. `[convention]` A set of switches that the user can't add to or remove from, such as the rows of
    the main menu, is a synced field for each switch. `mergeById` is for collections whose items the
    user creates.
27. `[convention]` A preference syncs unless it describes this installation and not the user's
    choice, as no-account mode does. A value that doesn't sync has no timestamp and isn't part of
    what sync reads.
28. `[convention]` The device's settings are preferences: `:common:userdata` stores them, and they
    sync as fields of `users/{uid}/settings/preferences`, unless rule 27 keeps one on the phone. No
    `:device` module stores a setting. The rules tests cover each field as rule 23 says.
29. `[convention]` Firebase's "User account linking" is set to "Link accounts that use the same
    email", in every Firebase project the app uses.
30. `[convention]` Account collisions between providers aren't handled in code: `AuthError` has no
    case for them, and Google sign-in calls `AuthRepository.signIn` as it is.
31. `[convention]` A provider whose emails aren't verified doesn't sign in without a revision of
    this ADR, since account linking relies on the provider's email being verified.
32. `[enforced]` The backup rules are an include-list. `<cloud-backup>`, `<device-transfer>` and
    `<full-backup-content>` include the same paths and have no `<exclude>`. The manifest names both
    files and sets `allowBackup="true"`.
33. `[enforced]` A Room database is included with its `-wal` and `-shm` files, or none of them is.
34. `[enforced]` Every Room database and DataStore file named in the code has a decision: included
    in the backup rules, or in `BackupRulesTest`'s list of what is left out.
35. `[convention]` A preference stored on one phone only, in the backed-up DataStore file, is
    harmless when restored on another phone, or moves to storage that isn't backed up.
36. `[convention]` Nothing an SDK stores, and no file that can be downloaded again, is backed up.
37. `[enforced]` Every `Syncer` implements `deleteRemote(userId)`, which deletes all its data in the
    cloud for that user. The interface requires it.
38. `[convention]` Deleting an account follows the order of Decision: re-authenticate, delete the
    data in the cloud with sync paused, delete the Auth user, then erase the app's data. Nothing on
    the phone is erased before the account is deleted. `DeleteAccountUseCase` is the only caller of
    `SyncRepository.deleteRemoteData` and of the erase.
39. `[convention]` A `:network:api` deletes synced data only from its `Syncer`'s `deleteRemote`. Sync
    itself never deletes a synced document.
40. `[convention]` The cloud side of a delete lists from the server and gives each write a time
    limit, so that offline isn't reported as done.
41. `[enforced]` The security rules allow deleting a document under `users/{uid}` to its owner only.
    The rules tests check each kind, for the owner and for another user.
42. `[convention]` All the user's data in the cloud is a `Syncer`'s data under `users/{uid}`.
    Anything else stored there needs a revision of this ADR saying how it's deleted.
43. `[convention]` The phone's data is erased by Android (`clearApplicationUserData`), never by a
    list of stores in the app. Signing out erases nothing.
44. `[enforced]` The App Check provider is installed with automatic refresh off:
    `installAppCheckProviderFactory` is always called with a second argument of `false`, and
    `setTokenAutoRefreshEnabled` is never called with anything but `false` (detekt
    `AppCheckAutoRefresh`).
45. `[enforced]` Only `:common:appcheck:impl` depends on the App Check SDK, and the debug provider
    (`firebase-appcheck-debug`) is only ever a `debug` dependency. `ModuleRules.kt` fails the build
    otherwise.
46. `[convention]` Release builds install the Play Integrity provider, and debug builds the debug
    provider. The choice is made by `:common:appcheck:impl`'s `debug` and `release` source sets, not
    by a flag.
47. `[convention]` The provider is installed by `AppCheckInitProvider`, before
    `Application.onCreate`, with an `initOrder` below `FirebaseInitProvider`'s. Nothing else installs
    a provider.
48. `[convention]` A product is enforced in the console only after its metrics show the Play build's
    requests verified and few from outdated clients: Firestore first, then Authentication.

**Conformance.** Rule 1 is `enforceNoProductFlavors` in `ModuleRules.kt`, and rule 45 is checked
there too. Rule 5 is the "No Firebase config committed" step in CI. Rules 6, 7 and 25 are covered by
`AuthSyncUserProviderTest`, `SignInUseCaseTest` and `SignUpUseCaseTest` in `:auth:data:impl` and
`SyncTriggersTest` and `SyncRunnerTest` in `:common:sync:impl`; rule 8 by each `:network:impl`'s
test that Firestore is created on first call. Rules 13, 14, 23 and 41 are
`firebase/test/firestore.rules.test.mjs`, run in CI. Rules 32 to 34 are `BackupRulesTest` in `:app`.
Rule 37 is the compiler, and rule 38 is `DeleteAccountUseCaseTest`. Rule 44 is the detekt rule
`AppCheckAutoRefresh`. Rule 11 waits for account/02.
