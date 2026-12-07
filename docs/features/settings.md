# The device's settings

The settings the user changes in the display's Settings menu, and how each is stored. This is a
living doc: a ticket that adds or changes a setting updates it. How preferences are stored and
synced is [ADR-003](../adr/003-account-firebase-and-sync.md).

## Synced settings

Each is a field of `users/{uid}/settings/preferences`, `{ value: <enum name>, updatedAt }`. Values
are stored by name, and a name is never renamed or reused. A new field needs its Firestore rule and
its rules test in the same change.

| Field | Values | Never set reads as |
| --- | --- | --- |
| `darkThemeConfig` | `FOLLOW_SYSTEM`, `LIGHT`, `DARK` | `FOLLOW_SYSTEM` |
| `accentColor` | `BLUE`, `GREEN`, `PURPLE`, `PINK` | `BLUE` |
| `clicker` | `ON`, `OFF` | `ON` |
| `mainMenuMusic` | `SHOWN`, `HIDDEN` | `SHOWN` |
| `mainMenuPodcasts` | `SHOWN`, `HIDDEN` | `SHOWN` |
| `mainMenuAudiobooks` | `SHOWN`, `HIDDEN` | `SHOWN` |
| `mainMenuShuffleSongs` | `SHOWN`, `HIDDEN` | `SHOWN` |
| `shuffle` | `OFF`, `SONGS`, `ALBUMS` | `OFF` |
| `repeat` | `OFF`, `ONE`, `ALL` | `OFF` |

Every field is the same kind of map, a switch too, so a switch can gain a third value without
changing its type. Each main menu row that can be hidden is a field of its own, so hiding Podcasts
on one phone and Audiobooks on another, both offline, keeps both. What Shuffle and Repeat do is in
[playback.md](playback.md).

## Settings that stay on the phone

| Setting | Values | Default | Why it doesn't sync |
| --- | --- | --- | --- |
| No-account mode chosen | yes, no | no | It says how this installation is used, not what the user likes |
| `episodesOnMobileData` (Podcasts → Use Mobile Data) | `ON`, `OFF` | `ON` | It's about this phone's data plan |
