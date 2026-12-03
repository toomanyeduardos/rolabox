<div align="center">

# r<img src="docs/images/vinyl.svg" height="30" alt="o">labox

**A music player for the music you actually own.**

Offline first, account optional, and dressed like the hi-fi you wanted in the early 2000s.

[![CI](https://github.com/toomanyeduardos/rolabox/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/toomanyeduardos/rolabox/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
![Min SDK](https://img.shields.io/badge/minSdk-29-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

<a href="https://play.google.com/store/apps/details?id=com.eduardoflores.rolabox"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="80" alt="Get it on Google Play"></a>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/main-menu_Dark.png">
  <img src="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/main-menu_Light.png" width="200" alt="The main menu: Now Playing, Music, Podcasts, Shuffle Songs and Settings, over the click wheel">
</picture>
&nbsp;
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/songs-u2-best-of_Dark.png">
  <img src="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/songs-u2-best-of_Light.png" width="200" alt="The songs of U2's The Best of 1990-2000, with Even Better Than the Real Thing highlighted">
</picture>
&nbsp;
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://github.com/user-attachments/assets/2314787b-a41a-443e-870d-bb5cf1a786aa">
  <img src="https://github.com/user-attachments/assets/8687d3c9-da42-475c-8932-22be45417966" width="200" alt="Now Playing: Even Better Than the Real Thing by U2, track 1 of 16, with the album's cover">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/show-the-daily_Dark.png">
  <img src="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/show-the-daily_Light.png" width="200" alt="The Daily's episodes, newest first, with Want to Enjoy Music More? Go For a Run. highlighted">
</picture>
&nbsp;
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://github.com/user-attachments/assets/7cda9e91-b138-4e5d-85b3-9b889549eff4">
  <img src="https://github.com/user-attachments/assets/126ac55b-6785-45a9-b40e-1eb619297575" width="200" alt="Now Playing: an episode of The Daily, with its artwork">
</picture>
&nbsp;
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/settings_Dark.png">
  <img src="https://media.githubusercontent.com/media/toomanyeduardos/rolabox/main/docs/images/readme/settings_Light.png" width="200" alt="Settings: Shuffle, Repeat, Clicker, Theme, Online Artwork, Main Menu, Podcasts, About and Account">
</picture>

*Rendered by Paparazzi from the app's own screens, in light or dark to match your GitHub theme ([ADR-039](docs/adr/039-store-and-readme-screenshots.md)). Album and show artwork belongs to its owners and isn't part of this repository.*

</div>

---

## What is Rolabox?

Rolabox is an Android music player for your own audio files. No catalog, no subscription, no
algorithm. It works fully offline, and an account is something you can add, not something you
need.

It also has a look: brushed aluminum, a backlit LCD status bar, and a spinning record in the
wordmark. Think of a hardware player, not a streaming app.

Pick an artist, an album or a podcast with the wheel, and press play. Rolabox indexes the audio
files on your phone, plays them with shuffle and repeat, finds covers that your files are missing,
and follows, downloads and plays podcasts. Everything works without an account; with one, your
settings and the podcasts you follow sync between devices, and you can delete the account and its
data from the app.

## How it behaves

- **You choose whether to have an account on first launch.** The app opens on *Sign in*, where you
  can sign in with email and password, continue with Google, create an account, or tap **Use
  without an account**. Rolabox remembers the choice, and opens straight on the device's main menu from then on
  ([ADR-008](docs/adr/008-one-app-with-an-optional-account.md)).
- **No account means nothing in the cloud.** In no-account mode the app never talks to Firebase
  Authentication or Firestore: nothing is stored in the cloud and nothing syncs. It's a choice that
  belongs to the device, not a separate build. It isn't a way to stay off the network: crash reports
  still go to Crashlytics, with nothing that identifies you
  ([ADR-030](docs/adr/030-crash-reporting.md)), missing covers are still downloaded from the Cover
  Art Archive unless the Online Artwork setting is off
  ([ADR-027](docs/adr/027-artwork-from-the-internet.md)), and podcasts are searched in Apple's
  directory and fetched from their publishers ([ADR-031](docs/adr/031-podcasts.md)).
- **Your data lives on your phone first.** The local database is the single source of truth. The
  UI reads local data, and sync happens in the background when you're signed in
  ([ADR-002](docs/adr/002-offline-first-data-flow.md)).
- **Signed in, your preferences follow you.** Preferences such as the theme (light, dark or
  system) and the accent color (blue, green, purple or pink) sync across devices through
  Firestore, field by field, with the latest change winning
  ([ADR-011](docs/adr/011-preferences-sync.md)).
- **One account per email.** Signing in with Google and with a password for the same email lands in
  the same account, linked automatically ([ADR-013](docs/adr/013-account-linking.md)).
- **Forgot your password?** Reset it by email, with a resend cooldown so nobody gets spammed.
- **Only you can read your data.** Firestore security rules limit each user to their own document,
  and they're tested against the emulator on every CI run
  ([ADR-010](docs/adr/010-firestore-security-rules.md)).
- **The wheel drives everything.** Turn it to move through a list, press the center to open a row,
  and MENU goes back one screen ([ADR-018](docs/adr/018-device-navigation.md)). When a screen needs
  text, such as a podcast search, the phone's keyboard opens over the wheel
  ([ADR-032](docs/adr/032-typing-on-the-device.md)).
- **Podcasts without a podcast service.** Shows are found in Apple's directory, their feeds are read
  on the phone, and episodes download before they play. Signed in, the shows you follow sync too
  ([ADR-031](docs/adr/031-podcasts.md)).
- **Delete your account whenever you like.** Settings → Account deletes your synced data, then the
  account, then the app's data on the phone
  ([ADR-037](docs/adr/037-deleting-an-account.md)). Without the app, the
  [account deletion page](https://toomanyeduardos.github.io/rolabox/delete-account/) says how to ask
  by email.

## Tech stack

| | |
| --- | --- |
| **Language** | Kotlin 2.4, coroutines and `Flow` |
| **UI** | Jetpack Compose, Material 3, a custom design system ([ADR-015](docs/adr/015-design-system-owns-visual-language.md)) |
| **Navigation** | Jetpack Navigation 3 ([ADR-012](docs/adr/012-navigation.md)) |
| **Dependency injection** | Hilt ([ADR-005](docs/adr/005-hilt-dependency-injection.md)) |
| **Errors** | Arrow `Either` with typed errors ([ADR-007](docs/adr/007-error-handling.md)) |
| **Storage** | DataStore for preferences, Room for the library index, found through MediaStore ([ADR-024](docs/adr/024-library-index.md)), and Room for the podcasts ([ADR-031](docs/adr/031-podcasts.md)) |
| **Playback** | Media3: ExoPlayer and `MediaSession`, in a `MediaSessionService` ([ADR-023](docs/adr/023-playback-engine.md)), and its `DownloadManager` for episodes ([ADR-031](docs/adr/031-podcasts.md)) |
| **Podcasts** | Apple's iTunes Search API for the directory, RSS feeds read with the platform's `XmlPullParser`, OkHttp ([ADR-031](docs/adr/031-podcasts.md)) |
| **Accounts and sync** | Firebase Auth, Cloud Firestore, Credential Manager, WorkManager |
| **Build** | Gradle with convention plugins in `build-logic` ([ADR-004](docs/adr/004-convention-plugins.md)) |
| **Quality** | ktlint (with Compose rules), detekt, Android Lint, Paparazzi screenshot tests, Robolectric for the player on the JVM |
| **Targets** | minSdk 29, targetSdk 37 |

## Getting started

There is one app ([ADR-008](docs/adr/008-one-app-with-an-optional-account.md)). It always includes Firebase
and the account features, and using it without an account is a choice the user makes in the app,
not a build variant.
A fresh clone builds and runs with no setup:

```bash
./gradlew assembleDebug
```

Install it on a connected device or emulator with `./gradlew installDebug`, or run the `app`
configuration in Android Studio.

> [!TIP]
> Install [Git LFS](https://git-lfs.com/) before you clone (`brew install git-lfs && git lfs install`).
> The screenshot goldens live there, and without it you get text pointer files instead of images.

With no setup, the build uses the committed placeholder Firebase config,
[`app/google-services.placeholder.json`](app/google-services.placeholder.json). It points at
`demo-rolabox`, which isn't a real Firebase project, so the app works without an account, but sign-in
and sync fail. The build says so when it uses the placeholder.

### Building with Firebase

`google-services.json` isn't checked in, but not because it's secret. It ships inside every APK, so
anyone can read the project ID and API key, and the repo assumes they have. It's left out so that
clones and forks don't build against the maintainer's Firebase project and quota without noticing.
What actually protects the data is the [Firestore security rules](#firestore-security-rules). To use
sign-in and sync, use your own Firebase project:

1. In the [Firebase console](https://console.firebase.google.com/), create a project (or open an
   existing one) and add an Android app with the package name `com.eduardoflores.rolabox`.
2. Enable the sign-in providers you want under **Authentication**.
3. Download `google-services.json` and save it as `app/google-services.json`. It's git-ignored, and
   CI fails if it's ever committed. That's the only place it's read from: the build fails if it
   finds one under `app/src/`.
4. Build as usual. When `app/google-services.json` exists, the build uses it instead of the
   placeholder.

When you create the Firestore database in your project, start it in **production mode** (deny
all), not test mode, then deploy the rules below.

### App Check

Requests to Firestore and Authentication carry a Firebase App Check token
([ADR-048](docs/adr/048-app-check.md)). Release builds get it from Play Integrity, which passes only
the app installed from Google Play. Debug builds use App Check's debug provider. The first time a
debug build signs in or syncs, it logs a secret: filter logcat on `DebugAppCheckProvider`, and add
the secret under **App Check → Apps → Manage debug tokens** in your Firebase project. Until you do,
a debug build is rejected by any product you enforce App Check on. Without enforcement, nothing
changes. No token is ever fetched in no-account mode.

### Crash reporting

Release builds report crashes, ANRs and a short list of non-fatal errors to Firebase Crashlytics,
from every user, with nothing that identifies them
([ADR-030](docs/adr/030-crash-reporting.md)). Debug builds send nothing. To see reports from your
own release builds, open **Crashlytics** in your Firebase project. A release build with
`app/google-services.json` uploads its mapping file, so stack traces are readable. With the
placeholder, the upload is skipped and the build says so.

### Firestore security rules

The Firebase config is public, so the rules in
[`firebase/firestore.rules`](firebase/firestore.rules) are the real protection
([ADR-010](docs/adr/010-firestore-security-rules.md)): a signed-in user can only read and write
`users/{their uid}` (their preferences and their podcast follows), writes are checked against a field allowlist with type and size limits, and
everything else is denied.

The rules are tested against the Firestore emulator, using a `demo-rolabox` project that needs no
Firebase project or credentials. You need Node 22+ and a JDK 21+ (for the emulator):

```bash
cd firebase && npm ci && npm test
```

To deploy them to your own project (never edit rules in the console):

```bash
cd firebase && npm run deploy:rules -- --project <your-project-id>
```

It runs the tests first and deploys only if they pass. To check that a project's deployed rules are
the repo's, run `npm run rules:check -- --project <your-project-id>` (it uses your `firebase login`
account). The release steps are in [`docs/releasing.md`](docs/releasing.md).

## Releasing

Releases are signed with an upload key that lives outside the repo, and Google holds the app signing
key through Play App Signing, so a lost upload key can be replaced. The build derives `versionCode`
from a semver `rolabox.versionName=MAJOR.MINOR.PATCH`
([ADR-035](docs/adr/035-release-signing-and-versioning.md)). Without the signing values, a release
build is signed with the debug key and says so.

A release is cut by pushing a tag, such as `v1.1.0`, on `main`. The tag is the version: the
[Release workflow](.github/workflows/release.yml) checks that it's greater than every earlier tag,
builds the signed bundle with that version, using the upload key and the Firebase config from
secrets of a GitHub environment that only `v*` tags can use, and puts the bundle on a draft GitHub
release. Then it opens a PR that brings `gradle.properties` up to the tag, so the version is never
edited by hand ([ADR-047](docs/adr/047-release-builds-from-tags.md)). The rest of CI uses no
secrets. [`docs/releasing.md`](docs/releasing.md) has the one-time setup, the steps of each
release, the store screenshots, and what to do if the upload key is lost.

## Architecture

Rolabox is a layered, offline-first, multi-module app: UI → domain → data, with the domain layer
owning the repository interfaces ([ADR-001](docs/adr/001-layered-architecture.md)), `Flow` for
observed state and `suspend` for one-off operations
([ADR-006](docs/adr/006-async-api-shape.md)), and module boundaries that the build itself enforces.

### Decisions

Every architectural choice is written down as an
[Architecture Decision Record](docs/adr/README.md): the context, the alternatives, the trade-offs,
and the rules that follow. Most rules are enforced by the build or by tests, not just by review.

| ADR | Decision |
| --- | --- |
| [000](docs/adr/000-record-architecture-decisions.md) | Record architecture decisions |
| [001](docs/adr/001-layered-architecture.md) | Layered architecture with a domain layer that owns the repository interfaces |
| [002](docs/adr/002-offline-first-data-flow.md) | Offline-first data flow with the local database as the single source of truth |
| [003](docs/adr/003-module-boundaries.md) | Module boundaries and dependency rules |
| [004](docs/adr/004-convention-plugins.md) | Share build configuration through convention plugins |
| [005](docs/adr/005-hilt-dependency-injection.md) | Use Hilt for dependency injection |
| [006](docs/adr/006-async-api-shape.md) | Async API shape: `Flow` for observed state, `suspend` for single operations |
| [007](docs/adr/007-error-handling.md) | Typed errors with Arrow `Either` for every fallible operation |
| [008](docs/adr/008-one-app-with-an-optional-account.md) | One app with Firebase built in, and an optional account |
| [009](docs/adr/009-ui-bound-sdks.md) | SDK steps that need an Activity live in the UI, and only their results cross the `:api` |
| [010](docs/adr/010-firestore-security-rules.md) | Firestore for synced data, with per-user security rules tested against the emulator |
| [011](docs/adr/011-preferences-sync.md) | Sync preferences through Firestore, field by field, with last-write-wins |
| [012](docs/adr/012-navigation.md) | Navigation with Jetpack Navigation 3, with the back stacks owned by `:app` |
| [013](docs/adr/013-account-linking.md) | One account per email, with Google and password sign-in linked automatically |
| [014](docs/adr/014-area-ui-modules.md) | Area UI modules for SDK steps and shared UI, `:core:<area>:ui` |
| [015](docs/adr/015-design-system-owns-visual-language.md) | The design system is the only home of Rolabox's visual language |
| [016](docs/adr/016-screenshot-testing.md) | Screenshot tests with Paparazzi, run on the JVM with goldens in Git LFS |
| [017](docs/adr/017-accessibility.md) | Accessibility is an architectural rule, starting with large text |
| [018](docs/adr/018-device-navigation.md) | Device navigation: a linear screen stack driven by the wheel |
| [019](docs/adr/019-device-host-module.md) | The device is a host module, `:core:device`, that receives its screens from `:app` |
| [020](docs/adr/020-modules-by-product-area.md) | Modules grouped by product area, with the device assembling its own screens |
| [021](docs/adr/021-data-flow-through-layers.md) | Every layer is reached through an abstraction, from the screen to the data source |
| [022](docs/adr/022-data-source-sub-parts.md) | A data part's local and network sides are sub-parts, and the part that owns synced data syncs it |
| [023](docs/adr/023-playback-engine.md) | Playback with Media3, in a session service that the playback area owns |
| [024](docs/adr/024-library-index.md) | The library index: MediaStore finds the files, and Rolabox's own database is what the device reads |
| [025](docs/adr/025-process-start-tasks.md) | Parts run work at process start through a set in `:common:util`, which `:app` runs |
| [026](docs/adr/026-artwork.md) | Artwork is a reference in the library, loaded from MediaStore's thumbnail of the song, with no image library |
| [027](docs/adr/027-artwork-from-the-internet.md) | Covers missing from the phone are downloaded from the Cover Art Archive, in WorkManager, and kept as the user's data |
| [028](docs/adr/028-shuffle-and-repeat.md) | Shuffle and repeat are two settings that the queue follows, in Media3's own modes |
| [029](docs/adr/029-sync-failures-are-logged.md) | Sync failures are logged, with the backend's reason where the exception is converted |
| [030](docs/adr/030-crash-reporting.md) | Crashlytics reports crashes, ANRs and named non-fatal errors from every user, with nothing that identifies them |
| [031](docs/adr/031-podcasts.md) | Podcasts: Apple's directory, feeds read on the phone, downloads in playback's Media3 cache, and follows synced per show |
| [032](docs/adr/032-typing-on-the-device.md) | Typing on the device: the phone's keyboard over the wheel, into a field that is a row of the display |
| [033](docs/adr/033-shared-firestore-module.md) | Firestore is provided once, by `:common:firestore`, which also turns its errors into `RemoteError` |
| [034](docs/adr/034-plain-http-for-podcasts.md) | Plain HTTP is allowed for podcast feeds, images and audio, tried as HTTPS first, and HTTPS is forced for every service Rolabox talks to |
| [035](docs/adr/035-release-signing-and-versioning.md) | Releases are signed with an upload key kept outside the repo, Google holds the app signing key, and the version comes from one semver property |
| [036](docs/adr/036-android-backup.md) | Android backs up only the preferences and the podcasts' database, by an include-list, the same for cloud backup and device transfer |
| [037](docs/adr/037-deleting-an-account.md) | Deleting an account: the signed-in user re-authenticates, each `Syncer` deletes its data in the cloud, then the account, then Android erases the app's data |
| [038](docs/adr/038-public-web-pages.md) | Rolabox's public web pages are static files in `site/`, deployed to GitHub Pages, and the privacy policy changes with the code it describes |
| [039](docs/adr/039-store-and-readme-screenshots.md) | Store and README screenshots are rendered by Paparazzi at the device's resolution, on demand, apart from the goldens |

### Modules

Modules are grouped by product area ([ADR-020](docs/adr/020-modules-by-product-area.md)): `:auth`
decides whether the user may reach the device, `:device` is the music player, and `:common` is what
both share. An area is made of parts, and a part is split into an `:api` module (a JVM module with
interfaces, models and error types, or the keys and entry contract of its screens), an `:impl`
module (the implementation and its Hilt bindings, or the screens and their ViewModels) and, when
there is something to fake, a `:testing` module.

| Module | Purpose |
| --- | --- |
| `:app` | Application shell and composition root: entry point, app identity, the app stack, and the place where the two areas meet |
| `:auth:data:api` | Authentication API: `AuthRepository`, `AuthUser`, `AuthError`, and the sign-in, sign-up and start-destination use cases |
| `:auth:data:impl` | Authentication with Firebase, the use cases' implementations, and who sync runs for |
| `:auth:data:testing` | `FakeAuthRepository` and the fake use cases |
| `:auth:ui:api` | The keys and entry contract of the auth screens, and `SignInConfig` |
| `:auth:ui:impl` | Sign in, Create account and Reset password, and the sign-in provider steps (Google) |
| `:auth:settings:impl` | The account section of the device's settings |
| `:device:host` | The device's mechanism: the screen stack inside the display, wheel event routing, and the contract device screens use |
| `:device:ui:api` | The device's keys and entry contract |
| `:device:ui:impl` | The device's assembly: its entries, the main menu, what each exit opens, the playback handlers |
| `:device:library:api` | The music library's API: `LibraryRepository`, `ArtworkRepository`, `LibraryStatus`, `Artist`, `Album`, `Song`, `LibraryError` |
| `:device:library:impl` | The repository over the index, the scanner and its triggers, the grouping, and the download of missing covers in WorkManager |
| `:device:library:testing` | `FakeLibraryRepository`, fakes of the local and network sources, and the generated audio fixtures (see [Test audio](#test-audio)) |
| `:device:library:local:api` | The library's local sources as interfaces: the index, the audio files, and the record of downloaded covers |
| `:device:library:local:impl` | The index in Room, the MediaStore queries, the downloaded covers, and the manifest with the audio permission |
| `:device:library:network:api` | The library's network source as an interface: covers missing from the phone |
| `:device:library:network:impl` | That source over OkHttp: MusicBrainz's search and the Cover Art Archive ([ADR-027](docs/adr/027-artwork-from-the-internet.md)) |
| `:device:playback:api` | Playback's API: `PlaybackController`, `PlaybackState`, the queue's models, episode downloads and the network they wait for, `PlaybackError` ([ADR-023](docs/adr/023-playback-engine.md)) |
| `:device:playback:impl` | Media3: the `PlaybackService` and its session, the queue and play orders, resuming, and episode downloads in a `dataSync` service, HTTPS first ([ADR-023](docs/adr/023-playback-engine.md), [ADR-031](docs/adr/031-podcasts.md), [ADR-034](docs/adr/034-plain-http-for-podcasts.md)) |
| `:device:playback:testing` | `FakePlayback`, `FakeItemDownloads`, `FakeEpisodeNetwork`, `FakePlaybackLocalDataSource` |
| `:device:playback:ui:api` | The key and entry contract of Now Playing |
| `:device:playback:ui:impl` | Now Playing and its ViewModel |
| `:device:playback:local:api` | Playback's local source as an interface: the point to resume from |
| `:device:playback:local:impl` | That point on `PreferencesStore`: on the phone, and never synced |
| `:device:podcasts:api` | The podcasts' API: shows, owners, episodes, their repositories, `PodcastDirectory`, `EpisodeProgressRepository`, `PodcastArtworkRepository`, `PodcastError` ([ADR-031](docs/adr/031-podcasts.md)) |
| `:device:podcasts:impl` | The repositories over the database, the directory, the follow check and the artwork download in WorkManager, and the `Syncer` of follows |
| `:device:podcasts:testing` | Fakes of the podcasts' API and of its local and network sources |
| `:device:podcasts:local:api` | The podcasts' local sources as interfaces: the database and the artwork files |
| `:device:podcasts:local:impl` | The podcasts' Room database, and the artwork files |
| `:device:podcasts:network:api` | The podcasts' network sources as interfaces: the directory, the feeds, the images and the follows |
| `:device:podcasts:network:impl` | Apple's directory and the images over OkHttp, the feeds with `XmlPullParser`, the follows over Firestore |
| `:device:podcasts:ui:api` | The keys and entry contract of the podcast screens: Podcasts, Owner, Show, Episode, Search |
| `:device:podcasts:ui:impl` | The podcast screens and their ViewModels |
| `:device:music:ui:api` | The keys and entry contract of the music screens: Music, Artists, an artist's albums, songs |
| `:device:music:ui:impl` | The music screens and their ViewModels, on the library's data |
| `:device:settings:api` | The keys of the settings screens, the slots of the settings list, and the contract of a contributed section |
| `:device:settings:impl` | The settings screens in the display: Settings, Main Menu and About |
| `:common:util` | Coroutine dispatchers and scopes, helpers that turn exceptions into typed errors, and `ProcessStartTask` |
| `:common:designsystem` | The visual language: theme, shared composables, the device's parts, and the screenshot harnesses in its test fixtures ([ADR-016](docs/adr/016-screenshot-testing.md), [ADR-039](docs/adr/039-store-and-readme-screenshots.md)) |
| `:common:appcheck:impl` | Installs Firebase App Check at process start, Play Integrity in release and the debug provider in debug, with tokens fetched only when Firestore or Auth is called ([ADR-048](docs/adr/048-app-check.md)) |
| `:common:crashreporting:impl` | Crashlytics, the only module that depends on it: crashes, ANRs and the named non-fatal errors that `:common:util`'s `NonFatalReport` sends, with nothing that identifies the user ([ADR-030](docs/adr/030-crash-reporting.md)) |
| `:common:firestore` | The one provider of `FirebaseFirestore`, and the conversion of its exceptions to `RemoteError`, for `:network:impl` modules ([ADR-033](docs/adr/033-shared-firestore-module.md)) |
| `:common:testing` | Test-only: Hilt test runner, `MainDispatcherRule` |
| `:common:storage:api` | Local storage API: `PreferencesStore` (key-value settings), `StorageError` |
| `:common:storage:impl` | `PreferencesStore` backed by DataStore |
| `:common:storage:testing` | `FakePreferencesStore` |
| `:common:sync:api` | Sync API: `SyncRepository`, `SyncUserProvider`, `Syncer`, `SyncError`, `SyncedValue`, `LastWriteWins` |
| `:common:sync:impl` | Sync's mechanism: triggers, WorkManager and the runner of every `Syncer`, never in no-account mode |
| `:common:sync:testing` | `FakeSyncRepository`, `FakeSyncUserProvider`, `FakeLastWriteWins` |
| `:common:userdata:api` | User preferences API: `UserDataRepository`, `UserData`, `SyncedPreferences` |
| `:common:userdata:impl` | User preferences, read from the local side, and the `Syncer` of the preferences |
| `:common:userdata:testing` | `FakeUserDataRepository`, `FakePreferencesLocalDataSource`, `FakePreferencesNetworkDataSource` |
| `:common:userdata:local:api` | The preferences as stored on the device: `PreferencesLocalDataSource` ([ADR-022](docs/adr/022-data-source-sub-parts.md)) |
| `:common:userdata:local:impl` | The stored format over `PreferencesStore`: keys, timestamps, the atomic apply |
| `:common:userdata:network:api` | The preferences in the cloud: `PreferencesNetworkDataSource` |
| `:common:userdata:network:impl` | The preferences' Firestore mapping and transaction |

### Dependency rules

The full set of rules, and the reasoning behind them, is in [ADR-020](docs/adr/020-modules-by-product-area.md). These are enforced by the build (see `build-logic/.../ModuleRules.kt`); breaking one fails configuration with an error naming the rule.

- `:common:*` modules depend only on `:common:*` modules.
- No `:device` module depends on an `:auth` module.
- The only `:auth` module that depends on a `:device` module is `:auth:settings:impl`, and it depends only on `:device:settings:api`.
- Only `:app` depends on `:impl` modules.
- An `:impl` depends only on `:api` modules, `:common:util` and `:common:designsystem`, a `:device` `:impl` also on `:device:host`, and a `:network:impl` also on `:common:firestore`.
- An `:api` is a JVM module with no Android dependencies and no Hilt, and depends only on other `:api` modules and `:common:util`.
- Testing modules (`:common:testing` and every `:testing`) are only used from test configurations.
- `:device:host` depends only on `:common:designsystem` and `:common:util`, and only `:device` `:impl` modules depend on it.
- `:app`'s code uses only `:auth:data:api`, `:auth:ui:api`, `:device:ui:api` and `:common` modules, besides listing every `:impl`. Its tests may also name the `:api` of a part whose assembly they assert.
- A part's `:local:api` and `:network:api` are used only by the part's `:impl` and `:testing`, and by the sub-part's own `:impl` ([ADR-022](docs/adr/022-data-source-sub-parts.md)).
- Firestore is a dependency of `:network:impl` modules and `:common:firestore` only, and only `:network:impl` modules depend on `:common:firestore` ([ADR-033](docs/adr/033-shared-firestore-module.md)).
- Media3 is a dependency of `:device:playback:impl` only ([ADR-023](docs/adr/023-playback-engine.md)).
- Room and SQLite are dependencies of `:local:impl` modules only ([ADR-024](docs/adr/024-library-index.md)).
- No `:common:sync` module depends on a `:common:userdata` module.

Every step from a screen to a data source depends on an abstraction ([ADR-021](docs/adr/021-data-flow-through-layers.md)), and detekt checks two parts of that: an `:api` module declares no class whose name ends in `UseCase` or `Repository`, since those are interfaces there, and no composable function takes or creates a `…ViewModelImpl`. detekt also keeps MediaStore inside `:device:library:local:impl`, the only module that finds the music on the phone ([ADR-024](docs/adr/024-library-index.md)).

There is no shared model module: each type lives in the `:api` of the part that owns it.

### Module graph

Generated from the build. After changing module dependencies, regenerate with `./gradlew moduleGraph`.

<details>
<summary>Show the module graph</summary>

<!-- module-graph:start -->
```mermaid
graph TD
    app[":app"]
    auth_data_api[":auth:data:api"]
    auth_data_impl[":auth:data:impl"]
    auth_data_testing[":auth:data:testing"]
    auth_settings_impl[":auth:settings:impl"]
    auth_ui_api[":auth:ui:api"]
    auth_ui_impl[":auth:ui:impl"]
    common_appcheck_impl[":common:appcheck:impl"]
    common_crashreporting_impl[":common:crashreporting:impl"]
    common_designsystem[":common:designsystem"]
    common_firestore[":common:firestore"]
    common_storage_api[":common:storage:api"]
    common_storage_impl[":common:storage:impl"]
    common_storage_testing[":common:storage:testing"]
    common_sync_api[":common:sync:api"]
    common_sync_impl[":common:sync:impl"]
    common_sync_testing[":common:sync:testing"]
    common_testing[":common:testing"]
    common_userdata_api[":common:userdata:api"]
    common_userdata_impl[":common:userdata:impl"]
    common_userdata_local_api[":common:userdata:local:api"]
    common_userdata_local_impl[":common:userdata:local:impl"]
    common_userdata_network_api[":common:userdata:network:api"]
    common_userdata_network_impl[":common:userdata:network:impl"]
    common_userdata_testing[":common:userdata:testing"]
    common_util[":common:util"]
    device_host[":device:host"]
    device_library_api[":device:library:api"]
    device_library_impl[":device:library:impl"]
    device_library_local_api[":device:library:local:api"]
    device_library_local_impl[":device:library:local:impl"]
    device_library_network_api[":device:library:network:api"]
    device_library_network_impl[":device:library:network:impl"]
    device_library_testing[":device:library:testing"]
    device_music_ui_api[":device:music:ui:api"]
    device_music_ui_impl[":device:music:ui:impl"]
    device_playback_api[":device:playback:api"]
    device_playback_impl[":device:playback:impl"]
    device_playback_local_api[":device:playback:local:api"]
    device_playback_local_impl[":device:playback:local:impl"]
    device_playback_testing[":device:playback:testing"]
    device_playback_ui_api[":device:playback:ui:api"]
    device_playback_ui_impl[":device:playback:ui:impl"]
    device_podcasts_api[":device:podcasts:api"]
    device_podcasts_impl[":device:podcasts:impl"]
    device_podcasts_local_api[":device:podcasts:local:api"]
    device_podcasts_local_impl[":device:podcasts:local:impl"]
    device_podcasts_network_api[":device:podcasts:network:api"]
    device_podcasts_network_impl[":device:podcasts:network:impl"]
    device_podcasts_testing[":device:podcasts:testing"]
    device_podcasts_ui_api[":device:podcasts:ui:api"]
    device_podcasts_ui_impl[":device:podcasts:ui:impl"]
    device_settings_api[":device:settings:api"]
    device_settings_impl[":device:settings:impl"]
    device_ui_api[":device:ui:api"]
    device_ui_impl[":device:ui:impl"]
    app --> auth_data_api
    app --> auth_data_impl
    app --> auth_settings_impl
    app --> auth_ui_api
    app --> auth_ui_impl
    app --> common_appcheck_impl
    app --> common_crashreporting_impl
    app --> common_designsystem
    app --> common_storage_api
    app --> common_storage_impl
    app --> common_sync_api
    app --> common_sync_impl
    app --> common_userdata_api
    app --> common_userdata_impl
    app --> common_userdata_local_impl
    app --> common_userdata_network_impl
    app --> common_util
    app --> device_library_impl
    app --> device_library_local_impl
    app --> device_library_network_impl
    app --> device_music_ui_impl
    app --> device_playback_impl
    app --> device_playback_local_impl
    app --> device_playback_ui_impl
    app --> device_podcasts_impl
    app --> device_podcasts_local_impl
    app --> device_podcasts_network_impl
    app --> device_podcasts_ui_impl
    app --> device_settings_impl
    app --> device_ui_api
    app --> device_ui_impl
    auth_data_api --> common_storage_api
    auth_data_api --> common_sync_api
    auth_data_impl --> auth_data_api
    auth_data_impl --> common_storage_api
    auth_data_impl --> common_sync_api
    auth_data_impl --> common_userdata_api
    auth_data_impl --> common_util
    auth_data_testing --> auth_data_api
    auth_data_testing --> common_storage_api
    auth_data_testing --> common_sync_api
    auth_settings_impl --> auth_data_api
    auth_settings_impl --> auth_ui_api
    auth_settings_impl --> common_designsystem
    auth_settings_impl --> device_settings_api
    auth_ui_impl --> auth_data_api
    auth_ui_impl --> auth_ui_api
    auth_ui_impl --> common_designsystem
    auth_ui_impl --> common_storage_api
    auth_ui_impl --> common_sync_api
    auth_ui_impl --> common_userdata_api
    common_crashreporting_impl --> common_util
    common_firestore --> common_sync_api
    common_firestore --> common_util
    common_storage_impl --> common_storage_api
    common_storage_impl --> common_util
    common_storage_testing --> common_storage_api
    common_sync_api --> common_storage_api
    common_sync_impl --> common_storage_api
    common_sync_impl --> common_sync_api
    common_sync_impl --> common_util
    common_sync_testing --> common_sync_api
    common_testing --> common_util
    common_userdata_api --> common_storage_api
    common_userdata_api --> common_sync_api
    common_userdata_impl --> common_storage_api
    common_userdata_impl --> common_sync_api
    common_userdata_impl --> common_userdata_api
    common_userdata_impl --> common_userdata_local_api
    common_userdata_impl --> common_userdata_network_api
    common_userdata_local_api --> common_storage_api
    common_userdata_local_api --> common_sync_api
    common_userdata_local_api --> common_userdata_api
    common_userdata_local_impl --> common_storage_api
    common_userdata_local_impl --> common_sync_api
    common_userdata_local_impl --> common_userdata_api
    common_userdata_local_impl --> common_userdata_local_api
    common_userdata_network_api --> common_sync_api
    common_userdata_network_api --> common_userdata_api
    common_userdata_network_impl --> common_firestore
    common_userdata_network_impl --> common_sync_api
    common_userdata_network_impl --> common_userdata_api
    common_userdata_network_impl --> common_userdata_network_api
    common_userdata_network_impl --> common_util
    common_userdata_testing --> common_storage_api
    common_userdata_testing --> common_sync_api
    common_userdata_testing --> common_userdata_api
    common_userdata_testing --> common_userdata_local_api
    common_userdata_testing --> common_userdata_network_api
    device_host --> common_designsystem
    device_library_api --> common_storage_api
    device_library_impl --> common_storage_api
    device_library_impl --> common_userdata_api
    device_library_impl --> common_util
    device_library_impl --> device_library_api
    device_library_impl --> device_library_local_api
    device_library_impl --> device_library_network_api
    device_library_local_api --> device_library_api
    device_library_local_impl --> common_storage_api
    device_library_local_impl --> common_util
    device_library_local_impl --> device_library_api
    device_library_local_impl --> device_library_local_api
    device_library_network_impl --> common_util
    device_library_network_impl --> device_library_network_api
    device_library_testing --> common_storage_api
    device_library_testing --> device_library_api
    device_library_testing --> device_library_local_api
    device_library_testing --> device_library_network_api
    device_music_ui_impl --> common_designsystem
    device_music_ui_impl --> device_host
    device_music_ui_impl --> device_library_api
    device_music_ui_impl --> device_music_ui_api
    device_playback_api --> device_library_api
    device_playback_api --> device_podcasts_api
    device_playback_impl --> common_designsystem
    device_playback_impl --> common_storage_api
    device_playback_impl --> common_userdata_api
    device_playback_impl --> common_util
    device_playback_impl --> device_library_api
    device_playback_impl --> device_playback_api
    device_playback_impl --> device_playback_local_api
    device_playback_impl --> device_podcasts_api
    device_playback_local_api --> common_storage_api
    device_playback_local_api --> device_playback_api
    device_playback_local_impl --> common_storage_api
    device_playback_local_impl --> device_library_api
    device_playback_local_impl --> device_playback_api
    device_playback_local_impl --> device_playback_local_api
    device_playback_local_impl --> device_podcasts_api
    device_playback_testing --> common_storage_api
    device_playback_testing --> device_library_api
    device_playback_testing --> device_playback_api
    device_playback_testing --> device_playback_local_api
    device_playback_ui_impl --> common_designsystem
    device_playback_ui_impl --> device_host
    device_playback_ui_impl --> device_library_api
    device_playback_ui_impl --> device_playback_api
    device_playback_ui_impl --> device_playback_ui_api
    device_playback_ui_impl --> device_podcasts_api
    device_podcasts_api --> common_storage_api
    device_podcasts_api --> common_sync_api
    device_podcasts_api --> device_library_api
    device_podcasts_impl --> common_storage_api
    device_podcasts_impl --> common_sync_api
    device_podcasts_impl --> common_util
    device_podcasts_impl --> device_library_api
    device_podcasts_impl --> device_playback_api
    device_podcasts_impl --> device_podcasts_api
    device_podcasts_impl --> device_podcasts_local_api
    device_podcasts_impl --> device_podcasts_network_api
    device_podcasts_local_api --> common_sync_api
    device_podcasts_local_api --> device_library_api
    device_podcasts_local_api --> device_podcasts_api
    device_podcasts_local_impl --> common_storage_api
    device_podcasts_local_impl --> common_sync_api
    device_podcasts_local_impl --> common_util
    device_podcasts_local_impl --> device_library_api
    device_podcasts_local_impl --> device_podcasts_api
    device_podcasts_local_impl --> device_podcasts_local_api
    device_podcasts_network_api --> common_sync_api
    device_podcasts_network_api --> device_podcasts_api
    device_podcasts_network_impl --> common_firestore
    device_podcasts_network_impl --> common_sync_api
    device_podcasts_network_impl --> common_util
    device_podcasts_network_impl --> device_podcasts_api
    device_podcasts_network_impl --> device_podcasts_network_api
    device_podcasts_testing --> common_storage_api
    device_podcasts_testing --> common_sync_api
    device_podcasts_testing --> device_library_api
    device_podcasts_testing --> device_podcasts_api
    device_podcasts_testing --> device_podcasts_local_api
    device_podcasts_testing --> device_podcasts_network_api
    device_podcasts_ui_impl --> common_designsystem
    device_podcasts_ui_impl --> device_host
    device_podcasts_ui_impl --> device_playback_api
    device_podcasts_ui_impl --> device_podcasts_api
    device_podcasts_ui_impl --> device_podcasts_ui_api
    device_settings_impl --> common_designsystem
    device_settings_impl --> common_storage_api
    device_settings_impl --> common_userdata_api
    device_settings_impl --> common_util
    device_settings_impl --> device_host
    device_settings_impl --> device_library_api
    device_settings_impl --> device_settings_api
    device_ui_impl --> common_designsystem
    device_ui_impl --> common_storage_api
    device_ui_impl --> common_userdata_api
    device_ui_impl --> device_host
    device_ui_impl --> device_library_api
    device_ui_impl --> device_music_ui_api
    device_ui_impl --> device_playback_api
    device_ui_impl --> device_playback_ui_api
    device_ui_impl --> device_podcasts_ui_api
    device_ui_impl --> device_settings_api
    device_ui_impl --> device_ui_api
```
<!-- module-graph:end -->

</details>

## Quality

### Static analysis

Every module gets [ktlint](https://pinterest.github.io/ktlint/) (with the [Compose rules](https://mrmans0n.github.io/compose-rules/)) and [detekt](https://detekt.dev/) through the convention plugins in `build-logic`. There is no baseline: the codebase is expected to pass cleanly.

- Style settings: [`.editorconfig`](.editorconfig) (read by ktlint and the IDE)
- detekt overrides: [`config/detekt/detekt.yml`](config/detekt/detekt.yml) (on top of detekt's defaults)

| Command | What it does |
| --- | --- |
| `./gradlew check` | Everything: ktlint, detekt (including type-resolved rules), Android Lint, unit tests, and the [release audio check](#test-audio) |
| `./gradlew unitTest` | Unit tests of every module (including screenshot tests): the debug variant of Android modules, and the pure Kotlin modules. Add `-Prolabox.skipScreenshotTests` to leave the screenshot tests out |
| `./gradlew test` | Unit tests of every variant of every module (debug and release) |
| `./gradlew ktlintCheck detekt` | Static analysis only (fast) |
| `./gradlew ktlintFormat` | Auto-fix ktlint violations |

#### Pre-commit hook

A hook in [`.githooks/pre-commit`](.githooks/pre-commit) runs `ktlintCheck` and `detekt` before each commit. Enable it once per clone:

```bash
git config core.hooksPath .githooks
```

Bypass it for a single commit with `git commit --no-verify`.

### Screenshot tests

UI is covered by screenshot tests made with [Paparazzi](https://github.com/cashapp/paparazzi) ([ADR-016](docs/adr/016-screenshot-testing.md)). They run on the JVM, with no emulator, as part of the module's unit tests. Every `@Preview` composable (including `@PreviewLightDark`) is rendered as a Pixel 6 in portrait, in light, in dark, and in light at 1.5x font scale, and compared with a golden image in the module's `src/test/snapshots/`.

| Command | What it does |
| --- | --- |
| `./gradlew verifyPaparazziDebug` | Compares every screenshot with its golden, and fails on a difference or a missing golden. Also runs in `./gradlew check` |
| `./gradlew recordPaparazziDebug` | Records the goldens again. Run it after a change that alters how UI looks, and review the images |
| `./gradlew cleanRecordPaparazziDebug` | Like `recordPaparazziDebug`, and also deletes the goldens of previews that no longer exist |

Prefix a task with a module path to run it for one module, for example `./gradlew :auth:ui:impl:verifyPaparazziDebug`. The aggregate `recordPaparazzi` and `verifyPaparazzi` tasks also exist, and cover every variant.

- **Goldens are in [Git LFS](https://git-lfs.com/).** Install it once per machine with `brew install git-lfs && git lfs install`, before cloning or committing goldens. Without it a clone has text pointer files instead of images.
- **A failing verify** writes the actual image and a `delta-` diff to `<module>/build/paparazzi/failures/`, and an HTML report to `<module>/build/reports/paparazzi/`. On CI they are the `screenshot-diffs` artifact.
- **A module with `@Preview` composables applies `rolabox.android.paparazzi`** and has a `PreviewSnapshotTest` (see [`auth/ui/impl`](auth/ui/impl/src/test/kotlin/com/eduardoflores/rolabox/auth/ui/impl/PreviewSnapshotTest.kt)). The build fails if it doesn't. The shared harness is in the design system's test fixtures.
- **Commit the goldens with the change** that caused them, in the same pull request. CI only verifies.

**Store and README screenshots** come from the same composables, rendered at a Galaxy S24's full 1080 × 2340, with room for its system bars, in light and dark by `./gradlew storeScreenshots` ([ADR-039](docs/adr/039-store-and-readme-screenshots.md), [ADR-049](docs/adr/049-store-screenshots-at-the-s24s-size.md)). They are cases in each module's `StoreScreenshotTest`, which no other test run includes, and they are written to `build/store-screenshots/`, never compared and never committed. The Play set is made up; the README set uses real music and podcasts, whose art is read from the gitignored `.screenshots-local/`. [`docs/releasing.md`](docs/releasing.md#store-and-readme-screenshots) has the steps.

### Test audio

The library and the player are tested against real MP3 and M4A files, but none is committed and
none ships in the app. `:device:library:testing` generates them: valid files of silence, with
their tags written byte by byte, so they need no encoder and no licence. Every artist, album and
title is made up.

| Set | What's in it |
| --- | --- |
| `clean` | Full tags and cover art, laid out as `Artist/Album/NN - Title.ext`, with an album on two discs |
| `broken` | One case per file: no tags, ID3v1 only, ID3v2.3 and v2.4, Latin-1, Windows-1252 and UTF-16 text, missing albums, wrong track numbers, genres as `(17)`, `17` and several, a compilation, two albums with one title, the same song twice, files dumped in one folder or named only by their file name, a text file named `.mp3`, and truncated files |
| `formats` | CBR and VBR, MPEG-1 and MPEG-2, mono, 32 to 48 kHz, a 4-minute song, and M4A with its index first and last |
| `large` | 10,000 very short files by 200 artists, to time a scan. Only pushed by name, not with `all` |

**In a unit test**, depend on the module from a test configuration
(`testImplementation(project(":device:library:testing"))`) and write a set to a temporary folder,
or take one file's bytes:

```kotlin
val files = AudioFixtures.broken.writeTo(temporaryFolder.root)
val bytes = AudioFixtures.clean.fixtures.first().bytes()
```

Each `AudioFixture` also carries the tags it was written with and the `case` it tests, so a test
can compare what it reads with what was written.

**On a phone or emulator**, put a set in `/Music`, where MediaStore finds it as it would real music:

```bash
./gradlew :device:library:testing:pushAudioFixtures -Pset=broken
```

`-Pset` is `clean`, `broken`, `formats`, `large` or `all`, or the path of a folder of your own music to push
instead. Each set goes to `/sdcard/Music/RolaboxFixtures/<set>` and replaces an earlier push of it.
MediaStore then scans the folder, which takes up to half a minute after the task returns. With
several devices connected, set `ANDROID_SERIAL`. The audio is silent, so to hear playback, push a
folder of real music.

The app finds what was pushed through MediaStore at its next start. Until the device asks for the
permission (library/04), grant it in system settings, or with `adb`, and restart the app:

```bash
adb shell pm grant com.eduardoflores.rolabox android.permission.READ_MEDIA_AUDIO
```

Below API 33, the permission is `android.permission.READ_EXTERNAL_STORAGE`.

**No audio but the UI sounds ships.** After `assembleRelease` and `bundleRelease`, and in
`./gradlew check`, the build inspects the packaged release and fails if it holds any audio other
than the design system's wheel sounds (`ds_wheel_press.wav` and `ds_wheel_tick.wav`), naming each
file it found. A release build renames resources, so the allowed sounds are recognised by their
bytes, and the list lives in [`ReleaseAudio.kt`](build-logic/convention/src/main/kotlin/com/eduardoflores/rolabox/buildlogic/ReleaseAudio.kt).

### CI

[GitHub Actions](.github/workflows/ci.yml) runs three jobs in parallel on every pull request and every push to `main`:

- **`build`** (built the way a fresh clone is, with the placeholder Firebase config): a check that no `google-services.json` is committed, ktlint, detekt, `assembleDebug`, the [release audio check](#test-audio), unit tests (without the screenshot tests) and Android Lint. It needs no secrets, because nothing talks to Firebase.
- **`screenshots`**: verifies every screenshot golden (`verifyPaparazziDebug`). When it fails, the actual and diff images are uploaded as the `screenshot-diffs` artifact. It needs no secrets either.
- **`firestore-rules`**: runs the Firestore security rules tests against the emulator (`npm test` in `firebase/`). It also needs no secrets.

Test and lint reports are uploaded as the `reports` artifact on each run.

## License

Rolabox is licensed under the [Apache License 2.0](LICENSE).

Google Play and the Google Play logo are trademarks of Google LLC.
