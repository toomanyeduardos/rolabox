# ADR-048: App Check guards Firestore and Auth, with Play Integrity in release, tokens fetched only when Firebase is called, and enforcement turned on after the metrics

- **Status:** Accepted
- **Date:** 2026-12-02
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Supersedes:** [ADR-008](008-one-app-with-an-optional-account.md), rules 6 and 9 in part: App Check
  is a Firebase product, and its token is a Firebase request, which this ADR allows only as part of a
  request ADR-008 already allows.

## Context

The Firebase config ships in every APK, and isn't secret ([ADR-010](010-firestore-security-rules.md)).
Anyone can read its project ID and API key and call Firestore and Firebase Auth from their own
script or a modified app. The security rules keep each user's data their own, so such a client
can't read anyone else's preferences or follows. It can still:

- create accounts in bulk, and try passwords against real ones;
- make Firebase send password reset emails to any address;
- read and write its own documents as fast as it likes, spending the project's quota.

Firebase App Check closes that door. Before Firestore or Auth makes a request, the App Check SDK
asks a provider to prove that the caller is the real app, trades that proof for a short-lived
App Check token (an hour by default), and the SDKs attach it to their requests. Each product can be
switched to **enforce**, and then rejects any request without a valid token. On Android the provider
is **Play Integrity**, which passes only the app that Play signed and recognizes. Debug builds aren't
from Play, so they use the **debug provider**, which logs a secret that is registered in the console
as trusted.

Four facts shape the decision:

- **App Check can send a request by itself.** With automatic refresh on, the SDK fetches and renews
  a token in the background. The one-argument `installAppCheckProviderFactory` turns it on whenever
  Firebase's data collection flag is on, which it is by default. That would reach Firebase from
  every user, in no-account mode too, which [ADR-008](008-one-app-with-an-optional-account.md)'s
  rule 6 forbids, and rule 9 asks for an ADR for any product that sends data by itself.
- **Enforcing rejects every older app.** Rolabox 1.0.x is in production without App Check. Once a
  product is enforced, those installs can't use it until they update.
- **Enforcement on Authentication is a Preview** in Firebase's documentation. It covers Identity
  Toolkit, which every sign-in, sign-up, link, password reset, re-authentication and account
  deletion goes through. The documentation doesn't say whether it also covers the Secure Token API,
  which renews a signed-in user's ID token every hour.
- **Play Integrity has a quota,** 10,000 calls a day on the standard tier. A token lasts an hour,
  and is only fetched when Firebase is called.

## Decision

We will turn on App Check for Firestore and Firebase Authentication.

**Providers by build type.** Release builds install the Play Integrity provider. Debug builds
install the debug provider. The debug provider's artifact is a `debugImplementation` dependency, so
it is never in a release build.

**No automatic refresh.** The provider is installed with `installAppCheckProviderFactory(factory,
false)`, and nothing turns refresh on. A token is fetched only when Firestore or Auth asks for one,
right before a request of their own. So App Check adds no request that ADR-008 doesn't already
allow:

- in no-account mode and while signed out, Firestore and Auth make no request, so no token is
  fetched;
- the password reset email, ADR-008's signed-out exception, fetches a token for its own request;
- Crashlytics doesn't use App Check ([ADR-030](030-crash-reporting.md) is unchanged).

A token fetch is part of the request it is fetched for, not a request of its own, under ADR-008's
rule 6.

**Installed before anything can call Firebase.** `:common:appcheck:impl` holds the install. It
declares a `ContentProvider`, `AppCheckInitProvider`, with an `initOrder` below Firebase's own
`FirebaseInitProvider`. Android creates it after `FirebaseApp` and before
`Application.onCreate`, so the provider factory is in place before Hilt, sync, WorkManager or any
screen runs. The factory is chosen by the module's `debug` and `release` source sets, as
`:common:crashreporting:impl` chooses `NonFatalReport` ([ADR-030](030-crash-reporting.md)). It is
not a `ProcessStartTask` ([ADR-025](025-process-start-tasks.md)): the order of that set isn't
defined, and sync is started in the same `onCreate`, so a request could start before the factory
is installed. `:app` depends on the module with `implementation`, like every `:impl`, and its code
never names it.

**Only `:common:appcheck:impl` uses the App Check SDK.** No other module installs a provider or reads
a token. Firestore and Auth find App Check through Firebase's own components.

**Enforcement comes after the metrics.** The rollout is:

1. In the Firebase console, register the Android app with Play Integrity, with the SHA-256 of
   Google's app signing key. In the Play Console, link the Firebase project's Cloud project to the
   Play Integrity API. Register each developer's debug secret.
2. Release a version with App Check, with enforcement off. Firebase only counts the requests.
3. Watch App Check's metrics for Firestore and Authentication. Requests from the Play build are
   **verified**. Requests from 1.0.x are **outdated client**.
4. Enforce **Firestore** once nearly all requests are verified, and the share from outdated clients
   is small.
5. Enforce **Authentication** after it. Right then, check whether a signed-in install without a valid
   token, such as a debug build with no registered secret, keeps its session past the next hourly
   token renewal. If it doesn't, the Secure Token API is covered too, and every signed-in 1.0.x user
   is signed out within the hour: turn Auth enforcement back off until outdated clients are close to
   none.

A request without a valid token is rejected once a product is enforced. That's checked by hand with
a debug build whose secret isn't registered.

**Forks and developer builds.** A build with the placeholder config makes no request that reaches a
backend ([ADR-008](008-one-app-with-an-optional-account.md)), so App Check changes nothing there. A
developer with their own Firebase project registers their debug secret, which the debug build logs
under the `DebugAppCheckProvider` tag the first time Firestore or Auth asks for a token. Until they
do, an enforced product rejects their debug build.

## Alternatives considered

- **Keep automatic refresh on, and name App Check as a third exception to ADR-008's rule 6.**
  Tokens would always be ready, and the first request after start wouldn't wait for one. But every
  install would talk to Firebase, every hour, in no-account mode and while signed out, for nothing:
  those users make no request that needs a token. And the Play Integrity calls would come from every
  user, not just those with an account, against a daily quota.
- **Enforce Firestore only.** Sideloaded, rooted and 1.0.x installs could still sign in, and would
  only lose sync. But Auth is where the abuse the security rules can't stop happens: bulk sign-ups,
  password guessing and reset emails sent to strangers. Firestore alone protects the quota, not the
  accounts.
- **Enforce from the first release with App Check.** Simplest. But every 1.0.x user would lose sign-in
  and sync the day it shipped, before they had a chance to update.
- **Install the provider in a `ProcessStartTask`** ([ADR-025](025-process-start-tasks.md)). The usual
  place for work at process start. But a task can't run before the other tasks or before sync, so a
  Firebase request could start without a provider and be rejected once enforced.
- **Install it where `FirebaseAuth` and `FirebaseFirestore` are provided,** in `:auth:data:impl` and
  `:common:firestore`. No new module. But App Check would be set up in two places, by whichever
  module happened to be created first, and a third Firebase product would need a third copy.
- **No App Check: rely on the security rules.** Nothing to set up. But the rules only decide whose
  data a request may touch, not whether the request comes from Rolabox, and they can't stop
  sign-up spam or quota abuse.
- **Ship the debug provider in release builds, switched off by a flag.** One source set. But the
  debug provider in a release APK is exactly what Firebase warns against: a leaked secret would pass
  App Check from anywhere.

## Consequences

- A client that isn't Rolabox from Play can't sign in, create an account, ask for a reset email or
  reach Firestore, once both products are enforced.
- **Sideloaded installs, rooted or uncertified devices, and 1.0.x installs lose sign-in and sync**
  once both are enforced. No-account mode, the library, playback and podcasts keep working there:
  they don't use Firebase.
- **The first Firebase request after the process starts waits for a token,** a Play Integrity call
  that adds latency to the first sign-in or the first sync of the session.
- **Every developer with their own Firebase project registers a debug secret** to use an enforced
  product from a debug build. The README says how.
- **Auth enforcement is a Firebase Preview.** Its behavior can change, and whether it covers token
  refresh is checked during the rollout, not known in advance.
- `:app` gains a dependency on a new `:impl`, and the APK gains the App Check and Play Integrity
  libraries.
- The privacy policy ([ADR-038](038-public-web-pages.md)) names App Check and Play Integrity, which
  send Google a proof about the app and the device with each token, only when the user uses an
  account.
- App Check's endpoints are on `googleapis.com`, which [ADR-034](034-plain-http-for-podcasts.md)
  already forces to HTTPS. Its table names App Check.
- Instrumented tests use fakes for Auth and Firestore, and the rules tests use the emulator, which
  doesn't check App Check. Neither needs a token.

## Rules

1. `[enforced]` The App Check provider is installed with automatic refresh off:
   `installAppCheckProviderFactory` is always called with a second argument of `false`, and
   `setTokenAutoRefreshEnabled` is never called with anything but `false`. The Detekt rule
   `AppCheckAutoRefresh` reports any other call.
2. `[enforced]` Only `:common:appcheck:impl` depends on the App Check SDK, and the debug provider
   (`firebase-appcheck-debug`) is only ever a `debug` dependency. `ModuleRules.kt` fails the build
   otherwise.
3. `[convention]` Release builds install the Play Integrity provider, and debug builds the debug
   provider. The choice is made by `:common:appcheck:impl`'s `debug` and `release` source sets, not
   by a flag.
4. `[convention]` The provider is installed by `AppCheckInitProvider`, before `Application.onCreate`,
   with an `initOrder` below `FirebaseInitProvider`'s. Nothing else installs a provider.
5. `[convention]` A product is enforced in the console only after its metrics show the Play build's
   requests verified and few from outdated clients: Firestore first, then Authentication.

**Conformance.** Rule 1 is checked by `AppCheckAutoRefresh` in `build-logic/detekt-rules`, which runs
on every module, with its own tests. Rule 2 is checked by `ModuleRules.kt` when the build is
configured, with cases in `ModuleRulesTest`. Rules 3 and 4 are reviewed. Rule 5 is the console's,
and is reviewed with each change to enforcement. That no-account mode fetches no token follows from
rule 1 and ADR-008's rule 6, whose tests (`AuthSyncUserProviderTest`, `SyncTriggersTest`,
`SyncRunnerTest`) cover that no Firestore or Auth request is made. That a release build is verified,
and that an enforced product rejects a debug build with no registered secret, is checked by hand
during the rollout.
