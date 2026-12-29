# Releasing Rolabox

How a release is built, signed and uploaded to Google Play, and how the upload key is kept. The
decisions behind these steps are in [ADR-008](adr/008-releases-and-the-store.md). Pushing a tag
`v<version>` builds the signed bundle in CI, with the tag's version; uploading it to Play is by hand.
Building the bundle by hand is only for when CI can't.

## The keys

- **App signing key:** generated and held by Google through Play App Signing. Nobody outside Google
  ever has it, so it can't be lost.
- **Upload key:** held by the maintainer, signs every bundle uploaded to Play. Used for nothing but
  Rolabox.
- **Debug key:** signs debug builds, and release builds when no upload key is configured. Play
  rejects anything it signs.

## One-time setup

### 1. Create the upload key

Choose a folder outside the repo for the keystore, and an alias for the key. Neither is written in
the repo (ADR-008, rule 3): the commands below use `<keystore>` for the keystore's path and
`<alias>` for the alias, and you note your real ones in the password manager entry (step 2).

`keytool` asks for one password: use a strong, generated one.

```bash
keytool -genkeypair -v -keystore <keystore> -storetype PKCS12 -alias <alias> -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Rolabox"
```

- RSA 4096, PKCS12, valid for 30 years (ADR-008).
- With PKCS12, the key password is the keystore password: `keytool` doesn't ask for a second one.
  Use the same value for both properties below.
- Never put the keystore inside the repo. `.gitignore` ignores `*.jks`, `*.keystore` and `*.p12`,
  and CI fails if one is tracked, but keeping it outside the checkout is what keeps it safe.

### 2. Back it up

Right after creating it, before the first upload:

- **The password:** in the password manager, in one entry named "Rolabox upload key" with the
  alias, the keystore's path, and a note of where the keystore copies are. With PKCS12 the key password is the keystore
  password.
- **The keystore file:** one copy in private cloud storage, and one on offline storage kept apart
  from the machine that builds releases. The file is useless without the password, which is kept
  apart from it.

Check that the saved password opens the keystore, while a typo is still cheap to fix:

```bash
keytool -list -keystore <keystore> -alias <alias>
```

It should list your alias as a `PrivateKeyEntry`. Run `chmod 600` on the keystore so only you
can read it. If a copy changes (a new key after a reset), update all of them.

### 3. Tell Gradle where it is

Add these to `~/.gradle/gradle.properties`, the one in your home folder, never the repo's:

```properties
rolaboxUploadStoreFile=<keystore, as an absolute path>
rolaboxUploadStorePassword=<password>
rolaboxUploadKeyAlias=<alias>
rolaboxUploadKeyPassword=<password>
```

The path must be absolute: Gradle doesn't expand `~`. Both passwords are the same one, since
PKCS12 has only one. Run `chmod 600 ~/.gradle/gradle.properties` so only you can read it.

Set all four or none. With none, release builds are signed with the debug key and the build warns
that Play will reject them. With only some, the build fails and names the missing ones. On CI the
same values come from the `release` environment's secrets (step 7).

### 4. Enrol in Play App Signing (with launch/10)

Create the app in Play Console with these settings:

- **Name:** Rolabox
- **Package:** `com.eduardoflores.rolabox`, set by the first bundle you upload
- **Default language:** English (United States), en-US
- **App or game:** App
- **Price:** Free
- **Category:** Music & Audio

The developer account's public name and contact email are the ones in the privacy policy.

Upload the first bundle to **internal testing**. When Play asks about app signing, keep the
default: **let Google generate and manage the app signing key**. Don't upload one. The first
bundle you upload registers your upload key. The App content forms are in "Play Console
declarations" below. Play asks for the foreground service declarations only after a bundle that
uses them is uploaded.

Internal testing isn't reviewed. So until a closed test release has been sent for review and
approved, internal testers see the app as "com.eduardoflores.rolabox (unreviewed)", with no icon or
description, and "Send app for review" stays grayed out. Play didn't generate a pre-launch report
for the internal upload either. It runs on the first closed test upload.

### 4b. Set up the closed test (with launch/11)

The developer account is personal and older than November 2023, so Play's rule of 12 testers for
14 days before production doesn't apply. The closed test is there for the review, the pre-launch
report, and real testers. Console paths go after the app's URL, `…/app/<app id>/`.

1. **`closed-testing`** → **Manage track** on "Closed testing – Alpha".
2. **Countries / regions:** United States.
3. **Testers:** an email list named "Rolabox closed test", with each tester's Google account. Its
   **feedback email** is the contact email in the privacy policy. The opt-in link on this tab only
   works once a release on the track is approved.
4. **Create new release** and upload the bundle there, rather than adding an earlier one from the
   library. A saved release can't be edited: create a new one, which replaces the draft.
5. **`publishing`** → **Send changes for review.** The first review covers everything at once: the
   store listing, App content, countries and the release. Google says up to 7 days; 1.0.1's took under an hour. Check **Submission activity** on that page for its status. With managed
   publishing off, an approved release goes live by itself.

What Play reported on the first closed release (1.0.0, 2026-11-23):

- **"Required hardware feature declarations are restricting your app's availability":
  `android.hardware.screen.portrait`.** This blocks sending for review. The portrait lock (ADR-005)
  makes Android assume a portrait screen is required, so the manifest declares it with
  `android:required="false"`. Fixed in 1.0.1. The lock itself stays.
- **"This App Bundle contains native code, and you've not uploaded debug symbols."** Only a warning,
  so ignore it. The only native libraries are AndroidX's (`libandroidx.graphics.path.so` and
  `libdatastore_shared_counter.so`), which ship stripped, so there are no symbols to upload.

### 5. Register the key fingerprints in Firebase (with launch/02)

Sign in with Google checks the SHA-1 of the key that signed the installed APK. In the Firebase
project of the Play build, add the SHA-1 and SHA-256 of:

- **The app signing key:** copy them from Play Console, under the app's App signing page.
- **The upload key,** so a locally built signed release can sign in during the smoke test:

```bash
keytool -list -v -keystore <keystore> -alias <alias> | grep -E "SHA1:|SHA256:"
```

They go in Firebase console → Project settings → the Android app → **Add fingerprint**. You can
also add them from `firebase/`:

```bash
npx firebase apps:list ANDROID --project <project-id>
```

```bash
npx firebase apps:android:sha:create <app-id> <sha> --project <project-id>
```

```bash
npx firebase apps:android:sha:list <app-id> --project <project-id>
```

The list should show the SHA-1 and SHA-256 of both keys, so at least four. If your debug key is
registered for development sign-in, it's two more. The fingerprints are public, not secrets.

Sign in with Google checks them on Google's side, so a bundle already on Play starts working once
they're added. You don't need to rebuild it. Still, download `google-services.json` again and
replace `app/google-services.json` before the next build: each fingerprint adds an Android OAuth
client to it.

Check the fingerprint against the app Play actually installed, because the one shown in Play
Console may not be the key that signs the APKs. Play can sign with a newer key in a rotation
lineage, as it did for 1.0.0. Install from Play, connect the phone, then pull the APK and print its
certificate:

```bash
adb pull "$(adb shell pm path com.eduardoflores.rolabox | head -1 | sed 's/package://' | tr -d '\r')" base.apk
```

```bash
apksigner verify --print-certs base.apk | grep -E "SHA-1|SHA-256"
```

If its SHA-1 isn't in the Firebase list, add its SHA-1 and SHA-256 too. Without it, Sign in with
Google fails with `[28444] Developer console is not set up correctly` in logcat, which the app
shows as "No account found on this device".

The Play build uses the same Firebase project as development (ADR-003), and the release build reads
the real `app/google-services.json` from your checkout, as a debug build does.

### 6. Deploy the Firestore rules (with launch/02)

The production project runs the rules in the repo, never ones edited in the console (ADR-003). From
`firebase/`, after `npm ci` and `npx firebase login`:

```bash
npm run deploy:rules -- --project <project-id>
```

It runs the emulator tests first and deploys only if they pass. Then check what's deployed:

```bash
npm run rules:check -- --project <project-id>
```

It prints a diff and fails if the deployed rules aren't `firebase/firestore.rules`. Run the deploy
again whenever the rules change.

### 7. Set up the release workflow (with launch/16)

The [Release workflow](../.github/workflows/release.yml) builds the bundle when a `v*` tag is pushed
(ADR-008). It reads the upload key and the Firebase config from secrets of a GitHub environment that
only `v*` tags can use. Nobody can read a secret back, not even you, and GitHub hides their values
in the logs. PRs, forks and branches never get them.

1. **Create the environment:** GitHub → the repo → Settings → Environments → **New environment**,
   named `release`. Under **Deployment branches and tags**, choose **Selected branches and tags**,
   and add a rule of type **Tag** with the pattern `v*`. Leave required reviewers off.
2. **Add its secrets** (Environment secrets, in that environment, not repository secrets). Copy each
   encoded file straight into the clipboard, so it never lands in a file or your shell history:

   ```bash
   base64 -i <keystore> | pbcopy
   ```

   → `UPLOAD_KEYSTORE_BASE64`

   ```bash
   base64 -i app/google-services.json | pbcopy
   ```

   → `GOOGLE_SERVICES_JSON_BASE64`

   Then `UPLOAD_STORE_PASSWORD` and `UPLOAD_KEY_PASSWORD` (the same password, with PKCS12), and
   `UPLOAD_KEY_ALIAS`, from the password manager entry (step 2). Clear the clipboard afterwards.
3. **Let the workflow open the version PR:** Settings → Actions → General → Workflow permissions →
   tick **Allow GitHub Actions to create and approve pull requests**.
4. **Protect the tags:** Settings → Rules → Rulesets → **New tag ruleset**, targeting `v*`, with
   **Restrict creations**, **Restrict updates** and **Restrict deletions**, and you as the only
   bypass. Then only you can start a release, and a release tag can't be moved.

If the key is reset (below) or the Firebase config is downloaded again, update its secret too.

## Each release

1. **Tag the release** on `main`, with the next version, and push the tag. The tag is the version
   (ADR-008): `vMAJOR.MINOR.PATCH`, and the build derives `versionCode` as
   `MAJOR * 10000 + MINOR * 100 + PATCH`. It has to be greater than every earlier tag, since every
   upload needs a version no earlier upload had, even a rebuild of the same code. `MINOR` and
   `PATCH` go up to 99. Don't edit `gradle.properties`.

   ```bash
   git switch main && git pull
   ```

   ```bash
   git tag v1.0.3
   ```

   ```bash
   git push origin v1.0.3
   ```
2. **Wait for the Release workflow** (GitHub → Actions → Release). It fails before building if the
   tag isn't a release tag, isn't greater than every earlier one, or isn't on `main`: delete the tag
   (`git push origin :v1.0.3` and `git tag -d v1.0.3`) and tag again. It also fails if the bundle
   was built with the placeholder Firebase config or signed by the debug key: check the
   environment's secrets (setup step 7).
3. **Download the bundle** from the draft release it made (Releases → `v1.0.3`, a draft only you
   see): `rolabox-1.0.3.aab`, and `rolabox-1.0.3-mapping.txt`. The run's `rolabox-1.0.3` artifact
   has the same two files. The mapping file is also inside the AAB, so Play Console deobfuscates
   crashes, and the build uploaded it to Crashlytics (ADR-002).
4. **Check the signature:**

   ```bash
   jarsigner -verify -verbose -certs rolabox-1.0.3.aab
   ```

   It should say `jar verified.` and be signed by your upload key's name, not `CN=Android Debug`.
5. **Smoke-test** a minified build on a device (launch/15).
6. **Check the production rules:** `npm run rules:check -- --project <project-id>` from
   `firebase/` passes (setup step 6).
7. **Upload the `.aab`** to the Play Console track. Never upload an APK.
8. **Check the build from Play:** install it from the track, and check that Google sign-in,
   email/password sign-in and preference sync work. Google sign-in failing only here means the
   app signing key's fingerprints are missing from Firebase (setup step 5). A few hours later, check
   that Firebase → App Check → APIs shows **verified** requests for Cloud Firestore and
   Authentication (ADR-003). Only a build installed from Play can be verified. Invalid requests mean
   the SHA-256 registered in App Check isn't the installed app's (setup step 5), or the Cloud project
   isn't linked to the Play Integrity API in Play Console.
9. **Promote it to production** (next section) once the smoke test passes on the build from Play.
10. **Merge the version PR** the workflow opened, "Set rolabox.versionName to 1.0.3", so local
    builds have the released version. CI doesn't start by itself on a PR a workflow opened: close
    and reopen it to run CI, then merge it.
11. **Publish or delete the draft release.** Publishing it makes the AAB and mapping file public,
    which is fine: the code is too.

### If CI can't build it

Build it on your machine instead, from the tag, with the signing values from setup step 3 set and
the real `app/google-services.json` in the checkout, passing the tag's version:

```bash
git switch --detach v1.0.3
```

```bash
./gradlew :app:bundleRelease -Prolabox.versionName=1.0.3
```

The bundle is `app/build/outputs/bundle/release/app-release.aab`. If the build printed "This release
is signed with the debug key", the signing values aren't set; if it printed "Firebase config: the
placeholder", `app/google-services.json` is missing, so sign-in won't work and Crashlytics gets no
mapping file. Don't upload either. Then go on from step 4, and open the version PR yourself.

## Promote to production

Production gets the same release that was tested on the closed track, promoted, never a new
upload. That way the build users install is the one the smoke test (launch/15) passed. The
developer account is personal and older than November 2023, so production needs no closed-test
period first. Console paths go after the app's URL, `…/app/<app id>/`.

**Uploading straight to production** also works, and is how 1.0.2 (10002), the first production
release, went out without the closed track: **`tracks/production`** → **Create new release** →
upload the bundle, or **Add from library** to pick one already uploaded. The rest is steps 2 and 4
to 8 below. The build then reaches users without the smoke test on a Play install, so run it on the
live install as soon as the release is out.

1. **Check the closed release is the one you tested:** on **`closed-testing`**, the release on
   "Closed testing – Alpha" shows the version you installed from Play, for example `1.0.2 (10002)`,
   and its status is **Available to selected testers**.
2. **Countries, the first time only:** **`tracks/production`** → **Countries / regions** → add
   them. Later releases keep the list.
3. **Promote:** on **`closed-testing`**, open the release → **Promote release** → **Production**.
   This creates a production release with the same bundle, without uploading it again.
4. **Release notes:** write what changed for users, in plain words, inside the language tag Play
   pre-fills:

   ```text
   <en-US>
   First release.
   </en-US>
   ```

5. **Rollout:** choose a staged rollout percentage (for example 20%) to reach a share of users
   first, or 100%. A staged rollout can be raised, or halted if Crashlytics shows a new crash, from
   `tracks/production`. A halted rollout keeps its users on that build, and the fix is a new version.
   Play offers no staged rollout on an app's first production release: that one goes to 100%.
6. **Save → Review release.** Fix every error. Warnings that only repeat ones the closed release
   had (missing native debug symbols, see section 4b) can be ignored. Then **Save and publish**: a
   draft release isn't listed under "Changes not yet sent for review" until you do.
7. **`publishing`** → **Send changes for review.** Store listing changes waiting in the console go
   into the same review. Check **Submission activity** for its status. Google says up to 7 days, and
   a first production review can take longer than a test one. Managed publishing is off, so an
   approved release goes live by itself.
8. **When it's live:** the listing at
   `https://play.google.com/store/apps/details?id=com.eduardoflores.rolabox` opens when logged out
   (search can take a few hours to show it), and the README's "Get it on Google Play" badge
   works. Watch Crashlytics and **`vitals/overview`** for the first days, and raise a staged rollout
   once they look clean.

**If the review rejects it,** Play emails the policy and the reason, which also shows under
**`policy-status`** (Policy status). Fix it. If the fix is in the code, ship a new version through
the closed track and the smoke test again. If it's a console answer or the listing, edit it and
send the changes again. Record what Play rejected, and how it was fixed, in this file.

### Add countries later

Countries belong to the production track, not to a release, so adding them needs no new build or
release, only a submission. v1 went out to the United States only. Before adding a country, check:

- Google's country-specific requirements:
  https://support.google.com/googleplay/android-developer/answer/6223646
- For EU countries, the Digital Services Act trader / non-trader declaration on the developer
  account.
- That the privacy policy and the Data safety answers still hold for users in that country.
- Whether the testing tracks should follow production's countries. They sync with production by
  default.

Then:

1. **`tracks/production`** → **Countries / regions** → **Add countries / regions** (or **Edit
   countries / regions**), and save.
2. **`publishing`** → **Send changes for review**, if the change is listed under "Changes not yet
   sent for review". Managed publishing is off, so the app shows up in the new countries once the
   review approves it.

## Play Console declarations

What Rolabox answers in Play Console → Monitor and improve → Policy and programs → **App
content** (or `app-content/overview` at the end of the app's console URL). The privacy policy
(`site/privacy/`) and the Data safety answers must say the same thing (ADR-008, rule 13). So a
change that updates the policy also updates this section and Play Console, in the same PR.

### Privacy policy and app access

- **Privacy policy URL:** `https://toomanyeduardos.github.io/rolabox/privacy/`
- **App access:** all functionality is available without special access. The account is optional,
  and anyone can create one in the app.

### Ads, IDs and app categories

| Declaration | Answer |
| --- | --- |
| Ads | The app contains no ads |
| Advertising ID | Not used. The merged release manifest has no `com.google.android.gms.permission.AD_ID` |
| Target audience | 18 and over. Not designed to appeal to children (the policy: not directed at children under 13) |
| News app | No |
| Government app | No |
| Financial features | None |
| Health apps | None |

### Content rating

Questionnaire category: **All other app types**. No violence, sexual content, profanity, drugs or
gambling. Users can't interact with each other or exchange content, the app doesn't share the user's
location, and it sells nothing. Podcasts are shows the user picks from Apple's public directory,
played as they are published, and Rolabox hosts none of them.

### Foreground services

Each declaration has a video: a YouTube (unlisted) or Google Drive link that plays without signing
in.

| Service | Type | Play's use case | What the video shows |
| --- | --- | --- | --- |
| `PlaybackService` (`:device:playback:impl`, ADR-006) | `mediaPlayback` | Media playback | A song playing, the app sent to the background, the media notification with playback continuing, then pausing from the notification |
| `EpisodeDownloadService` (`:device:playback:impl`, ADR-007) | `dataSync` | Network transfer: download | A podcast episode starting to download, the app sent to the background, the download notification until it finishes |

Record each on a device, for at most 3 minutes, and stop with Ctrl-C:

```bash
adb shell screenrecord /sdcard/fgs-media-playback.mp4
```

```bash
adb pull /sdcard/fgs-media-playback.mp4
```

A new foreground service type needs a new declaration and video before the release that adds it.

### Permissions

`READ_MEDIA_AUDIO`, and `READ_EXTERNAL_STORAGE` up to API 32 (ADR-006), read the music library,
which is the app's core functionality. Play has no declaration form for either. The forms are only
for photos and videos, all files, SMS and call log, location and the like.

### Data safety

- **Collects or shares user data:** yes.
- **All user data is encrypted in transit:** yes. Firebase, Crashlytics, Apple, MusicBrainz and the
  Cover Art Archive are reached over HTTPS. The plain HTTP that ADR-007 allows reaches only podcast
  hosts, and carries no user data.
- **Account creation:** username and password, and OAuth (Google).
- **Users can ask for their data to be deleted:** yes. In the app, and at
  `https://toomanyeduardos.github.io/rolabox/delete-account/` (ADR-003, ADR-008).
- **Shared:** nothing. Firebase is Rolabox's service provider, which Play doesn't count as sharing.
  A podcast search goes to Apple only because the user searches, which is Play's exemption for a
  transfer the user starts and expects. So it's collected, but not shared.
- **Processed ephemerally:** yes for in-app search history, which goes to Apple only to get results
  and isn't stored. No for every other type.

| Data type | Collected | Required or optional | Purpose | The policy's row |
| --- | --- | --- | --- | --- |
| Personal info → Email address | Yes | Optional: only with an account | Account management | Email address … only if you create an account |
| Personal info → Name | Yes | Optional | Account management | Name (Google sign-in) |
| Personal info → User IDs | Yes | Optional | Account management | Account ID |
| Personal info → Other info | Yes | Optional | Account management | Profile photo link (Google sign-in) |
| App activity → Other actions | Yes | Optional | App functionality | Settings, the podcasts you follow, the episode order you choose, and the episodes you listened to and where you are in each, only while signed in |
| App activity → In-app search history | Yes | Optional | App functionality | The text of a podcast search, sent to Apple's iTunes Search API |
| App info and performance → Crash logs | Yes | Required | Analytics | Crash reports: stack trace |
| App info and performance → Diagnostics | Yes | Required | Analytics | Crash reports: device model, Android version, app version |
| Device or other IDs | Yes | Required | Analytics; Fraud prevention, security, and compliance | Crash reports: installation IDs (ADR-002). A check that the app is Rolabox from Google Play, and a summary of whether your device is genuine: App Check and Play Integrity, only with an account (ADR-003) |

**Not declared, and why.** The policy describes these, but they aren't user data in Data safety's
sense:

- **An album's title and artist, sent to MusicBrainz and the Cover Art Archive** when Online Artwork
  is on. This is catalog data about a published album, not about the user, and nothing links it
  to them.
- **Podcast feeds, images and audio, fetched from each show's host.** These are downloads of
  public content. The hosts see only the request and the IP address.
- **Android backup** goes to the user's own Google account, under Android's control, not Rolabox's.

## Store listing text

The text of Play Console → Grow users → Store presence → Default store listing (launch/12). Change it
here first, then paste it into Play, so the listing and the app change together. Play's limits are
30, 80 and 4000 characters. Don't claim a feature the release doesn't have, and don't repeat
keywords to rank.

Rolabox is drawn after a click-wheel player, so the listing says whose it isn't, as About → Legal
does in the app (card 96). The full description ends with that line. Apart from it, the name, short
description, full description, icon, feature graphic and screenshots don't use the word "iPod",
"Click Wheel", Apple's logo or any other Apple mark, and no other company is named, so nothing
suggests the app is anyone else's.

**App name** (29):

```text
Rolabox: Offline Music Player
```

**Short description** (79):

```text
A music player with a scroll wheel, for the music you own. Offline, no account.
```

**Full description** (1298):

```text
Rolabox plays the music you already have: the audio files on your phone. There's no catalog to browse, no subscription and no ads.

It looks like a hardware player, not a streaming app: a brushed aluminum body, a backlit LCD-style display, and a wheel you turn to move through lists and press to choose. Turn on the clicker and every step of the wheel clicks.

YOUR MUSIC
• Browse by artist, album, song or genre
• Shuffle all your songs from the main menu
• Shuffle and repeat, for a song or the whole queue
• Missing album covers can be downloaded from an open online archive, or turned off in Settings

PODCASTS
• Search for shows and follow them
• Episodes download to your phone before they play

WORKS WITHOUT AN ACCOUNT
Rolabox works fully without an account. If you add one, your settings and the shows you follow sync between your devices, and you can delete the account and its data from the app at any time.

MAKE IT YOURS
• Light or dark, or follow the system
• Choose which rows the main menu shows

OPEN SOURCE
Rolabox is open source, under the Apache 2.0 license: https://github.com/toomanyeduardos/rolabox

Rolabox is an independent app. It is not affiliated with, endorsed by or sponsored by Apple Inc. iPod is a trademark of Apple Inc., registered in the U.S. and other countries.
```

## Store icon and feature graphic

Play's 512 × 512 icon and 1024 × 500 feature graphic are rendered with the screenshots (ADR-008),
by `./gradlew storeScreenshots`, as `build/store-screenshots/play/icon-512.png` and
`feature-graphic.png`. The icon is the launcher icon's two layers, edge to edge; Play rounds the
corners itself. The feature graphic has its own aluminum background, so it reads on Play's light
and dark themes. Upload both in Default store listing → Graphics, and redo them when the launcher
icon or the device's look changes.

The icon is a 32-bit PNG, with alpha, as Play asks. The feature graphic and every screenshot are
24-bit PNGs, with no alpha, because Play takes them only that way. `shootGraphic(alpha = true)` is
the icon's switch, and nothing else sets it.

## Store and README screenshots

The Play listing's screenshots and the README's are rendered by Paparazzi on the JVM, at a Galaxy
S24's 1080 × 2340, with room for its status and 3-button navigation bars, in light and in dark
(ADR-008). Redo them when a screen they show changes, and before a
release whose listing should show it.

1. **Get the README's art,** once per machine. The README set shows real music and a real podcast,
   whose art is never committed. It lives in `.screenshots-local/` at the root of the repo, which
   Git ignores. Without these files the README cases are skipped, and the Play set is still made.

   | File | What | Where it comes from |
   | --- | --- | --- |
   | `u2-best-of-1990-2000.jpg` | U2, *The Best of 1990-2000* | Cropped from a phone screenshot of Now Playing; ask the maintainer, or crop the cover from your own copy to a square |
   | `the-daily-2026-11-01.jpg` | *The Daily*, "Want to Enjoy Music More? Go For a Run." (1 Nov 2026) | The episode's `itunes:image` in the feed, `https://feeds.simplecast.com/54nAGcIl` |

   ```bash
   mkdir -p .screenshots-local
   curl -L -o .screenshots-local/the-daily-2026-11-01.jpg https://image.simplecastcdn.com/images/12d3db32-0c1e-4c49-b672-cf6fe68edf5d/c7ad2106-c464-4c75-9045-5849873dd050/640x640/3000241103_km_nyc_marathon_f_633966.jpg
   ```

2. **Render them:**

   ```bash
   ./gradlew storeScreenshots
   ```

   The images are in `build/store-screenshots/play/` and `build/store-screenshots/readme/`, each
   screen as `<name>_Light.png` and `<name>_Dark.png`.

3. **Upload the Play set** in Play Console → Grow users → Store presence → Default store listing →
   Phone screenshots. Play takes 2 to 8, each side between 320 and 3840 px, at most 2:1; four or
   more at 1080 px or more make the app eligible for Play's recommendations. There are 9 screens,
   so leave one out. The suggested 8, in this order, are `01` to `04` and `06` to `09`: main menu,
   artists, an album's songs, Now Playing, Settings, sign in, a show's episodes, and Now Playing an
   episode. Mix light and dark so the listing shows both, for example light for the odd numbers
   and dark for the even ones.

4. **Update the README's images,** if they changed:
   - Images with no real art (`play/01-main-menu`, `play/06-settings`,
     `readme/songs-u2-best-of` and `readme/show-the-daily`) are copied to `docs/images/readme/`
     and committed. Git LFS tracks them.
   - Images with real art (`readme/now-playing-u2` and `readme/now-playing-the-daily`) are never
     committed. Drag them into a comment on a GitHub issue or pull request, and paste the
     `https://github.com/user-attachments/assets/…` URLs that GitHub makes into the README's
     `<picture>` blocks.

**Adding a screen.** Add a `@Test` to the `StoreScreenshotTest` of the module that owns the screen,
or create one that extends `StoreScreenshot`, and call `shoot(StoreSet.Play or StoreSet.Readme,
"<name>") { … }` with the screen in its `RolaboxTheme` and `DeviceScreen`. Play cases use only
made-up names and `colorMixCover` art. README cases may use real names and `localArtwork("<file>")`,
with the file added to the table above.

## If the upload key is lost or leaked

The app signing key is Google's, so the app is safe: only the upload key has to be replaced.

1. Make a new upload key, as in step 1 of the setup.
2. Export its certificate:

   ```bash
   keytool -export -rfc -keystore <keystore> -alias <alias> -file <folder outside the repo>/upload_certificate.pem
   ```

3. In Play Console, open the app's App signing page and request an upload key reset, attaching
   `upload_certificate.pem`. The account owner has to make the request. Google takes a few
   days, and until the new key is active, no update can be uploaded.
4. Once it's active, update `~/.gradle/gradle.properties`, both backups, the `release`
   environment's `UPLOAD_*` secrets (setup step 7), and the upload key's fingerprints in Firebase.
   Delete `upload_certificate.pem`.

A leaked key should be reset right away: until then, whoever has it and the passwords can upload a
bundle that Play accepts. The same goes if the GitHub account, or the `release` environment's
secrets, may have leaked.
