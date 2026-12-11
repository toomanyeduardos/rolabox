# Architecture Decision Records

Why Rolabox is built the way it is. Each record covers one area of the architecture: its context,
the alternatives considered, the trade-offs accepted, and the rules that follow from it. ADRs are
living documents, revised in place when a decision changes. How they are written and changed is
itself a decision, recorded in ADR-000.

**Before writing anything, read ADR-000's "When to write what".** Most changes need no ADR edit.
Product behaviour goes in the [feature docs](../features/README.md). An architectural rule that
changes is a revision of its area's ADR. A new ADR is only for a new area, and the set is capped at
12.

| ADR | Area | Status |
| --- | --- | --- |
| [000](000-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [001](001-modules-layers-and-injection.md) | Modules by product area, layers reached through abstractions, and Hilt | Accepted |
| [002](002-data-flow-async-and-errors.md) | Data flow, async APIs, errors and crash reporting | Accepted |
| [003](003-account-firebase-and-sync.md) | One app with an optional account, Firebase, sync, backup and account deletion | Accepted |
| [004](004-ui-design-system-accessibility-and-screenshots.md) | The UI: the design system, accessibility, screenshot tests and navigation | Accepted |
| [005](005-the-device.md) | The device: a screen stack driven by the wheel, run by a host module | Accepted |
| [006](006-library-artwork-and-playback.md) | The library index, artwork and playback with Media3 | Accepted |
| [007](007-podcasts-and-network-security.md) | Podcasts, and plain HTTP only where podcasts need it | Accepted |
| [008](008-releases-and-the-store.md) | Releases, signing, the store listing and the public web pages | Accepted |
| [009](009-testing-on-the-device-and-the-qa-agent.md) | Testing on the device with Maestro, and the QA agent | Accepted |

To revise an ADR: edit it in place, add a dated **Revised** line to its header saying what changed
and why, and append new rules at the end of its Rules (rule numbers never change). To add one: copy
[`template.md`](template.md), take the next number, and add it to this table.

## Former ADRs

Up to 1.0.3, Rolabox had 51 ADRs, which were consolidated on 2026-12-06 (ADR-000). Their text is
in Git history (`git log --follow -- docs/adr/<file>` from before that date). This table says where
each one's rules went. Numbers 000 to 008 were reused for the new set, so a reference to a former
ADR in an old commit or PR is read through this table.

| Former | Title | Now in |
| --- | --- | --- |
| 000 | Record architecture decisions | [ADR-000](000-record-architecture-decisions.md) |
| 001 | Layered architecture with a domain layer that owns the repository interfaces | [ADR-001](001-modules-layers-and-injection.md) |
| 002 | Offline-first data flow with the local database as the single source of truth | [ADR-002](002-data-flow-async-and-errors.md) |
| 003 | Module boundaries and dependency rules | [ADR-001](001-modules-layers-and-injection.md) |
| 004 | Share build configuration through convention plugins | [ADR-001](001-modules-layers-and-injection.md) |
| 005 | Use Hilt for dependency injection | [ADR-001](001-modules-layers-and-injection.md) |
| 006 | Async API shape: `Flow` for observed state, `suspend` for single operations | [ADR-002](002-data-flow-async-and-errors.md) |
| 007 | Typed errors with Arrow `Either` for every fallible operation | [ADR-002](002-data-flow-async-and-errors.md) |
| 008 | One app with Firebase built in, and an optional account | [ADR-003](003-account-firebase-and-sync.md) |
| 009 | SDK steps that need an Activity live in the UI, and only their results cross the `:api` | [ADR-001](001-modules-layers-and-injection.md) |
| 010 | Firestore for synced data, with per-user security rules tested against the emulator | [ADR-001](001-modules-layers-and-injection.md), [ADR-003](003-account-firebase-and-sync.md) |
| 011 | Sync preferences through Firestore, field by field, with last-write-wins | [ADR-001](001-modules-layers-and-injection.md), [ADR-003](003-account-firebase-and-sync.md) |
| 012 | Navigation with Jetpack Navigation 3, with the back stacks owned by `:app` | [ADR-001](001-modules-layers-and-injection.md), [ADR-004](004-ui-design-system-accessibility-and-screenshots.md) |
| 013 | One account per email, with Google and password sign-in linked automatically | [ADR-003](003-account-firebase-and-sync.md) |
| 014 | Area UI modules for SDK steps and shared UI, `:core:<area>:ui` | [ADR-001](001-modules-layers-and-injection.md) |
| 015 | The design system is the only home of Rolabox's visual language | [ADR-004](004-ui-design-system-accessibility-and-screenshots.md) |
| 016 | Screenshot tests with Paparazzi, run on the JVM with goldens in Git LFS | [ADR-004](004-ui-design-system-accessibility-and-screenshots.md) |
| 017 | Accessibility is an architectural rule, starting with large text | [ADR-004](004-ui-design-system-accessibility-and-screenshots.md) |
| 018 | Device navigation: a linear screen stack driven by the wheel | [ADR-005](005-the-device.md) |
| 019 | The device is a host module, `:core:device`, that receives its screens from `:app` | [ADR-001](001-modules-layers-and-injection.md), [ADR-005](005-the-device.md) |
| 020 | Modules grouped by product area, with the device assembling its own screens | [ADR-001](001-modules-layers-and-injection.md) |
| 021 | Every layer is reached through an abstraction, from the screen to the data source | [ADR-001](001-modules-layers-and-injection.md) |
| 022 | A data part's local and network sides are sub-parts, and the part that owns synced data syncs it | [ADR-001](001-modules-layers-and-injection.md) |
| 023 | Playback with Media3, in a session service that the playback area owns | [ADR-006](006-library-artwork-and-playback.md) |
| 024 | The library index: MediaStore finds the files, and Rolabox's own database is what the device reads | [ADR-006](006-library-artwork-and-playback.md) |
| 025 | Parts run work at process start through a set in `:common:util`, which `:app` runs | [ADR-001](001-modules-layers-and-injection.md) |
| 026 | Artwork is a reference in the library, loaded from MediaStore's thumbnail of the song, with no image library | [ADR-006](006-library-artwork-and-playback.md) |
| 027 | Covers missing from the phone are downloaded from the Cover Art Archive, in WorkManager, and kept as the user's data | [ADR-006](006-library-artwork-and-playback.md) |
| 028 | Shuffle and repeat are two settings that the queue follows, in Media3's own modes | [ADR-006](006-library-artwork-and-playback.md), [`docs/features/playback.md`](../features/playback.md) |
| 029 | Sync failures are logged, with the backend's reason where the exception is converted | [ADR-002](002-data-flow-async-and-errors.md) |
| 030 | Crashlytics reports crashes, ANRs and named non-fatal errors from every user, with nothing that identifies them | [ADR-002](002-data-flow-async-and-errors.md) |
| 031 | Podcasts: Apple's directory, feeds read on the phone, downloads in playback's Media3 cache, and follows synced per show | [ADR-007](007-podcasts-and-network-security.md) |
| 032 | Typing on the device: the phone's keyboard over the wheel, into a field that is a row of the display | [ADR-005](005-the-device.md) |
| 033 | Firestore is provided once, by `:common:firestore`, which also turns its errors into `RemoteError` | [ADR-001](001-modules-layers-and-injection.md) |
| 034 | Plain HTTP is allowed for podcast feeds, images and audio, tried as HTTPS first, and HTTPS is forced for every service Rolabox talks to | [ADR-007](007-podcasts-and-network-security.md) |
| 035 | Releases are signed with an upload key kept outside the repo, Google holds the app signing key, and the version comes from one semver property | [ADR-008](008-releases-and-the-store.md) |
| 036 | Android backs up only the preferences and the podcasts' database, by an include-list, the same for cloud backup and device transfer | [ADR-003](003-account-firebase-and-sync.md) |
| 037 | Deleting an account: the signed-in user re-authenticates, each `Syncer` deletes its data in the cloud, then the account, then Android erases the app's data | [ADR-003](003-account-firebase-and-sync.md) |
| 038 | Rolabox's public web pages are static files in `site/`, deployed to GitHub Pages, and the privacy policy changes with the code it describes | [ADR-008](008-releases-and-the-store.md) |
| 039 | Store and README screenshots are rendered by Paparazzi at the device's resolution, on demand, apart from the goldens | [ADR-008](008-releases-and-the-store.md) |
| 040 | A `503` from the cover source is sent again in the same run, after its `Retry-After`, before the run ends | [`docs/features/library.md`](../features/library.md) |
| 041 | The Play icon and feature graphic are rendered by the store run, the icon from the launcher icon in `:app` | [ADR-008](008-releases-and-the-store.md) |
| 042 | The feeds of shows opened from search are kept in memory, the last 5 for 5 minutes, as searches are | [ADR-007](007-podcasts-and-network-security.md) |
| 043 | A show's episodes are in the order its feed asks for, the user can set it per show, synced in a document of its own, and the list opens on the next episode | [ADR-007](007-podcasts-and-network-security.md), [`docs/features/podcasts.md`](../features/podcasts.md) |
| 044 | During an episode, ⏮ and ⏭ both skip 15 s | [`docs/features/podcasts.md`](../features/podcasts.md) |
| 045 | The stored queue is loaded when the app comes to the front, not when its process starts | [ADR-006](006-library-artwork-and-playback.md) |
| 046 | The player waits for the download of the episode it plays, and fetches only what the download won't have soon | [ADR-006](006-library-artwork-and-playback.md) |
| 047 | Releases are built in CI from a `v<version>` tag, which sets the version, and a PR brings `gradle.properties` up to it | [ADR-008](008-releases-and-the-store.md) |
| 048 | App Check guards Firestore and Auth, with Play Integrity in release, tokens fetched only when Firebase is called, and enforcement turned on after the metrics | [ADR-003](003-account-firebase-and-sync.md) |
| 049 | Store and README screenshots render at a Galaxy S24's size and density, with its system bar insets and nothing drawn in them | [ADR-008](008-releases-and-the-store.md) |
| 050 | The only implementation of an interface is named `<Interface>Impl`, unless its backend or role names it | [ADR-001](001-modules-layers-and-injection.md) |
