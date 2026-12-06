# Architecture Decision Records

Why Rolabox is built the way it is. Each record captures one decision: its context, the
alternatives considered, the trade-offs accepted, and the rules that follow from it. How ADRs are
written, reviewed and replaced is itself a decision, recorded in ADR-000.

New ADR: copy [`template.md`](template.md), take the next number, and add it to this table.

| ADR | Title | Status |
| --- | --- | --- |
| [000](000-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [001](001-layered-architecture.md) | Layered architecture with a domain layer that owns the repository interfaces | Accepted, partly superseded by ADR-020 and ADR-021 |
| [002](002-offline-first-data-flow.md) | Offline-first data flow with the local database as the single source of truth | Accepted, partly superseded by ADR-031 |
| [003](003-module-boundaries.md) | Module boundaries and dependency rules | Accepted, partly superseded by ADR-020 and ADR-021 |
| [004](004-convention-plugins.md) | Share build configuration through convention plugins | Accepted |
| [005](005-hilt-dependency-injection.md) | Use Hilt for dependency injection | Accepted |
| [006](006-async-api-shape.md) | Async API shape: `Flow` for observed state, `suspend` for single operations | Accepted |
| [007](007-error-handling.md) | Typed errors with Arrow `Either` for every fallible operation | Accepted |
| [008](008-one-app-with-an-optional-account.md) | One app with Firebase built in, and an optional account | Accepted, partly superseded by ADR-048 |
| [009](009-ui-bound-sdks.md) | SDK steps that need an Activity live in the UI, and only their results cross the `:api` | Accepted, partly superseded by ADR-020 |
| [010](010-firestore-security-rules.md) | Firestore for synced data, with per-user security rules tested against the emulator | Accepted, partly superseded by ADR-022 |
| [011](011-preferences-sync.md) | Sync preferences through Firestore, field by field, with last-write-wins | Accepted, partly superseded by ADR-022 |
| [012](012-navigation.md) | Navigation with Jetpack Navigation 3, with the back stacks owned by `:app` | Accepted, partly superseded by ADR-020 |
| [013](013-account-linking.md) | One account per email, with Google and password sign-in linked automatically | Accepted |
| [014](014-area-ui-modules.md) | Area UI modules for SDK steps and shared UI, `:core:<area>:ui` | Accepted, partly superseded by ADR-020 |
| [015](015-design-system-owns-visual-language.md) | The design system is the only home of Rolabox's visual language | Accepted |
| [016](016-screenshot-testing.md) | Screenshot tests with Paparazzi, run on the JVM with goldens in Git LFS | Accepted |
| [017](017-accessibility.md) | Accessibility is an architectural rule, starting with large text | Accepted |
| [018](018-device-navigation.md) | Device navigation: a linear screen stack driven by the wheel | Accepted, partly superseded by ADR-020, ADR-031, ADR-032 and ADR-044 |
| [019](019-device-host-module.md) | The device is a host module, `:core:device`, that receives its screens from `:app` | Accepted, partly superseded by ADR-020 and ADR-032 |
| [020](020-modules-by-product-area.md) | Modules grouped by product area, with the device assembling its own screens | Accepted, partly superseded by ADR-033 |
| [021](021-data-flow-through-layers.md) | Every layer is reached through an abstraction, from the screen to the data source | Accepted, partly superseded by ADR-050 |
| [022](022-data-source-sub-parts.md) | A data part's local and network sides are sub-parts, and the part that owns synced data syncs it | Accepted, partly superseded by ADR-031, ADR-033 and ADR-037 |
| [023](023-playback-engine.md) | Playback with Media3, in a session service that the playback area owns | Accepted, partly superseded by ADR-045 |
| [024](024-library-index.md) | The library index: MediaStore finds the files, and Rolabox's own database is what the device reads | Accepted |
| [025](025-process-start-tasks.md) | Parts run work at process start through a set in `:common:util`, which `:app` runs | Accepted |
| [026](026-artwork.md) | Artwork is a reference in the library, loaded from MediaStore's thumbnail of the song, with no image library | Accepted, partly superseded by ADR-031 |
| [027](027-artwork-from-the-internet.md) | Covers missing from the phone are downloaded from the Cover Art Archive, in WorkManager, and kept as the user's data | Accepted, partly superseded by ADR-036 and ADR-040 |
| [028](028-shuffle-and-repeat.md) | Shuffle and repeat are two settings that the queue follows, in Media3's own modes | Accepted |
| [029](029-sync-failures-are-logged.md) | Sync failures are logged, with the backend's reason where the exception is converted | Accepted |
| [030](030-crash-reporting.md) | Crashlytics reports crashes, ANRs and named non-fatal errors from every user, with nothing that identifies them | Accepted |
| [031](031-podcasts.md) | Podcasts: Apple's directory, feeds read on the phone, downloads in playback's Media3 cache, and follows synced per show | Accepted, partly superseded by ADR-037, ADR-042, ADR-043, ADR-044 and ADR-046 |
| [032](032-typing-on-the-device.md) | Typing on the device: the phone's keyboard over the wheel, into a field that is a row of the display | Accepted |
| [033](033-shared-firestore-module.md) | Firestore is provided once, by `:common:firestore`, which also turns its errors into `RemoteError` | Accepted |
| [034](034-plain-http-for-podcasts.md) | Plain HTTP is allowed for podcast feeds, images and audio, tried as HTTPS first, and HTTPS is forced for every service Rolabox talks to | Accepted |
| [035](035-release-signing-and-versioning.md) | Releases are signed with an upload key kept outside the repo, Google holds the app signing key, and the version comes from one semver property | Accepted, partly superseded by ADR-047 |
| [036](036-android-backup.md) | Android backs up only the preferences and the podcasts' database, by an include-list, the same for cloud backup and device transfer | Accepted |
| [037](037-deleting-an-account.md) | Deleting an account: the signed-in user re-authenticates, each `Syncer` deletes its data in the cloud, then the account, then Android erases the app's data | Accepted |
| [038](038-public-web-pages.md) | Rolabox's public web pages are static files in `site/`, deployed to GitHub Pages, and the privacy policy changes with the code it describes | Accepted |
| [039](039-store-and-readme-screenshots.md) | Store and README screenshots are rendered by Paparazzi at the device's resolution, on demand, apart from the goldens | Accepted, partly superseded by ADR-041 and ADR-049 |
| [040](040-cover-source-busy-retries.md) | A `503` from the cover source is sent again in the same run, after its `Retry-After`, before the run ends | Accepted |
| [041](041-store-icon-and-feature-graphic.md) | The Play icon and feature graphic are rendered by the store run, the icon from the launcher icon in `:app` | Accepted |
| [042](042-found-feeds-kept-in-memory.md) | The feeds of shows opened from search are kept in memory, the last 5 for 5 minutes, as searches are | Accepted |
| [043](043-episode-order.md) | A show's episodes are in the order its feed asks for, the user can set it per show, synced in a document of its own, and the list opens on the next episode | Accepted |
| [044](044-episode-skips-are-equal.md) | During an episode, ⏮ and ⏭ both skip 15 s | Accepted |
| [045](045-restore-when-the-app-comes-to-the-front.md) | The stored queue is loaded when the app comes to the front, not when its process starts | Accepted |
| [046](046-the-player-waits-for-the-download.md) | The player waits for the download of the episode it plays, and fetches only what the download won't have soon | Accepted |
| [047](047-release-builds-from-tags.md) | Releases are built in CI from a `v<version>` tag, which sets the version, and a PR brings `gradle.properties` up to it | Accepted |
| [048](048-app-check.md) | App Check guards Firestore and Auth, with Play Integrity in release, tokens fetched only when Firebase is called, and enforcement turned on after the metrics | Accepted |
| [049](049-store-screenshots-at-the-s24s-size.md) | Store and README screenshots render at a Galaxy S24's size and density, with its system bar insets and nothing drawn in them | Accepted |
| [050](050-implementations-named-impl.md) | The only implementation of an interface is named `<Interface>Impl`, unless its backend or role names it | Accepted |
