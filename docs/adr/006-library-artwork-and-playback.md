# ADR-006: The library index, artwork and playback with Media3

- **Status:** Accepted
- **Date:** 2026-10-22
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-023 (playback engine), ADR-024 (library
  index), ADR-026 (artwork), ADR-027 (artwork from the internet), ADR-028 (shuffle and repeat),
  ADR-040 (cover source retries), ADR-045 (restore when the app comes to the front) and ADR-046 (the
  player waits for the download), with every later revision applied (ADR-000). How songs are
  grouped, how a cover is matched and retried, and what Shuffle and Repeat do moved to
  [`docs/features/library.md`](../features/library.md) and
  [`docs/features/playback.md`](../features/playback.md). Rules 1 to 11 keep their former ADR-023
  numbers.
- **Revised 2026-12-25:** With nothing loaded, the episode listened to last on another phone is
  loaded, since episodes' progress now syncs (ADR-007). Rule 48 is new. What playback stores to
  restore is still never synced (rule 11).

## Context

Rolabox plays the music files on the phone and podcast episodes it downloads. It must find the
files without owning them, show them grouped the way a listener expects even when their tags are
poor, show artwork without asking for image permissions, and play in the background with the
notification, lock screen, media buttons and audio focus that Android users expect. An episode is
played while it downloads, so the player and the download share one cache.

## Decision

### The library index

The library finds files through **MediaStore**, keeps what it knows in **a Room database of its
own** in `:device:library:local:impl`, and reads tags with **its own parser for ID3 and MP4**. The
screens read only the index, through `LibraryRepository`.

```
MediaStore ─query─┐                                  ┌─ observe (Flow) ─▶ LibraryRepository ─▶ screens
                  ├─▶ scanner (:impl) ─write─▶ index ┤
files ──tags──────┘     pass 1, pass 2      (Room)   └─ Song's content:// URI ─▶ playback
```

- Files are never copied, moved or written. Only `:device:library:local:impl` uses MediaStore and
  declares the audio permission.
- Each part's relational data is in a Room database of its own, in its `:local:impl`. Room is a
  dependency of `:local:impl` modules only. Every table is either cache (dropped and rebuilt on a
  schema change) or the user's data (migrated, with the schema exported and tested);
  `fallbackToDestructiveMigration` is never used.
- Each field of a song comes from the first source that has one: the tags, MediaStore, the folder,
  the file name, then none. `SongId`, `AlbumId` and `ArtistId` are the index's own ids, and a rescan
  matches files by MediaStore id, then path, then name and size.
- Grouping into albums, artists and genres follows the rules in
  [`docs/features/library.md`](../features/library.md), in `:device:library:impl`.
- A scan runs in the application scope on the IO dispatcher, one at a time, in batched
  transactions, without WorkManager.

### Artwork

Artwork crosses an `:api` as an `ArtworkRef`, and as pixels only from `ArtworkRepository`
(`PodcastArtworkRepository` for an episode, ADR-007). It comes, in order, from MediaStore's
thumbnail of the song (the picture in its tags, then an image in its folder), then a cover
downloaded for its album, then the design system's placeholder. What is on the phone always wins,
and no image permission is asked for. There is no image-loading library: only
`:device:library:local:impl` calls `loadThumbnail`.

**Missing covers are downloaded** from the Cover Art Archive, matched through MusicBrainz by the
album's title and artist, sending nothing else, at most one request a second, in the library's
`artwork-download` WorkManager work, one album at a time. A record per album, keyed by its grouping
key, is a table of the user's data; images are cached in `filesDir/artwork/`. A setting turns the
download off; the account choice never does (ADR-003). How a match is judged and when an album is
tried again are in [`docs/features/library.md`](../features/library.md). OkHttp and
kotlinx-serialization-json are dependencies of `:network:impl` modules only.

### Playback with Media3

An `ExoPlayer` inside a `MediaSessionService`, both in `:device:playback:impl`, which also declares
the service and its permissions. `PlaybackController` and `PlaybackState` are the rest of the
app's only way in, and their implementation reaches the player only through a `MediaController`
connected to the session. Media3 gives the notification, lock screen, media buttons, audio focus and
foreground service from one `Player`. Media3 is a dependency of `:device:playback:impl` only.

- **Items.** The queue holds `PlaybackItem`s identified by a `PlaybackItemId` with one case per kind
  (song, episode). The `:api` has no URI, path or Media3 type; an item's audio URI comes from the
  `:api` of the data part that owns it.
- **Volume** is the phone's media volume, changed in its own steps with `AudioManager`; the player's
  own volume stays at full.
- **Errors** are mapped to `PlaybackError` in the `:impl`; `PlaybackException` never leaves it. An
  unplayable file is skipped and reported (ADR-002, ADR-005).
- **Shuffle and Repeat** are device settings (ADR-003) that the queue follows through Media3's own
  repeat mode and a `ShuffleOrder` of `:device:playback:impl`. The playlist stays in the list's
  order; `PlaybackState.queue` is in play order. Only Rolabox's own controller may set them. What
  each mode does is in [`docs/features/playback.md`](../features/playback.md).
- **Restore.** What playback stores to restore (the point, and a shuffled order) is in
  `:device:playback:local`, on the phone, not synced. It's loaded into the player when the app comes
  to the front, never at process start, so a process started in the background posts no
  notification. With nothing loaded, a play from the system's controls goes through Media3's
  `onPlaybackResumption`.
- **From another phone.** While the app is in front, playback observes the podcasts' synced progress,
  after the stored queue is loaded. It loads the episode listened to last elsewhere only into an empty
  player, and moves a paused one to where another phone left it. It never writes back a position that
  it only loaded, which would win over the other phone's next one.
- **`POST_NOTIFICATIONS` isn't requested** for playback.

### The player waits for the download

An episode's download and the player share Media3's cache. The player's `CacheDataSource` reads
through `WaitForDownloadDataSource`: for bytes not in the cache, it waits while the download will
soon have them (under way or just added, active within 8 s, and reaching the bytes within 5 s at its
rate), and otherwise fetches them itself without writing. Only the download writes the cache, in
256 KB pieces, and bytes are removed only through Media3 by cache key.

## Alternatives considered

- **MediaStore as the library, with no index.** Its grouping is by tags it reads its own way, it
  can't store our ids, and the queries a library needs are slow.
- **A Room database shared by every part.** It would know every part's tables.
- **A tag library (jaudiotagger, TagLib).** Large, or native code, for the two formats that matter.
- **Coil or Glide for artwork.** MediaStore already decodes and caches thumbnails.
- **Spotify, Last.fm or Discogs for covers.** Need keys or accounts, or have terms that don't fit.
- **Our own player around `MediaPlayer`, or ExoPlayer without a session.** Rebuilds the
  notification, buttons and focus that Media3 gives.
- **Restoring at process start.** A process started by background work then posts a notification.
- **Our own queue order instead of Media3's modes.** The notification, lock screen and buttons
  would disagree with the device.
- **Letting the player and the download each fetch.** Doubles the data on a slow network.

## Consequences

- A rescan is fast and keeps ids, so a restored queue still points at the same songs.
- The tag parser is ours to maintain, with tests from real files.
- Covers fill in over time, one album a second at most, and only for albums MusicBrainz knows.
- Playback is one service with one player, and every control surface agrees with the device.
- A process started in the background shows nothing until the app comes to the front.

## Rules

1. `[convention]` Playback uses Media3: an `ExoPlayer` and a `MediaSession`, in a
   `MediaSessionService`.
2. `[convention]` The service, its manifest entries and its permissions are in
   `:device:playback:impl`. `:app` declares nothing for playback.
3. `[convention]` `PlaybackController` and `PlaybackState` are the only way the rest of the app
   reaches playback, and their implementation reaches the player only through a `MediaController`
   connected to the session. Only the service holds the `ExoPlayer`.
4. `[convention]` The queue is made of `PlaybackItem`s, identified by a `PlaybackItemId` with one
   case per kind of item. The `:api` has no URI, path or Media3 type.
5. `[convention]` The location of an item's audio is a URI given by the `:api` of the data part that
   owns the item. Playback never queries MediaStore or the file system to find it.
6. `[convention]` The volume is the phone's media volume, changed in its own steps with
   `AudioManager` in `:device:playback:impl`, read through the session, and shown as a percentage.
   The player's own volume stays at full.
7. `[convention]` ⏮'s restart threshold is the player's `maxSeekToPreviousPosition`, so the wheel
   and the media buttons share it (ADR-005, rule 17).
8. `[convention]` `POST_NOTIFICATIONS` is not requested for playback.
9. `[enforced]` Media3 (`androidx.media3`) is a dependency of `:device:playback:impl` only.
10. `[convention]` The engine's errors are mapped to `PlaybackError` in the `:impl`, and
    `PlaybackException` never leaves it (ADR-002).
11. `[convention]` What playback stores to restore after the app is killed is in
    `:device:playback:local`, on the phone, and is not synced.
12. `[convention]` The library finds files through MediaStore, and never copies, moves or writes
    them. The index holds their metadata and their `content://` URI.
13. `[enforced]` Only `:device:library:local:impl` uses `android.provider.MediaStore`.
14. `[convention]` The storage permission (`READ_MEDIA_AUDIO`, and `READ_EXTERNAL_STORAGE` up to
    API 32) is declared in `:device:library:local:impl`'s manifest, and in no other module.
15. `[enforced]` Room and SQLite (`androidx.room`, `androidx.sqlite`) are dependencies of
    `:local:impl` modules only.
16. `[convention]` A part's relational data is in a Room database of its own, in its `:local:impl`.
    No database is shared between parts.
17. `[convention]` The screens and other parts read the library only from the index, through
    `LibraryRepository`. Only the scanner reads MediaStore and the files, through `:local:api`.
18. `[convention]` Each field of a song takes its value from the first source that has one: the
    tags Rolabox reads, MediaStore, the folder, the file name, then none (for the duration,
    MediaStore before the parser). The index stores the source with the value, and "unknown" is
    never stored as text.
19. `[convention]` `SongId`, `AlbumId` and `ArtistId` are the index's own ids. A rescan matches a
    file by its MediaStore id, then its path, then its name and size, and an album or an artist by
    its grouping key. No MediaStore id is in the part's `:api`.
20. `[convention]` A scan runs in the application scope on the IO dispatcher, one at a time, writes
    in batches of one transaction each, and doesn't use WorkManager.
21. `[convention]` Every table is cache or the user's data. A change to cache tables drops and
    recreates them, and a change to a table of the user's data has a migration tested against the
    exported schema, which is in Git.
22. `[enforced]` `fallbackToDestructiveMigration` is never called. It is in detekt's
    `ForbiddenMethodCall`.
23. `[convention]` Songs are grouped by the rules in `docs/features/library.md`, in
    `:device:library:impl`. Keys ignore only case and whitespace, and never hold a folder. Various
    Artists and Unknown (artist, album and genre) are never stored as text.
24. `[convention]` Artwork crosses an `:api` as an `ArtworkRef`, and as pixels only from
    `ArtworkRepository`. No model of the library or of playback holds an image, or the URI of one.
    An episode's artwork is the podcasts', as pixels from `PodcastArtworkRepository` (ADR-007).
25. `[convention]` Artwork comes from MediaStore's thumbnail of the song: the picture embedded in its
    tags, then an image in its folder; then a cover downloaded for its album; then none. What is on
    the phone always wins. Rolabox asks for no image permission.
26. `[enforced]` Only `:device:library:local:impl` calls `loadThumbnail`.
27. `[enforced]` No image-loading library is a dependency: Coil (`io.coil-kt`, `io.coil-kt.coil3`),
    Glide (`com.github.bumptech.glide`), Picasso (`com.squareup.picasso`) or Fresco
    (`com.facebook.fresco`).
28. `[convention]` The design system draws the artwork and its placeholder, in one frame. Artwork
    that is loading or missing is the placeholder.
29. `[convention]` Now Playing, the notification and the lock screen get the artwork through
    `ArtworkRepository`, so they show the same image, and follow it when it changes, without
    interrupting playback. For an episode they get it through `PodcastArtworkRepository`.
30. `[convention]` Each artwork load asks for the thumbnail first, and a cover on the phone replaces
    a downloaded one.
31. `[convention]` Covers are downloaded only from the Cover Art Archive, matched through MusicBrainz
    by the rules in `docs/features/library.md`. Only an album's title and artist, and MusicBrainz's
    own ids, are sent, with Rolabox's `User-Agent`, at most one request a second.
32. `[convention]` No artwork request is made while the setting is off. The work checks it before
    each request. The account choice doesn't stop it: covers are downloaded in no-account mode and
    while signed out as when signed in (ADR-003, rule 6). Tests cover both.
33. `[convention]` Downloads run only in the library's `artwork-download` WorkManager work, one album
    at a time, with a network constraint: the album shown first, then the queued ones, then the ones
    due again. A request in flight is never cancelled to change the order. `ArtworkRepository` never
    calls the network.
34. `[convention]` When an album is tried again, and when it stops being tried, follows
    `docs/features/library.md`. A `Found` album is never fetched again.
35. `[convention]` The record of each album is a table of the user's data, keyed by the album's
    grouping key, with migrations tested against the exported schema. Covers are cached in
    `filesDir/artwork/`, never written to the user's files, and not backed up (ADR-003).
36. `[enforced]` OkHttp (`com.squareup.okhttp3`) and kotlinx-serialization-json
    (`org.jetbrains.kotlinx:kotlinx-serialization-json`) are dependencies of `:network:impl` modules
    only.
37. `[convention]` Shuffle and Repeat are device settings, stored and synced by `:common:userdata`
    (ADR-003), Off by default. `:device:playback:impl` reads them through `UserDataRepository`.
    What each value does is `docs/features/playback.md`'s.
38. `[convention]` The repeat mode and the shuffle order are the player's: Media3's repeat mode, and
    a `ShuffleOrder` of `:device:playback:impl` with the player's shuffle mode on. The playlist stays
    in the list's order.
39. `[convention]` `PlaybackState.queue` and `queueIndex` are in play order, and the state says
    whether the queue is shuffled and which repeat mode applies.
40. `[convention]` Only Rolabox's own `MediaController` may set the shuffle and repeat modes. The
    session offers them to no other controller, and the notification has no button for them.
41. `[convention]` A shuffled queue's play order is stored with the restored point in
    `:device:playback:local`, on the phone, and is not synced (rule 11).
42. `[convention]` The stored queue is loaded into the player when the process lifecycle starts,
    that is when the app comes to the front, and never at the start of the process.
43. `[convention]` With nothing loaded, a play from the system's controls or a media button gets the
    stored point through Media3's `onPlaybackResumption`.
44. `[enforced]` The player never fetches what the download will soon have: an episode played as it
    downloads, on a network slower than the player reads, or one that stalls briefly, is fetched
    once, by the download alone (`WaitForDownloadTest`).
45. `[enforced]` The player waits for a download only while it is under way or just added, has
    fetched or opened within 8 s, and will get to the bytes within 5 s at its rate. Otherwise it
    fetches them itself, without writing: a seek far ahead of the download is fetched at once, and a
    stalled or gone download isn't waited for (`DownloadProgressTest`, `WaitForDownloadTest`,
    `StreamWhileDownloadingTest`).
46. `[convention]` A download writes the cache in pieces of 256 KB, `PIECE_BYTES` in `EpisodeCache`.
47. `[enforced]` An episode's downloaded bytes are removed only through Media3, by its cache key
    (`DownloadManager.removeDownload` or `Cache.removeResource`), which removes all of its pieces.
    Rolabox's code never deletes them by file or by folder; Android erasing the app's data when an
    account is deleted (ADR-003) removes the cache as a whole (`WaitForDownloadTest`).
48. `[enforced]` What was listened to on another phone never replaces what is loaded, never touches
    what plays, and is loaded paused, only while the app is in front. A position that was only loaded
    is not stored as progress (`LastListenedElsewhereTest`).

**Conformance.** Rules 9, 15, 27 and 36 are `ModuleRules.kt`, with cases in `ModuleRulesTest`.
Rules 13 and 26 are the detekt rule `MediaStoreOutsideLibrary`, which runs everywhere but
`:device:library:local:impl`. Rule 22 is detekt's `ForbiddenMethodCall`, with type resolution in
`detektMain`. Rules 44, 45, 47 and 48 are the tests they name, in `:device:playback:impl`. Rule 32's
part about the account waits for account/02: until then the pass and the work still stop in
no-account mode.
