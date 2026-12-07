# ADR-001: Modules by product area, layers reached through abstractions, and Hilt

- **Status:** Accepted
- **Date:** 2026-09-24
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-001 (layered architecture), ADR-003
  (module boundaries), ADR-004 (convention plugins), ADR-005 (Hilt), ADR-009 (UI-bound SDKs),
  ADR-014 (area UI modules), ADR-020 (modules by product area), ADR-021 (data flow through layers),
  ADR-022 (data source sub-parts), ADR-025 (process start tasks), ADR-033 (the shared Firestore
  module) and ADR-050 (implementations named `Impl`), with every later revision applied (ADR-000).
  Rules 1 to 20 keep their former ADR-020 numbers.

## Context

Rolabox has two product areas. **Auth** decides whether the user may reach the device, by signing in
or by choosing no-account mode (ADR-003). **The device** is the music and podcast player, and starts
once auth has granted access. Each should be a unit with a public surface that can be read, tested
and built on its own, and `:app` should stay a thin composition root that doesn't grow with every
screen.

An earlier layout sorted modules into `:feature:*` and `:core:*`. It forced anything that knew about
more than one feature into `:app`, spread one area over three places, and let `:core` depend on
product areas. Within each area, screens must never compile against an SDK such as Firebase, and
each step from the screen to the data source should be replaceable in tests.

## Decision

### Modules are grouped by product area, and split into parts

```
:app                                   the composition root
:auth:data:{api,impl,testing}          the account: repository, models, errors, use cases
:auth:ui:{api,impl}                    sign-in, account creation, password reset
:auth:settings:impl                    the account section of the device's settings
:device:host                           the device's mechanism: screen stack, wheel routing (ADR-005)
:device:ui:{api,impl}                  the device's assembly: entries, the main menu, the exits
:device:settings:{api,impl}            the settings list and its slots
:device:library:…                      the music library: index, artwork, covers (ADR-006)
:device:music:ui:{api,impl}            the music screens
:device:playback:…                     playback state, engine, service, queue (ADR-006)
:device:playback:ui:{api,impl}         Now Playing
:device:podcasts:…                     shows, episodes, follows, the directory (ADR-007)
:device:podcasts:ui:{api,impl}         the podcast screens
:common:util                           dispatchers, scopes, exception-to-error helpers
:common:designsystem                   the visual language (ADR-004)
:common:testing                        Hilt test runner, MainDispatcherRule
:common:firestore                      the Firestore provider and its error conversion
:common:crashreporting:impl            Crashlytics (ADR-002)
:common:appcheck:impl                  App Check (ADR-003)
:common:{storage,sync,userdata}:…      storage, the sync mechanism, the preferences
```

An area is made of **parts**, split the same way everywhere:

- **`:api`**: the part's public surface, a JVM module. For a data part: interfaces, models, error
  types and use case interfaces. For a part with screens: its keys, its **entry contract** and the
  plain types `:app` provides to it, such as `SignInConfig`.
- **`:impl`**: implements the `:api` and binds it with Hilt; for a part with screens, the screens
  and ViewModels.
- **`:testing`**: fakes of the `:api`.

A part has no empty module. `:common:util`, `:common:designsystem`, `:common:testing`,
`:common:firestore` and `:device:host` aren't split, because they have nothing to hide behind an
interface. Packages mirror module paths, and every type lives in the `:api` of the part that owns
it: there is no shared model module.

**Data sources are sub-parts.** A data part's local side is `:<part>:local:{api,impl}` and its
remote side `:<part>:network:{api,impl}`, each only when it exists. `:local` knows how data is
stored on the phone (a part's Room database is in its `:local:impl`); `:network` knows the remote
SDK. A sub-part's `:api` belongs to its part and is seen only by the part's `:impl` and `:testing`
and its own `:impl`. The part's repositories read and write the local side only; its `Syncer` and
its WorkManager work that fetches data into the local side use both.

**The owner of synced data syncs it.** `:common:sync:api` declares the `Syncer`; each part with
synced data implements it in its `:impl` and adds it to a Hilt set that `:common:sync:impl`
declares. Sync is a mechanism that names no data. A `:network:api` of synced data is called only by
its part's `Syncer`, so the sync path stays the only path to Firebase (ADR-003).

**`:common:firestore`** provides `FirebaseFirestore` and turns Firestore's exceptions into
`RemoteError`, which logs them and reports rejections (ADR-002). It knows no path, document or
transaction. Only `:network:impl` modules depend on it, inject Firestore lazily, and use
Firestore's own API for their documents.

### Who may depend on whom

| Module | May depend on |
| --- | --- |
| `:app` | Every `:impl`, so Hilt can assemble the graph. In code, only `:auth:data:api`, `:auth:ui:api`, `:device:ui:api` and `:common`. Its tests, also what rule 13 lists |
| An `:api` | Other `:api` modules it may see, `:common:util` |
| An `:impl` | `:api` modules it may see, `:common:util`, `:common:designsystem` when it has screens, `:device:host` for a `:device` part with device screens, `:common:firestore` for a `:network:impl` |
| A `:testing` | Its own `:api`, and the `:api` modules whose types its fakes use |
| `:device:host` | `:common:designsystem`, `:common:util` |
| `:common:*` | `:common:*` only |

- **`:common` depends on nothing outside `:common`.** When it needs something from a product area,
  it declares an interface in its own `:api` and the area implements it, as sync's "the user to sync
  for, or nobody" is implemented by `:auth:data:impl`.
- **The device never depends on auth.** Auth depends on the device in one place:
  `:auth:settings:impl` contributes the account section through `:device:settings:api`.
- **A parent sees its children's `:api`**, and maps their exits to keys. Parts never name a
  sibling's keys.
- Project modules are declared with `implementation`, never `api`, and every module declares each
  project module whose types its code uses.

### Every layer is reached through an abstraction

```
Screen composable           stateless: takes state and lambdas
      ▲ state   │ actions
Route composable ─────────▶ abstract SignInViewModel ◀──── SignInViewModelImpl
                                                                  │ injects
                            SignInUseCase, AuthRepository  ◀──────┘
                            (interfaces, in :auth:data:api)
                                      ▲ implemented by
                            SignInUseCaseImpl, FirebaseAuthRepository  (in :auth:data:impl)
                                      │ inject
                            PreferencesStore (interface, in :common:storage:api)
                                      ▲ implemented by
                            DataStorePreferencesStore (in :common:storage:impl)
```

- **ViewModels.** Each screen's ViewModel is an abstract class that extends `ViewModel` and declares
  only its UI state, as a `StateFlow`, and one function per action. `…ViewModelImpl` extends it, is
  `@HiltViewModel`, and injects only interfaces from `:api` modules. Composables are typed with the
  abstract class; the concrete one is named only in the part's entry. Both live in the `:impl`.
- **Use cases are optional.** A ViewModel may inject a repository directly. A use case exists only
  when it combines more than one repository, is needed by more than one ViewModel, or holds a
  business rule that isn't presentation logic. It's pure logic with no I/O of its own: an interface
  in the `:api` of the part that owns its outcome, implemented by an `internal` `…UseCaseImpl` in
  that part's `:impl`. When one exists, ViewModels use it for that operation. There is no shared
  domain module.
- **Data.** Repository interfaces are in a part's `:api` and implemented in its `:impl`, which
  reaches other layers (storage, sync, the network) only through their `:api`. Storage and
  transport types stay in the `:impl` and are mapped at its boundary.
- **Naming.** The only implementation of an interface is `<Interface>Impl`, unless its name says
  which backend or role it is (`Room…`, `Firestore…`, `Cached…`). Nothing is named `Default…`.

### SDK steps that need an Activity live in the UI

A flow such as Google sign-in is split into a **UI step**, made from the `:impl` of a part with
screens (or `:app`) where an `Activity` exists, which turns the SDK's result into a plain value the
`:api` defines (a token), and a **data step**, which the ViewModel passes through the `:api` to the
data `:impl`. The UI step's outcomes (the user closed the sheet) are its own results, shown by the
screen, not cases of the area's error type. Configuration only `:app` knows, such as the Web client
ID, is provided by `:app` through Hilt in a plain type declared in the `:api` of the part with
screens. A UI step that reaches the network runs only when the user starts it and doesn't change
no-account mode. Calls of the same SDK that need no `Activity`, such as clearing Credential
Manager's state on sign-out, stay in the data `:impl`.

Sign-in providers are provider-neutral to their callers (`SignInProvider`, `SignInStepResult`,
`SignInButton`); each provider's SDK, branding and configuration live `internal` in their own
subpackage. Adding one touches a case of `SignInCredential`, a branch of `toFirebaseCredential()`,
a value of `SignInProvider` with its step and button, and `SignInConfig`.

### Assembly

- **`:app`** is the Hilt root and lists every `:impl`. It keeps the app's shell, owns the app stack
  (ADR-004) and its start, connects auth to the device when access is granted, pushes the full
  screens the device asks for, and provides what only it knows. It declares no key, entry, menu or
  list of features.
- **Entry contracts.** A part with screens declares one in its `:api`: it adds the part's entries
  and its children's (injected), takes every exit as a lambda, and keeps the app stack's entries
  apart from the screen stack's.
- **The device assembles itself.** `:device:ui:impl` owns the main menu (a fixed list), maps device
  screens' exits to keys, decides what the playback buttons do, and pushes on the screen stack.
- **Settings.** `:device:settings:api` declares an ordered list of slots; a part contributes a
  section to one slot through a Hilt set. The one generic exit, "open this key as a full screen",
  is used only by contributed sections, which open only their own area's keys.
- **Process start.** A part's work at each process start is a `ProcessStartTask` added to a set in
  `:common:util`, which `RolaboxApplication` runs in `onCreate`. A task only starts work in the
  application scope and relies on no other task.
- **A missing contribution doesn't fail the build**, so `:app` tests the assembled graph.

### Build configuration and injection

- **Convention plugins** in `build-logic/convention`, as Kotlin classes with `rolabox.*` IDs, hold
  every configuration shared by more than one module. Each module applies one base plugin
  (`rolabox.android.application`, `rolabox.android.library`, `rolabox.jvm.library`), and its build
  file holds only plugins, namespace, dependencies and what is unique to it. Versions are only in
  `gradle/libs.versions.toml`.
- **Hilt** supplies dependencies through `@Inject` constructors (field injection only in Android
  entry points). Interfaces are bound with `@Binds` in a module in the implementing module's `di`
  package, implementations are `internal` where possible, and modules apply `rolabox.hilt`. `:api`
  modules use only `javax.inject`. Dispatchers are injected with `@Dispatcher`. Tests replace
  bindings with `@TestInstallIn` modules in `:app`'s test sources.

## Alternatives considered

- **`:feature` and `:core` modules, with `:app` assembling the device.** No migration, but `:app`
  grows with every screen, an area is spread over three places, and `:core` depends on areas.
- **One `:impl` per area holding screens and data source.** Fewer modules, but screens compile
  against Firebase.
- **Fold the host into `:device:ui`.** Its screen contract is Compose code, so that `:api` couldn't
  be a JVM module.
- **A shared domain or model module.** Has no owner, and every area depends on everything in it.
- **Concrete ViewModels and use cases.** Less code, but composables and tests bind to
  implementations, and an `:api` stops being only interfaces.
- **A `:ui` module type per area for SDK steps.** Tried (former ADR-014); it was a fourth kind of
  module for code that fits in the `:impl` of the part with screens.
- **An injected navigator instead of exits as lambdas.** Less wiring, but any screen could go
  anywhere, and an `:api` would no longer list how its screens are left.
- **Sections that declare a weight, or a main menu that takes contributions.** The order or the
  content of the device would be decided outside the device.
- **Sync that reads each part's data.** Sync would depend on every part it syncs.
- **`Default…` names for implementations.** Says nothing about the class, and reads as "the one you
  don't need to look at".
- **Koin, or manual injection.** No compile-time graph check, or a hand-written graph that grows
  with every module.

## Consequences

- An area can be read, tested and moved as a unit. A new device screen changes no file in `:app`
  except its build file's list of `:impl` modules.
- The device builds without auth; auth builds without the device except `:auth:settings`.
- There are around fifty modules, up to four levels deep. Convention plugins keep each build file
  short, but configuration time and the IDE's project view grow.
- A missing contribution is found by a test, not the compiler.
- Each screen has two ViewModel classes, and each use case an interface and an implementation.
- `:api` modules of parts with screens put Navigation 3's runtime, and the Compose runtime, on a JVM
  classpath.
- `:app` tests and sync tests are split along the same lines as the code.

## Rules

1. `[enforced]` `:common:*` modules depend only on `:common:*` modules.
2. `[enforced]` No `:device` module depends on an `:auth` module.
3. `[enforced]` The only `:auth` module that depends on a `:device` module is `:auth:settings:impl`,
   and it depends only on `:device:settings:api`.
4. `[enforced]` Only `:app` depends on `:impl` modules.
5. `[enforced]` An `:impl` depends only on `:api` modules, `:common:util` and `:common:designsystem`,
   and a `:device` `:impl` also on `:device:host`, and a `:network:impl` also on `:common:firestore`
   (plus testing modules from test configurations).
6. `[enforced]` An `:api` is a JVM module with no Android dependencies, and depends only on other
   `:api` modules and `:common:util`.
7. `[enforced]` Testing modules are only used from test configurations.
8. `[enforced]` `:device:host` depends only on `:common:designsystem` and `:common:util`, and only
   `:device` `:impl` modules depend on it.
9. `[convention]` A part is split into `:api` and `:impl`. It has a `:testing` only when it has a
   fake, and an `:api` only when another module needs something from it. `:common:util`,
   `:common:designsystem`, `:common:testing`, `:common:firestore` and `:device:host` are single
   modules.
10. `[convention]` An area's screens and its data source are in different parts. A part with
    screens reaches data through a data part's `:api`, and a data part never depends on
    `:common:designsystem`.
11. `[convention]` A part with screens declares its keys and its entry contract in its `:api`. The
    contract takes every exit as a lambda, adds the entries of the part's children, and keeps the
    entries of the app stack apart from those of the screen stack.
12. `[convention]` A part with screens names another part's keys only as its parent, to map that
    part's exits. It never names a sibling's keys, except through the generic exit.
13. `[enforced]` `:app` declares no navigation key, entry, menu or list of features. In code it
    uses only `:auth:data:api`, `:auth:ui:api`, `:device:ui:api` and `:common` modules. Its test
    sources may also name the `:api` of a part whose assembly they assert (rule 20) or whose fake
    they use, that part's `:testing`, and, only to replace a binding (rule 39), the Hilt module of
    its `:impl`. Enforced for the modules `:app`'s code depends on: what it declares, and what a
    test names, are checked in review.
14. `[convention]` `:app` owns the app stack, and only `:app` pushes, pops or replaces its entries.
    On the screen stack inside the display, only `:device:ui:impl` pushes, and the host pops. The
    one pop `:device:ui:impl` asks the host for is Now Playing when the queue ends.
15. `[convention]` The main menu is a fixed list in `:device:ui:impl`. Hiding a row is a
    preference, not a contribution.
16. `[convention]` The order of the settings list is the list of slots in `:device:settings:api`.
    A section is contributed through a Hilt set and fills one slot, and a slot has at most one
    section.
17. `[convention]` The generic "open this key as a full screen" exit is used only by the rows of
    contributed settings sections, and a section opens only keys of its own area. The settings list
    and the device's own settings are device screens, and a contributed section's screens are full
    screens.
18. `[convention]` When a `:common` module needs something from a product area, it declares the
    interface in its own `:api`, and the area implements it.
19. `[convention]` A use case belongs to the data part of the area that owns its outcome. There is
    no shared domain module.
20. `[convention]` `:app` has a test of the assembled graph for every contribution that should be
    present, and for every one that shouldn't.
21. `[convention]` Every repository interface that a ViewModel or use case consumes is declared in
    its part's `:api` module, and implemented in that part's `:impl` module.
22. `[convention]` Room entities, DTOs and other storage types never appear in a public signature
    outside the data layer.
23. `[convention]` A use case exists only if it combines more than one repository, is needed by
    more than one ViewModel, or holds a business rule. Use cases that only pass a call through are
    not created. Use cases are pure logic, with no I/O of their own.
24. `[convention]` When a use case exists for an operation, ViewModels use it instead of calling the
    repository directly.
25. `[convention]` A ViewModel that needs data from more than one repository gets it through a use
    case.
26. `[convention]` A use case's interface name ends in `UseCase` and starts with a verb, such as
    `ResolveStartDestinationUseCase`.
27. `[convention]` Every type lives in the `:api` of the part that owns it, and other parts reach it
    by depending on that `:api`. There is no shared model module.
28. `[convention]` Fakes live in their part's `:testing` module, which depends only on that part's
    `:api` and the `:api` modules whose types it uses (never an `:impl`). `@TestInstallIn` modules
    live in `:app`'s test sources.
29. `[convention]` Packages mirror module paths, and no package is split across modules.
30. `[convention]` Project modules are declared with `implementation`, never `api`. A module
    declares every project module whose types its code uses, including types it only meets in the
    signatures of what it calls.
31. `[convention]` Every module applies exactly one base plugin (`rolabox.android.application`,
    `rolabox.android.library` or `rolabox.jvm.library`), directly or through a composite plugin.
32. `[convention]` Configuration needed by more than one module goes into a convention plugin, not
    into module build files.
33. `[convention]` Module build files contain only plugins, the namespace, dependencies, and
    settings unique to that module.
34. `[convention]` Dependency versions are declared only in `gradle/libs.versions.toml`.
35. `[convention]` Plugins are Kotlin classes in `build-logic/convention`, registered in its
    `build.gradle.kts` with a `rolabox.*` ID.
36. `[convention]` Dependencies are supplied through `@Inject` constructors. Field injection is used
    only in Android entry points.
37. `[convention]` Interfaces are bound with `@Binds` in a Hilt module in the implementing module's
    `di` package. Implementations are `internal` where possible.
38. `[enforced]` `:api` modules depend only on `javax.inject` for injection, and contain no Hilt
    modules.
39. `[convention]` Tests replace production bindings with `@TestInstallIn` modules in `:app`'s test
    sources, not by editing production modules.
40. `[enforced]` Coroutine dispatchers are injected with `@Dispatcher`, and never referenced
    directly (such as `Dispatchers.IO`) outside `@Provides` functions (detekt `InjectDispatcher`).
41. `[convention]` Modules that need Hilt apply the `rolabox.hilt` convention plugin instead of
    adding Hilt dependencies by hand.
42. `[enforced]` An `:api` module declares no class whose name ends in `UseCase` or `Repository`:
    those are interfaces (detekt `UseCaseOrRepositoryClassInApi`).
43. `[enforced]` No composable function has a parameter or a `hiltViewModel` call typed with a
    `…ViewModelImpl`. Only an entry names one (detekt `ViewModelImplInComposable`).
44. `[convention]` Every screen's ViewModel is an abstract class that extends `ViewModel` and
    declares only its UI state, as a `StateFlow`, and its actions. The class that implements it is
    `…ViewModelImpl`, and both live in the `:impl` of the part with screens.
45. `[convention]` A route composable takes the abstract ViewModel, and passes state and lambdas to
    a stateless screen composable. Previews and screenshot tests call the stateless one.
46. `[convention]` A ViewModel injects only interfaces from `:api` modules.
47. `[convention]` A use case is an interface in an `:api`, implemented by an `internal`
    `…UseCaseImpl` in the same part's `:impl`, bound with `@Binds`, with a fake in the part's
    `:testing`.
48. `[convention]` A use case implementation takes only `:api` interfaces in its constructor, and
    does no I/O of its own.
49. `[convention]` An `:api` module contains only interfaces, models and error types.
50. `[convention]` An `:impl` reaches another layer only through that layer's `:api`.
51. `[enforced]` A data part's local data source is `:<part>:local:{api,impl}` and its remote one is
    `:<part>:network:{api,impl}`. A sub-part's `:api` is depended on only by the `:impl` and the
    `:testing` of its part, and by its own `:impl`.
52. `[convention]` A part has a `:local` or a `:network` only when it has that side. Its
    repositories read and write the local side only. Only its `Syncer`, and its WorkManager work that
    fetches data into the local side, use both. The podcasts' `PodcastDirectory` also reads the
    network side, and writes nothing (ADR-007).
53. `[enforced]` Firestore is a dependency of `:network:impl` modules and `:common:firestore` only.
54. `[enforced]` No `:common:sync` module depends on a `:common:userdata` module, or on any other
    part whose data it syncs.
55. `[convention]` Each kind of synced data is synced by a `Syncer` in the `:impl` of the part that
    owns it, added to the set that `:common:sync:impl` declares. Sync runs only through WorkManager
    work, requested by `SyncRepository`, except deleting an account, whose `Syncer` deletes run in
    the foreground (ADR-003).
56. `[convention]` A `:network:api` interface of synced data is called only by its part's `Syncer`.
    An SDK object that can open a connection is injected through `Provider` or `Lazy`.
57. `[convention]` A sub-part's `:api` uses the models of its part's `:api`, and declares plain
    models of its own only for what the part's `:api` doesn't show. SDK and storage types stay in the
    sub-part's `:impl`.
58. `[convention]` `:app`'s test of the assembled graph asserts every `Syncer` that should be
    present (rule 20).
59. `[convention]` SDK calls that need an `Activity` or show system UI are made from the UI layer
    (the `:impl` of a part with screens, or `:app`), never from a data part's `:impl` or behind an
    `:api`.
60. `[convention]` Only a plain value produced by the UI step crosses into the `:api`, as a type the
    `:api` defines. SDK types never appear in `:api` signatures.
61. `[convention]` Errors from the UI step (such as the user cancelling) are results of the step,
    shown by the screen, and aren't cases of the area's error type.
62. `[convention]` Configuration the UI step needs from `:app` (such as the Web client ID) is
    provided by `:app` through Hilt, in a plain type declared in the `:api` of the part with screens.
63. `[convention]` A UI step that reaches the network runs only when the user starts it. It doesn't
    change no-account mode: the data step does (ADR-003).
64. `[convention]` Calls of the same SDK that don't need an `Activity` are made in the area's data
    `:impl`, with the application context. `:auth:data:impl` clears Credential Manager's saved state
    when the session ends: on sign-out, and once the account is deleted.
65. `[convention]` Sign-in steps expose provider-neutral types, and keep what is specific to one
    provider in its own subpackage as `internal`. Adding a provider follows the checklist in
    Decision.
66. `[convention]` Code for a UI step doesn't inject anything: the screen's ViewModel does, and
    passes it in.
67. `[convention]` Work a part outside `:common` does at each start of the process is a
    `ProcessStartTask` added to the set from its `:impl`. `:app` only runs the set.
68. `[convention]` A process start task doesn't block and doesn't wait: it starts work in the
    application scope. It doesn't rely on another task having run.
69. `[enforced]` No class or object that Rolabox declares is named `Default` followed by a capital
    letter (detekt `DefaultPrefixedClass`).
70. `[convention]` The only implementation of a Rolabox interface is `<Interface>Impl`, unless its
    name says which backend or role it is.
71. `[enforced]` `FirebaseFirestore` is provided only by `:common:firestore`. A second provider
    fails the Hilt graph of `:app` with a duplicate binding.
72. `[enforced]` Only `:network:impl` modules depend on `:common:firestore`.
73. `[convention]` `:common:firestore` holds the provider of `FirebaseFirestore` and the conversion
    of its exceptions to `RemoteError`, and nothing else: no path, document, field or transaction.
74. `[convention]` A `:network:impl` turns every Firestore exception it converts with
    `:common:firestore`'s conversion, which logs it (ADR-002, rule 26) and reports a rejection, and
    injects `FirebaseFirestore` through `Lazy` or `Provider`.

**Conformance.** Rules 1 to 8, 13, 51, 53, 54 and 72 are checked by `ModuleRules.kt` when the build
is configured, with a violating and a passing case each in `ModuleRulesTest`. Rule 71 is checked by
Hilt when `:app`'s graph is compiled. Rules 42, 43 and 69 are Rolabox's own detekt rules, with unit
tests. Rule 20 is `AssembledGraphTest` in `:app`'s instrumented tests.
