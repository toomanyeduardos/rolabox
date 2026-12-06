# ADR-050: The only implementation of an interface is named `<Interface>Impl`, unless its backend or role names it

- **Status:** Accepted
- **Date:** 2026-12-03
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Supersedes:** [ADR-021](021-data-flow-through-layers.md) rule 6, in part: the name of a use case's
  implementation, `Default…UseCase`, and the same name in its "Use cases" section. Where a use case
  lives, how it is bound and its fake are unchanged

## Context

[ADR-021](021-data-flow-through-layers.md) puts every layer behind an interface, so most interfaces
in Rolabox have one implementation in an `:impl` and a fake in a `:testing`. ADR-021 named the use
case implementations `Default…UseCase`, and the other parts copied the prefix for their entries,
repositories and data sources.

ADR-021's revision of 2026-10-07 renamed the ViewModels from `Default…ViewModel` to `…ViewModelImpl`.
"Default" suggests a fallback among several implementations, and there is only one. That revision left
the other classes alone. 19 classes still had the prefix:

| Kind | Before | After |
| --- | --- | --- |
| Use cases | `DefaultSignInUseCase`, `DefaultSignUpUseCase`, `DefaultResolveStartDestinationUseCase`, `DefaultDeleteAccountUseCase` | `SignInUseCaseImpl`, `SignUpUseCaseImpl`, `ResolveStartDestinationUseCaseImpl`, `DeleteAccountUseCaseImpl` |
| Entries | `DefaultAuthUiEntries`, `DefaultDeviceUiEntries`, `DefaultMusicEntries`, `DefaultSettingsEntries`, `DefaultPlaybackEntries`, `DefaultPodcastsEntries` | `AuthUiEntriesImpl`, `DeviceUiEntriesImpl`, `MusicEntriesImpl`, `SettingsEntriesImpl`, `PlaybackEntriesImpl`, `PodcastsEntriesImpl` |
| Repositories | `DefaultUserDataRepository`, `DefaultPodcastsRepository`, `DefaultEpisodeProgressRepository`, `DefaultPodcastArtworkRepository` | `UserDataRepositoryImpl`, `PodcastsRepositoryImpl`, `EpisodeProgressRepositoryImpl`, `PodcastArtworkRepositoryImpl` |
| Data sources | `DefaultPreferencesLocalDataSource`, `DefaultPlaybackLocalDataSource` | `PreferencesLocalDataSourceImpl`, `PlaybackLocalDataSourceImpl` |
| Other | `DefaultPasswordPolicy`, `DefaultLastWriteWins`, `DefaultPodcastDirectory` | `PasswordPolicyImpl`, `LastWriteWinsImpl`, `PodcastDirectoryImpl` |

Their tests were renamed with them, `Default…Test` to `…ImplTest`. Older ADRs that name a class from
the "Before" column ([ADR-011](011-preferences-sync.md), ADR-021 and
[ADR-042](042-found-feeds-kept-in-memory.md)) mean the class in the "After" column. ADR-000 doesn't
allow them to be rewritten after 1.0.

Many implementations already have a better name than either one. The data sources name their backend
(`RoomPodcastsLocalDataSource`, `FirestoreFollowsNetworkDataSource`), and so do some repositories
(`FirebaseAuthRepository`, `IndexLibraryRepository`, `CachedArtworkRepository`). The classes above
combine other interfaces and have no single backend to name.

`PasswordPolicy` and `LastWriteWins` were considered for losing their interface, but both have fakes
that tests inject (`FakePasswordPolicy`, `FakeLastWriteWins`), so the interface stays.

## Decision

We will name the only implementation of a Rolabox interface **`<Interface>Impl`**, as the ViewModels
already are, **unless a better name says which backend or role it is**, such as `Room…`, `Firestore…`,
`OkHttp…` or `Cached…`. No class or object Rolabox declares is named `Default…`, and a detekt rule
checks that.

## Alternatives considered

- **Keep `Default…` for everything but ViewModels.** No renames, but the reason ADR-021 dropped it for
  ViewModels holds for every class, and two conventions side by side keep the question open for the
  next class.
- **A specific name for every class.** Names like `IndexLibraryRepository` say more than `…Impl`. But
  most of these classes only combine other interfaces, so a specific name would be invented for each
  one and argued about in review. The rule keeps that option where a real name exists.

## Consequences

- One convention for every implementation, the same as for ViewModels.
- `…Impl` says less than a backend name. That is accepted for classes that have no backend.
- Older ADRs keep the old names in their text. This ADR's table maps them.
- Library types named `Default…`, such as Media3's `DefaultHttpDataSource`, are only referenced, so the
  check doesn't touch them. Values and functions named `Default…`, such as the design system's
  `DefaultTypography`, aren't implementations and aren't checked.

## Rules

1. `[enforced]` No class or object that Rolabox declares is named `Default` followed by a capital
   letter.
2. `[convention]` The only implementation of a Rolabox interface is `<Interface>Impl`, unless its name
   says which backend or role it is. This includes use cases: ADR-021 rule 6 now reads
   `…UseCaseImpl`.

**Conformance.** Rule 1 is checked by Rolabox's detekt rule `DefaultPrefixedClass`, part of
`./gradlew check`, with unit tests that have a violating and a passing sample. Rule 2 is reviewed.
