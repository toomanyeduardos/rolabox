# ADR-008: Releases, signing, the store listing and the public web pages

- **Status:** Accepted
- **Date:** 2026-11-18
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-035 (release signing and versioning),
  ADR-038 (public web pages), ADR-039 (store and README screenshots), ADR-041 (store icon and feature
  graphic), ADR-047 (release builds from tags) and ADR-049 (store screenshots at the S24's size),
  with every later revision applied (ADR-000). Rules 1 to 8 keep their former ADR-035 numbers.

## Context

Rolabox is published on Google Play. A release has to be signed with a key that never enters the
repository, carry a version Play accepts, and be built where the Play build's Firebase config and
upload key are available, without exposing them to pull requests from forks. Play also needs a
privacy policy and an account deletion page at public URLs, and a listing with screenshots, an icon
and a feature graphic that match the app and contain no art Rolabox has no right to publish.

## Decision

### Signing and versions

- **Play App Signing** holds the app signing key, which Google generated. Rolabox keeps an
  **upload key**, used only for Rolabox, backed up in the password manager and offline, outside the
  repo. Its four `rolaboxUpload*` properties are set only in `~/.gradle/gradle.properties` or as
  environment variables. `rolabox.android.application` signs release builds with it when all four
  are set, with the debug key when none are, and fails when only some are. No keystore is ever
  committed. The SHA-1 and SHA-256 of both keys are in the Play build's Firebase project.
- **One semver property.** `rolabox.versionName` in `gradle.properties` is `MAJOR.MINOR.PATCH`, and
  `versionCode` is `MAJOR * 10000 + MINOR * 100 + PATCH`. The convention plugin sets both; no module
  does.
- **Releases are built in CI from a tag.** Pushing `v<version>` runs the release workflow, which
  builds the AAB with the tag's version, after checking the tag's form, that it is newer than every
  other `v*` tag and that it is on `main`, before it touches a secret. The upload key and the Play
  build's Firebase config are secrets of the `release` environment, which only `v*` tags may deploy
  to, used by one read-only job. It fails on a bundle built with the placeholder config or signed by
  the debug key, and opens a PR that brings `gradle.properties` up to the version. `ci.yml` names no
  secret, and every action in every workflow is pinned to a commit SHA. What is uploaded is the AAB,
  never an APK. The steps, including building by hand when CI can't, are in
  [`docs/releasing.md`](../releasing.md).

### The public web pages

The privacy policy and the account deletion page are static files in `site/`, deployed to GitHub
Pages by `pages.yml` alone. They load nothing from another site and run no script, and their links
are checked on each PR. **The privacy policy changes with the code it describes**: a change that
adds a host, a `Syncer`, a backed-up file, a permission or an SDK that collects data updates the
policy and its date in the same PR, and the policy matches Play's Data safety answers.

### Store and README images are rendered, not captured

The Play screenshots, icon and feature graphic, and the README images, are rendered by Paparazzi
through the design system's `StoreScreenshot` harness, on demand with `./gradlew storeScreenshots`,
apart from the goldens (ADR-004). A module's cases are a `StoreScreenshotTest`; every other test run
excludes them. Screenshots render at a Galaxy S24's size and density (1080 × 2340, 480 dpi) with its
system bar insets and nothing drawn in them; the icon (from `:app`'s launcher icon layers) and the
feature graphic render at Play's sizes with no insets. Output goes to `build/store-screenshots/`,
never committed, except README images with no real art, copied to `docs/images/readme/` in Git LFS.
The Play set uses only made-up names and generated art; real art is read only from the ignored
`.screenshots-local/`, and README images with real art are hosted outside the repo.

## Alternatives considered

- **Keeping the app signing key ourselves.** Losing it would end the app's updates.
- **A keystore in the repo, encrypted.** Its password then has to live somewhere the repo can reach.
- **`versionCode` from a counter or the commit count.** Not readable from the version, or changes
  with history rewrites.
- **Building releases on the maintainer's machine.** Only one machine could ship, and nothing proves
  what was built.
- **Pages on a hosted site builder.** Third-party scripts and trackers on a privacy policy.
- **Screenshots captured from an emulator or device.** Real art and data leak in, and they drift
  from the code.

## Consequences

- Losing the upload key is recoverable through Play; losing the app signing key isn't possible.
- A fork can build release-type bundles, but signed with its own key or the debug key.
- A release needs the `release` environment set up on GitHub, and its secrets kept current.
- Every privacy-relevant change carries a policy change; reviewers check the PR template's box.
- Store images change when the code does, by running one task.

## Rules

1. `[enforced]` The release build type's signing config is set only by
   `rolabox.android.application`. It uses the upload key when the four `rolaboxUpload*` properties
   are all set, the debug key when none are, and the build fails when only some are.
2. `[enforced]` No keystore is committed: `.gitignore` covers `*.jks`, `*.keystore` and `*.p12` at
   any path, and CI fails if a tracked file has one of those extensions.
3. `[convention]` The signing properties are set only in `~/.gradle/gradle.properties` or as
   environment variables: never in a file in the repo. No password, alias or keystore path is
   written in the repo.
4. `[enforced]` `versionName` comes from `rolabox.versionName`, in the form `MAJOR.MINOR.PATCH`, and
   `versionCode` is `MAJOR * 10000 + MINOR * 100 + PATCH`. The convention plugin sets both, the
   build fails on a missing or malformed version, and no module sets either. A release build takes
   the version from its tag (rule 25).
5. `[convention]` Every bundle uploaded to Play has a version no earlier upload had, and is built
   from the tag `v<versionName>` (rule 24).
6. `[convention]` What is uploaded to Play is the AAB from `bundleRelease`, never an APK.
7. `[convention]` The app is enrolled in Play App Signing with a key Google generates. The upload key
   is used only for Rolabox, and is backed up in the password manager and offline.
8. `[convention]` The SHA-1 and SHA-256 of the app signing key and of the upload key are in the
   Firebase project of the Play build.
9. `[enforced]` Rolabox's public pages are static files in `site/`, and only `pages.yml` deploys
   them.
10. `[enforced]` Every link between the pages, and to their stylesheet, resolves. `pages.yml` fails
    otherwise.
11. `[enforced]` The pages have no `<script>` or `<iframe>`, and load no stylesheet, image or media
    from another site. `pages.yml` fails otherwise.
12. `[convention]` A change that adds a host the app talks to, a `Syncer`, a backed-up file, a
    permission or an SDK that collects data updates `site/privacy/` and its effective date in the
    same PR.
13. `[convention]` What the privacy policy says matches the Data safety answers in Play Console. A
    change to one is made to the other.
14. `[convention]` The deletion page names Rolabox and its developer, gives the in-app steps, and
    gives a way to ask for deletion without the app.
15. `[convention]` Store and README screenshots come only from the design system's
    `StoreScreenshot` harness, in light and in dark. Modules don't write their own.
16. `[enforced]` A module's store and README cases are a `StoreScreenshotTest` in its `src/test`.
    They run only under `./gradlew storeScreenshots`, and every other test run excludes them
    (`ScreenshotTests.kt` in `build-logic`).
17. `[enforced]` The images are written to `build/store-screenshots/`, which is never committed. The
    only images from it that are committed are README images with no real art, copied to
    `docs/images/readme/` and tracked by Git LFS.
18. `[convention]` The `play` set uses only made-up names and generated art.
19. `[convention]` Real art is read only from `.screenshots-local/`, through `localArtwork`, and is
    never committed. `.gitignore` excludes the folder.
20. `[convention]` A README image that contains real art is hosted outside the repo and linked from
    the README.
21. `[convention]` The Play icon and feature graphic come from the `StoreScreenshot` harness,
    through `shootGraphic`, at Play's sizes (512 × 512 and 1024 × 500), into
    `build/store-screenshots/play/`, with no insets. They are never committed (rule 17).
22. `[convention]` The icon is rendered from `:app`'s launcher icon layers, and drawn nowhere else.
23. `[convention]` The feature graphic uses only the design system's parts and the device's own
    composables, with made-up content (rule 18).
24. `[convention]` Every bundle uploaded to Play is built by the release workflow from a
    `v<version>` tag, except when CI can't build it, following the steps by hand in
    `docs/releasing.md`.
25. `[enforced]` The release workflow builds with the tag's version, and fails before using any
    secret when the tag isn't `vMAJOR.MINOR.PATCH` in rule 4's form, isn't greater than every other
    `v*` tag, or isn't on `main`.
26. `[enforced]` The release workflow fails when the bundle was built with the placeholder Firebase
    config, or is signed by the debug key.
27. `[convention]` The upload key and the Play build's Firebase config are secrets of the `release`
    environment, whose deployment rule allows only tags `v*`. Only the job that builds the bundle
    names that environment, and it has read permission only.
28. `[enforced]` `ci.yml` names no secret: its "No secrets in CI" step fails when it does.
29. `[convention]` After a release, `rolabox.versionName` in `gradle.properties` is changed only by
    the release workflow's PR.
30. `[enforced]` Every action in every workflow is pinned to a full commit SHA, with its version in a
    comment: CI's "Actions pinned to commits" step fails when one isn't. Dependabot keeps the pins
    up to date.
31. `[convention]` Store and README screenshots render at 1080 × 2340 and 480 dpi, with a 103 px
    status bar inset and a 144 px navigation bar inset, and nothing drawn in either bar. The values
    live only in `StoreScreenshot`.
32. `[convention]` App code doesn't change to make a store screenshot look right; the harness
    supplies what the phone would.

**Conformance.** Rule 1 is `ReleaseSigning.kt`, with `ReleaseSigningTest`. Rule 4 is the convention
plugin (`AppVersion.kt`), with a test of the derivation. Rules 2, 28 and 30 are steps of `ci.yml`;
rules 25 and 26 of `release.yml`. Rules 10 and 11 are the `check` job of `pages.yml`, and rule 12 is
a checkbox in the pull request template. Rule 16 is the test filter `rolabox.android.paparazzi`
applies. Rules 5 to 8, 24, 27 and 29 are steps in `docs/releasing.md`.
