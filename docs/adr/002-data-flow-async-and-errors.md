# ADR-002: Data flow, async APIs, errors and crash reporting

- **Status:** Accepted
- **Date:** 2026-09-24
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-002 (offline-first data flow), ADR-006
  (async API shape), ADR-007 (typed errors), ADR-029 (sync failures are logged) and ADR-030 (crash
  reporting), with every later revision applied (ADR-000). Rules 1 to 9 keep their former ADR-002
  numbers.

## Context

Rolabox is a player for music files stored on the phone, and for podcasts it downloads. Playing must
never depend on a network connection. Some user data (preferences today; favorites, playlists and
play history later) is synced so it follows the user across devices, but the app must be fully
usable without an account, and the audio files are the user's and never leave the phone.

Two technical facts shape how data is identified:

- **MediaStore IDs are device-local.** They differ between devices and can change after a rescan.
- **Display strings aren't stable identities.** "Artist - Title" breaks on re-tagging, on case and
  "feat." variations, and on a song that's on both an album and a compilation.

Every repository also has to decide how it exposes asynchronous work and how it fails. If each one
decides differently, callers can't tell from a signature whether a function returns once or keeps
updating, which thread it may block, or whether it can fail. Kotlin only has unchecked exceptions, so
nothing in a signature says whether a call throws, and `kotlin.Result` types every error as
`Throwable` while its `runCatching` swallows `CancellationException`.

Finally, failures that happen out of the user's sight have to be visible to the developer. In
November 2026 every sync failed for every user and nothing said why: the reason was in an exception
that the data layer dropped when it turned it into a typed error. Release builds are minified with
R8, and Play's Android vitals has no non-fatal errors and only covers Play installs.

## Decision

### The local database is the single source of truth

Room holds the library and the user's relational data, in one database per part that keeps such
data, inside that part's local sub-part (ADR-001). The UI observes it through `Flow`s exposed by
repositories, and never waits on the network to render.

```
MediaStore ──scan──▶ Room ◀──sync (background)── remote backend (optional)
                      │
                      ▼ observe (Flow)
                 repositories ──▶ UI
                      │
                      ▼ content URI
               audio file, read at playback time
```

- **The library comes from the phone.** Room stores metadata and content URIs, never the audio.
- **Preferences are the exception.** They're key–value settings in DataStore, behind
  `PreferencesStore` in `:common:storage`, which is their source of truth.
- **Writes go to the local database first.** Sync propagates them later, in the background.
- **Only sync talks to the backend.** It pulls remote changes into the local store and pushes local
  ones out. No screen reads from the network directly. The one exception is a podcast directory's
  answers and the feed of a show opened from search: answers the network gives while the user waits,
  never written to the database (ADR-007).
- **Tracks have a portable identity key**: the MusicBrainz recording ID when the tags have one,
  otherwise a normalized artist, album, title, track number and rounded duration. Remote data refers
  to tracks only by this key. IDs are value classes (`TrackId`), so keys and MediaStore IDs can't be
  mixed up.
- **Unmatched references are kept.** A synced reference to a track that isn't on this phone is kept
  and shown as unavailable, since deleting it would erase what the user made on another device.
- **Play history is a log of events**, append-only, merged by union across devices. Aggregates such
  as "most played this month" are derived from it. A synced counter would lose plays.
- **Signing in is optional.** Auth and sync sit behind interfaces. Signed out, sync does nothing and
  every feature still works.

### Async shape: `Flow` for observed state, `suspend` for single operations

```kotlin
fun observeFavorites(): Flow<Either<StorageError, List<Track>>>   // observed, never suspend
suspend fun getTrack(id: TrackId): Either<StorageError, Track>     // single lookup
suspend fun setFavorite(id: TrackId): Either<StorageError, Unit>   // write
```

- Observed state is a non-`suspend` `Flow`, named `observe…` (a parameterless stream may be a
  property). Single lookups (`get…`) and writes are `suspend`.
- Everything is main-safe: repositories switch to the injected dispatcher themselves (`withContext`,
  `flowOn`).
- Repositories return cold flows. ViewModels share them with
  `stateIn(viewModelScope, WhileSubscribed(…), initial)`. `Eagerly` is allowed only for a value
  resolved once that must not be resolved again on resubscription, with a comment saying why.
- Work that must finish whatever the screen does runs in the injected application `CoroutineScope`;
  work that must survive the process runs in WorkManager. `GlobalScope` is never used.

### Typed errors with Arrow `Either`

Every operation that can fail, including observed flows, returns Arrow's `Either` with a specific
sealed error type on the left.

- **Error types live in the `:api` of the part that owns them** (ADR-001), next to the interfaces
  that use them: `StorageError` in `:common:storage:api`, each remote source's error in its own
  `:network:api` (`RemoteError` for sync, `CoverSourceError` for covers). Infrastructure errors share
  no parent type.
- **Area errors wrap infrastructure errors** in a case that holds the cause
  (`PlaylistError.Storage(cause)`), and use cases map them with `withError { }`.
- **The data layer converts exceptions**, and only the specific ones it can name
  (`SQLiteFullException` → `StorageError.Full`), with the `catchNamed` helpers in `:common:util`.
  Anything else is a bug and is left to crash. "Not found" from a source that answered is a `Right`
  with no value.
- **A `Left` in a flow ends that flow.** Retrying is explicit (`retryWhen`, or collecting again).
- **ViewModels fold `Either` into UI state**, and WorkManager work folds it into its `Result`.
  `Either` and domain error types never reach UI state or composables.
- **Code that can't fail doesn't use `Either`**: pure functions, and state read from memory, such as
  `AuthRepository.observeCurrentUser(): Flow<AuthUser?>`.

### Sync failures are logged

Every sync failure is logged to logcat, in every build type, in two places:

- **Why, where the exception is converted.** Each sync `:network:impl` logs with `Log.w`, and the
  exception, every exception it turns into a `RemoteError`, with the backend's code.
- **Which outcome, in the runner.** `SyncRunner` reports every `SyncError` with the outcome it gives
  the run (`Done`, `Retry`, `Failed`) through `SyncFailureLog`.

A line holds error types (through `toString()`, which R8 keeps), backend codes and the SDK's message,
never the user ID, an email or a synced value. Firestore's `NOT_FOUND` becomes
`RemoteError.Rejected`: a missing document reads as an empty snapshot, so `NOT_FOUND` means the
database itself is missing.

### Crash reporting with Crashlytics

Firebase Crashlytics reports crashes, ANRs (Android 11 and later, from `ApplicationExitInfo`) and the
non-fatal errors our code names, **from every user**, signed in or not, with no setting to turn it
off. A report holds a stack trace, the device's state and two random per-install IDs, nothing about
the user's account, library or preferences, so ADR-003's no-account promise still holds.

- **Never sent:** a user ID, custom keys, Crashlytics log lines, any exception's message. No Google
  Analytics, so no breadcrumbs.
- **Non-fatal errors go through `NonFatalReport`** (`:common:util`). Its `kind` is built from names:
  the typed error and the backend's code (`"RemoteError.Rejected PERMISSION_DENIED"`), never a
  field's value, a URI, a path, an ID or a message, so never a data class's `toString()`. The
  implementation records a `ReportedError` whose message is the `kind` and whose stack trace is the
  cause's, copied, without the cause itself.
- **Only what means something is broken is reported**, where the exception becomes a typed error:
  corrupted stored data, a sync the backend rejected, a song the engine couldn't play (not a deleted
  or DRM file), and indexing failures (not a lost permission or a deleted file). Expected outcomes
  such as no connection or a wrong password are not. Adding a kind of report follows the rules and is
  reviewed; it doesn't need a revision of this ADR.
- **`:common:crashreporting:impl` is the only module with the Crashlytics SDK.** It binds
  `NonFatalReport` to Crashlytics in `src/release` and to logcat in `src/debug`. `:common:testing`
  has `FakeNonFatalReport`.
- **Debug builds don't start Crashlytics.** Turning collection off isn't enough, since Crashlytics
  would still store crashes and a release build installed over a debug one would send them. `:app`'s
  debug manifest removes its registrars, and `rolabox.android.application.firebase` sets the
  collection flag from the build type as a second guard. The plugin applies the Crashlytics Gradle
  plugin.
- **Stack traces are readable.** Release keeps `SourceFile` and `LineNumberTable` and uploads its
  mapping file. With the placeholder Firebase config (CI, forks) the upload is off and the build says
  so.

## Alternatives considered

- **Query MediaStore directly, with no database.** It can't store user data, join our tables, or run
  the grouping queries a library needs fast enough.
- **Network-first with an offline cache.** The wrong fit when the files are local and the backend is
  optional, and it puts the network on the render path.
- **Match tracks by display strings or MediaStore ID.** Fragile, or meaningful on one device only.
- **Every read a `Flow`, or every read a `suspend` snapshot.** The first scatters `.first()` calls;
  the second stops the UI updating itself when data changes.
- **Hot `StateFlow`s cached in repositories.** Repositories would manage lifecycles; sharing in the
  ViewModel ties it to the screen that needs it.
- **Exceptions only, or typed errors only for failures the user can act on.** Both bring back
  remembering which functions throw.
- **`kotlin.Result`, a catch-all `Failure`, or our own `Result` type.** The first two say nothing
  about which failures happen (and `runCatching` breaks cancellation); the third rewrites Arrow.
- **A shared sealed parent for infrastructure errors.** Forces storage and network errors into one
  module neither owns, and nothing used the covariance.
- **Arrow's `Raise` with context parameters.** Context parameters aren't stable yet.
- **Silent sync, or logging in debug only.** A failure then costs a debugging session to explain, and
  the failures that matter happen in builds others install.
- **Carrying the exception in `RemoteError`.** Puts an SDK type or free text in an error type, and
  makes error equality depend on a message.
- **Crash reports only from signed-in users.** Misses the Sign in screen and everyone without an
  account, and ties a report to having one.
- **A setting for crash reporting, on or off by default.** One more preference to store and test for
  data that identifies no one; opt-in yields almost no reports.
- **Every `Left` as a non-fatal, or the SDK's exception itself.** The first buries real problems under
  expected outcomes; the second sends messages that can hold the uid, paths or song names.
- **Sentry, or Android vitals only.** A second backend and privacy entry; or no non-fatals at all.

## Consequences

- The app behaves the same in airplane mode, and screens can be tested against a local database with
  no network fakes. Two devices may briefly disagree until sync runs.
- Identity keys need a careful normalization function; changing it later needs a data migration.
- The UI must handle a track that exists only on another device.
- From a signature, a caller knows whether it gets one value or many, whether it can fail and how,
  and that it may call from the main thread. Signatures and call sites are noisier, including simple
  writes; that's accepted.
- Arrow is a dependency of `:common:util`, of the `:api` modules with fallible operations, and of
  the data layer and features. It's pure Kotlin, so `:api` modules stay JVM modules.
- Fakes in each part's `:testing` must be able to return `Left`, so tests cover error paths.
- A failed sync explains itself in logcat. Offline devices log an `UNAVAILABLE` warning on each run.
- Crashes, ANRs on Android 11+ and the named non-fatals from every release user reach Crashlytics,
  readable through each release's mapping file. ANRs on Android 10 aren't reported. A non-fatal says
  what failed and where, not the SDK's reason; logcat still has the reason.
- The privacy policy and Play's Data safety form declare crash logs and diagnostics, from every user,
  not optional. Under GDPR the installation IDs and IP address are personal data, collected on the
  ground that crash reporting keeps the app working.
- Debug builds and instrumented tests send and store nothing. Checking a report arrives takes a
  release build, and a bug in `CrashlyticsNonFatalReport` only shows there.

## Rules

1. `[convention]` UI and ViewModels read data only through repositories backed by the local
   database (or DataStore for preferences), never from a network source. A podcast directory's
   answers, and a show opened from search, are the one exception (ADR-007).
2. `[convention]` User actions write to the local database first. Sync propagates the change later.
3. `[convention]` Only the sync mechanism talks to the remote backend.
4. `[convention]` Remote data refers to tracks by their portable identity key, never by MediaStore
   ID or display strings.
5. `[convention]` Track IDs are value classes, never raw `String`s or `Long`s, in domain and
   repository signatures.
6. `[convention]` Audio files are never uploaded or copied into the database.
7. `[convention]` Synced references to tracks that aren't present locally are kept, not deleted.
8. `[convention]` Play history is stored as append-only events, and aggregates are derived from them.
9. `[convention]` Every feature works while the user is signed out.
10. `[enforced]` No `suspend` function returns a `Flow` (detekt `SuspendFunWithFlowReturnType`).
11. `[convention]` Observed state is a non-`suspend` `Flow`. Single lookups and writes are `suspend`
    functions.
12. `[convention]` `Flow`-returning functions are named `observe…`. Single lookups are named `get…`.
13. `[convention]` Repository and use case functions are main-safe. They switch to an injected
    dispatcher internally.
14. `[convention]` Repositories return cold flows. ViewModels share them with `stateIn` and
    `WhileSubscribed`. A ViewModel may use `Eagerly` for a value that is resolved once and must not
    be resolved again when the screen resubscribes, and says why in a comment.
15. `[convention]` Work that must outlive a screen runs in the injected application scope or in
    WorkManager.
16. `[enforced]` `GlobalScope` is never used (detekt `GlobalCoroutineUsage`).
17. `[convention]` Repository and use case functions that can fail return `Either<E, T>`
    (`suspend`) or `Flow<Either<E, T>>` (observed).
18. `[convention]` `E` is a specific sealed error type, declared in the `:api` of the part that owns
    it. It's never `Throwable`, `Exception`, `Any`, `String`, or a catch-all type such as `Failure`.
19. `[convention]` Area errors wrap infrastructure errors in a case that holds the cause. They don't
    inherit from them.
20. `[convention]` The data layer converts only specific, named exceptions. Nothing catches
    `Throwable` or `Exception` in general.
21. `[enforced]` `CancellationException` is never swallowed (detekt
    `SuspendFunSwallowedCancellation`).
22. `[convention]` `kotlin.Result` and `runCatching` are not used in production code.
23. `[convention]` Errors aren't discarded: no `getOrNull()` or `getOrElse { default }` that ignores
    the error case without a comment explaining why.
24. `[convention]` ViewModels fold `Either` into UI state. `Either` and domain error types don't
    appear in UI state classes or composables.
25. `[enforced]` `SyncRunner` reports every `SyncError` a `Syncer` returns to `SyncFailureLog`, with
    the run's outcome. `SyncRunnerTest` checks this.
26. `[convention]` Each sync `:network:impl` logs, with `Log.w` and the exception, every exception it
    converts into a `RemoteError`, at the place where it converts it.
27. `[convention]` A sync log line never holds the user ID, an email, or a synced value.
28. `[convention]` Sync logs are on in every build type.
29. `[convention]` Crashlytics is used for every user, whatever their account state, with no setting
    to turn it off. ADR-003 names it as an exception to its rule against Firebase requests without
    an account.
30. `[enforced]` Only `:common:crashreporting:impl` depends on the Crashlytics SDK, and
    `ModuleRules.kt` fails the build otherwise. Nothing else calls Crashlytics.
31. `[convention]` Nothing sets a Crashlytics user ID, custom key or log line, and the Google
    Analytics SDK isn't added.
32. `[convention]` Non-fatal errors are reported only through `NonFatalReport`. Its `kind` names the
    typed error and the backend's code, and never holds a field's value, a URI, a path, an ID or an
    exception's message.
33. `[enforced]` The recorded `ReportedError` holds the `kind` as its message and the cause's stack
    trace, and neither the cause's message nor its causes. `ReportedErrorTest` checks this.
34. `[convention]` A non-fatal error is reported where the exception becomes a typed error, and only
    when it means something is broken. Expected outcomes are not reported. Each site's tests check,
    with `FakeNonFatalReport`, what's reported and what isn't.
35. `[enforced]` Debug builds don't start Crashlytics: `:app`'s debug manifest removes its
    registrars, and debug binds `NonFatalReport` to logcat. Its collection flag is off in `debug` and
    on in `release`, set only by `rolabox.android.application.firebase`. `NoCrashlyticsInDebugTest`
    in `:app`'s instrumented tests and `CrashReportingTest` in `build-logic` check it.
36. `[convention]` The release build keeps `SourceFile` and `LineNumberTable`
    (`app/src/main/keepRules/crash-reporting.keep`), and uploads its mapping file whenever it's built
    with a real Firebase config. With the placeholder, the upload is off and the build says so.
    `CrashReportingTest` checks when the upload is on.
37. `[convention]` The Crashlytics Gradle plugin is applied only through
    `rolabox.android.application.firebase`.
