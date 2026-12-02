# ADR-047: Releases are built in CI from a `v<version>` tag, which sets the version, and a PR brings `gradle.properties` up to it

- **Status:** Accepted
- **Date:** 2026-12-01
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Supersedes:** [ADR-035](035-release-signing-and-versioning.md) (in part: rule 4's "`versionName` comes from
  `rolabox.versionName` in `gradle.properties`" for the builds uploaded to Play, rule 5's bump commit that is then
  tagged, and the consequence "Only the maintainer's machine can produce a bundle Play accepts")

## Context

[ADR-035](035-release-signing-and-versioning.md) signs releases with an upload key kept outside the repo, and
derives `versionCode` from one semver property, `rolabox.versionName`, in the repo's `gradle.properties`. v1 was
released by hand on the maintainer's machine:

1. Edit `rolabox.versionName` in `gradle.properties`, and commit.
2. Tag the commit `v<versionName>`, and push the tag.
3. `./gradlew :app:bundleRelease` with the four `rolaboxUpload*` properties set, and the real
   `app/google-services.json` in the checkout.
4. Upload the AAB to Play.

Steps 1 and 3 depend on one laptop: the upload key and the Firebase config are only there, and the version is a
number typed by hand. launch/16 moves the build to CI, and removes the hand-edited version.

What constrains it:

- **`main` is protected.** Every change reaches it through a pull request, so a workflow can't push a bump commit
  to it.
- **The repo is public.** Anything committed, and every workflow artifact, can be read by anyone. Secrets can't be:
  GitHub hands them only to the jobs allowed to use them, and masks their values in the logs.
- **PRs, including those from forks, run CI with no secrets** ([ADR-008](008-one-app-with-an-optional-account.md),
  "One CI build"). That has to stay true.
- **Play never accepts a `versionCode` twice,** and only accepts one higher than every code it already has, on any
  track.
- The build already has what CI needs: the signing properties can be `ORG_GRADLE_PROJECT_*` environment variables
  (ADR-035), a `-P` on the command line overrides the repo's `gradle.properties`, and the Firebase convention uses
  `app/google-services.json` whenever it exists (ADR-008).

## Decision

We will cut a release by **pushing a tag `vMAJOR.MINOR.PATCH`**. A release workflow builds the signed bundle from it,
with **the tag's version passed to Gradle**, the upload key and Firebase config from **secrets in a `release`
environment that only `v*` tags can use**, and then opens **a pull request that sets `rolabox.versionName`** to the
tag's version.

### The tag is the version

- The workflow builds `./gradlew :app:bundleRelease -Prolabox.versionName=<version>`, with `<version>` the tag
  without its `v`. The derivation of `versionCode` and the checks of the form are ADR-035's, unchanged: the
  property's value comes from the tag instead of the file.
- **The tag must be a release tag:** `v` then `MAJOR.MINOR.PATCH` in ADR-035's form.
- **It must be greater than every other `v*` tag,** in semver order. Tag names are unique in Git, and the derivation
  is one-to-one, so two releases can't get the same `versionCode`, and it always grows.
- **Its commit must be on `main`,** so nothing that skipped review is released.
- A tag that fails one of these fails the workflow before any secret is used.

### The file is brought up to the tag

After the bundle is built, the workflow opens a PR, from a branch `release/v<version>`, that sets
`rolabox.versionName=<version>` in `gradle.properties`. When the file on `main` already has that version, it opens
none. Until it is merged, a local build has the previous release's version. That's harmless: every upload comes from
the release workflow, and a bundle built by hand with an old version is one Play rejects.

The PR is opened with the workflow's own token, and GitHub doesn't start other workflows for what that token does,
so CI doesn't run on it by itself. The maintainer closes and reopens it, which starts CI, and merges it.

### The secrets

They are environment secrets, in an environment named `release` whose deployment rule allows only tags `v*`:

| Secret | Value |
| --- | --- |
| `UPLOAD_KEYSTORE_BASE64` | The upload keystore (PKCS12), base64-encoded |
| `UPLOAD_STORE_PASSWORD` | The keystore's password |
| `UPLOAD_KEY_ALIAS` | The key's alias |
| `UPLOAD_KEY_PASSWORD` | The key's password |
| `GOOGLE_SERVICES_JSON_BASE64` | The Play build's `google-services.json`, base64-encoded |

- **Only the job that builds the bundle names the environment.** It decodes the keystore into the runner's temporary
  directory and the Firebase config into `app/google-services.json`, passes the rest as `ORG_GRADLE_PROJECT_*`
  variables, and deletes both files when it ends, whatever happened.
- **No secret goes through the shell's text.** They reach the steps as environment variables, never as `${{ }}`
  expressions inside a script, and no step traces or prints them.
- **The job that publishes has no secrets,** and the job that has them can't write to the repo: it has read
  permission only.
- **`ci.yml` uses no secret,** so every PR, including one from a fork, runs all of it, as ADR-008 requires.
- A tag build reads Gradle's cache, and never writes it.
- **Every action is pinned to a full commit SHA,** with its version in a comment, in every workflow. A tag such as
  `@v7` can be moved by whoever controls the action's repo, and the moved code would run in the job that has the
  secrets. A commit can't be moved. Dependabot opens a PR each week that moves the pins to the newest releases, so
  an update is reviewed like any other change.

### What a run produces

- **The workflow artifact,** `rolabox-<version>`: the AAB and its R8 `mapping.txt`. On a public repo, anyone signed
  in to GitHub can download it. That's accepted: the code is public, the Firebase config is inside every APK Play
  delivers anyway, and the AAB can't be re-signed or uploaded by anyone without the upload key.
- **A draft GitHub Release** for the tag, with notes generated from the merged PRs, and the AAB and `mapping.txt`
  attached. Only people with write access see a draft.
- The bundle is checked before it is kept: the build used the real Firebase config, and the AAB is signed by a key
  that isn't the debug key.

Uploading the AAB to Play stays a hand step, in `docs/releasing.md`.

### By hand

Building on the maintainer's machine, as ADR-035 describes, stays possible for when CI can't run, with the same tag
rules. `docs/releasing.md` says how.

## Alternatives considered

- **A "cut release" workflow** that bumps `rolabox.versionName`, commits, tags and pushes, run by hand with major,
  minor or patch. Keeps ADR-035 as it is, and the file always matches the tag. But `main` is protected, so the
  workflow needs to bypass that protection, and a tag pushed with the workflow's own token doesn't start the build:
  it needs a personal token or an app, a second secret that can push to `main`.
- **Bump by hand, and CI checks that the tag matches the file.** The simplest, and the file always matches. But it
  keeps the hand-edited number, which is what launch/16 removes.
- **`versionCode` from the run number or the commit count.** Rejected in ADR-035, for the same reasons.
- **Local builds read the version from `git describe`.** The file would go away, but Gradle would need Git when
  configuring, and a shallow clone with no tags would fail.
- **Repository secrets** instead of an environment. They are never given to forks either, but any workflow on any
  branch of the repo could read them. The environment limits them to `v*` tags.
- **A manual approval before the job gets the secrets.** Only the maintainer can push tags to the repo, so the
  approval would repeat the push.
- **Actions referenced by tag** (`@v7`), as `ci.yml` did before. Updates arrive without a PR, but so would a
  compromised release of the action, straight into the job with the secrets.
- **Gradle dependency verification** (`gradle/verification-metadata.xml`), so a changed artifact fails the build.
  The build's plugins and libraries also run with the secrets, but each is a fixed version from Maven Central or
  Google's repository, which don't let a published version change. Verification would guard against that too, at
  the cost of updating the checksums with every dependency bump. Left for later.
- **Uploading to Play from CI** with a service account. Possible later, but it adds a credential that can publish,
  and the closed track's checks are by hand anyway.

## Consequences

- A release is a tag push. No number is edited by hand, and the build doesn't depend on one laptop.
- The upload key and the Firebase config are in GitHub's secrets, as well as in the maintainer's backups. Anyone who
  can push a `v*` tag can build with them, which today is only the maintainer.
- Two releases can't share a `versionCode`, and a version lower than an earlier tag fails the workflow before Play
  would reject it.
- `gradle.properties` is behind the latest release until the bump PR is merged, and that PR needs a close and reopen
  to run its checks.
- The AAB and mapping file of every release are public, as the code they come from is.
- A deleted and re-pushed tag builds again with the same `versionCode`. Play rejects that upload, so it can't
  replace a release already sent.

## Rules

1. `[convention]` Every bundle uploaded to Play is built by the release workflow from a `v<version>` tag, except
   when CI can't build it, following the steps by hand in `docs/releasing.md`.
2. `[enforced]` The release workflow builds with the tag's version, and fails before using any secret when the tag
   isn't `vMAJOR.MINOR.PATCH` in ADR-035's form, isn't greater than every other `v*` tag, or isn't on `main`.
3. `[enforced]` The release workflow fails when the bundle was built with the placeholder Firebase config, or is
   signed by the debug key.
4. `[convention]` The upload key and the Play build's Firebase config are secrets of the `release` environment,
   whose deployment rule allows only tags `v*`. Only the job that builds the bundle names that environment, and it
   has read permission only.
5. `[enforced]` `ci.yml` names no secret: its "No secrets in CI" step fails when it does.
6. `[convention]` After a release, `rolabox.versionName` in `gradle.properties` is changed only by the release
   workflow's PR.
7. `[enforced]` Every action in every workflow is pinned to a full commit SHA, with its version in a comment: CI's
   "Actions pinned to commits" step fails when one isn't. Dependabot keeps the pins up to date.

**Conformance.** Rules 2 and 3 are steps of [the release workflow](../../.github/workflows/release.yml), rules 5 and 7
are steps of [CI](../../.github/workflows/ci.yml), and [Dependabot](../../.github/dependabot.yml) moves the pins. Rules 1, 4 and 6 are reviewed, and are steps in `docs/releasing.md`.
