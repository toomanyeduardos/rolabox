# ADR-007: Podcasts, and plain HTTP only where podcasts need it

- **Status:** Accepted
- **Date:** 2026-11-14
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-031 (podcasts), ADR-034 (plain HTTP for
  podcasts), ADR-042 (found feeds kept in memory), ADR-043 (episode order) and ADR-044 (episode
  skips), with every later revision applied (ADR-000). How long found feeds are kept, how a show's
  episodes are ordered, and how far ⏮ and ⏭ skip moved to
  [`docs/features/podcasts.md`](../features/podcasts.md). Rules 1 to 15 keep their former ADR-031
  numbers.
- **Revised 2026-12-25:** Positions and played state sync, one document per episode (podcasts/14):
  listening on two phones is common enough to be worth it, and uploading only settled positions and
  reading only what changed keeps the writes and reads low. Rule 10 changed, and rules 24 to 27 are
  new.

## Context

The device's main menu has a Podcasts row. Podcasts need what the music library doesn't: a
directory to search, feeds that change on their own, audio that is downloaded rather than found on
the phone, a position to resume each episode from, and follows that should move with the user's
account. Rolabox has no server, so all of it is read on the phone. Feeds, images and audio are hosted
by thousands of publishers, many of whom still serve plain `http://`, while every service Rolabox
itself talks to must be HTTPS.

## Decision

### Where podcasts come from

- **The directory is Apple's iTunes Search API**, called only from
  `:device:podcasts:network:impl`, with only the text typed and the country.
- **Feeds are RSS, read on the phone** with the platform's XML pull parser, only in that module. A
  show is identified by its directory id, an episode by its show and its GUID.
- **Search and a show opened from search are answers the network gives while the user waits**:
  `PodcastDirectory` is the one exception to reading screens from the database (ADR-002). Its
  answers are never written to the database; a show joins the library only when the user plays one
  of its episodes or follows it. Recently read feeds may be kept in the directory's memory, as
  [`docs/features/podcasts.md`](../features/podcasts.md) says, and nowhere else.

### The layout

`:device:podcasts:{api,impl,testing}`, with `:device:podcasts:local:{api,impl}` (the Room database and
artwork files) and `:device:podcasts:network:{api,impl}` (the directory, feeds, images, and the
follows, episode orders and progress in Firestore), and the screens in `:device:podcasts:ui:{api,impl}`.
Search is part of it (ADR-001).

### What is kept, and where

- **The podcasts' database** holds shows, episodes, follows, positions and played state, all the
  user's data (ADR-006's rule on schema changes applies). Download state and audio aren't in it.
- **Played** is decided by the podcasts part: at 90% of the length, or at the end.
- **Positions** are the podcasts part's, written and read by playback through
  `EpisodeProgressRepository`.
- **Artwork** is the feed's image, downloaded by the podcasts part, stored at one size, and crossing
  an `:api` as pixels only from `PodcastArtworkRepository`.

### Downloads and playback

- **Episodes are downloaded by playback**, with Media3's `DownloadManager`, into app-specific
  storage, keyed by episode id, when the episode is played, and the player reads the same cache
  (ADR-006).
- **Use Mobile Data**, a device setting that doesn't sync, stops every episode byte on a metered
  network. An episode that runs out of bytes waits, still playing, with `NoConnection` or
  `MobileDataOff` as its state, and goes on by itself when the network allows; a paused one never
  does.
- **An episode plays alone**: never shuffled or repeated, and ⏮ and ⏭ skip within it, as
  [`docs/features/podcasts.md`](../features/podcasts.md) says.

### Syncing follows, episode orders and progress

Follows sync one document per show, `users/{uid}/podcastFollows/{showKey}`, last-write-wins on
`updatedAt`; an unfollow is kept as `followed: false`, and sync never deletes one (ADR-003 deletes
them with the account). A show's episode order, when the user chooses one, syncs the same way in
`users/{uid}/podcastEpisodeOrders/{showKey}`. Downloads don't sync.

**Progress**, the position in an episode and whether it is played, syncs one document per episode,
`users/{uid}/podcastProgress/{showKey}_{SHA-256 of its item key}`, with `position` and `played` as a
`{ value, updatedAt }` field each. `played` is absent until the episode is played and only ever
`true`, so a phone where it isn't played has nothing to win with, and played stays played.

A user has hundreds of episodes, where they have a few dozen follows, so progress isn't read whole on
each sync. Each write carries `syncedAt`, the server's time. A phone keeps the latest one it read, and
asks for what was written after it, less ten minutes for writes that arrive out of order. It uploads
only the progress marked as changed on it. Playback stores a position every few seconds, and only a
settled one (a pause, a stop, an end, another episode) asks for a sync.

On the phone, progress is kept by its show's directory id and its item key, not by the database's own
id, so it can arrive before its show joins the library.

### Plain HTTP only for podcasts

`:app`'s network security config **allows cleartext in its base config**, which is what podcast hosts
get, and **forbids it**, with `includeSubdomains`, for the domain of every service Rolabox talks to:

| Domain | For |
| --- | --- |
| `googleapis.com` | Firebase Authentication, Firestore, Installations, Crashlytics' reports, App Check and Play Integrity, Sign in with Google |
| `google.com` | Sign in with Google |
| `crashlytics.com` | Crashlytics' settings |
| `apple.com` | The podcast directory |
| `musicbrainz.org` | MusicBrainz |
| `coverartarchive.org` | The Cover Art Archive |
| `archive.org` | The Cover Art Archive's images |

**HTTPS first.** An `http://` podcast URL on the default port is asked for as `https://` first, and
as given only when HTTPS fails to connect or answers with neither a 2xx nor a 304. A cancelled
request isn't retried, redirects are followed as sent, and the stored URL never changes. It's done
once per client: an interceptor of the podcasts' OkHttp client, and a data source over Media3's
`DefaultHttpDataSource` in playback. A podcast request sends nothing about the user. An `http://`
literal is written only in the podcasts area and in tests.

## Alternatives considered

- **Podcast Index, or a directory of our own.** Needs an API key in the app, or a server.
- **Parsing feeds on a server.** Rolabox has none, and the Spark plan rules out Cloud Functions.
- **Caching search answers in the database.** Fills the user's data with shows they never chose.
- **Downloading with WorkManager and our own files.** Media3's `DownloadManager` shares the player's
  cache and resumes on its own.
- **Uploading every stored position.** A write every few seconds of playback, for a position that is
  about to change.
- **A show's progress in one document.** Far fewer reads, but the security rules can't check each
  entry of a map (ADR-003, rule 23), and a long show would near Firestore's limit for a document.
- **Reading all progress on each sync,** as follows are. Hundreds of reads each time the app opens,
  out of the Spark plan's 50,000 a day for every user.
- **HTTPS only, everywhere.** A large share of feeds and enclosures would stop working.
- **Cleartext allowed per podcast host.** Hosts are unknown until a feed names them.

## Consequences

- Podcasts work in no-account mode, signed out, and offline for what was downloaded.
- Apple sees the search text and the country, and every publisher sees the phone's IP address.
- A host that drops packets on HTTPS costs one timeout per request before plain HTTP.
- An episode with no GUID is known by its enclosure's URL, so one whose URL differs from phone to
  phone doesn't share its progress.
- Every new service Rolabox talks to changes the network security config and its test.

## Rules

1. `[convention]` The podcast directory is Apple's iTunes Search API, called only from
   `:device:podcasts:network:impl`, with only the text typed and the country. A search is sent after
   400 ms without typing, with at least 2 characters.
2. `[convention]` A show's episodes come from its RSS feed, read on the phone. A show is identified
   by its directory id, and an episode by its show and its GUID.
3. `[convention]` The podcasts area is `:device:podcasts:{api,impl,testing}`, its sub-parts
   `:device:podcasts:local:{api,impl}` and `:device:podcasts:network:{api,impl}`, and its screens
   `:device:podcasts:ui:{api,impl}`. Search is part of it.
4. `[convention]` Only `PodcastDirectory` reads the network to answer a screen: search, a show
   opened from search, and the check of an episode's audio opened from search. Its answers are never
   kept in the database as a cache: a show and its episodes join the library only when the user
   plays one of them or follows the show. Everything else a screen shows of podcasts is read from
   the database.
5. `[convention]` The podcasts' relational data is in their own Room database, every table of it is
   the user's data, and download state and audio are not in it.
6. `[convention]` An episode is played once its position reaches 90% of its length, or it ends. The
   podcasts part decides it.
7. `[convention]` An episode's position is stored by playback through `EpisodeProgressRepository`,
   and read through it when the episode starts.
8. `[convention]` Episodes are downloaded only by `:device:playback:impl`, with Media3's
   `DownloadManager`, into app-specific storage, keyed by the episode's id, and only when the
   episode is played. The player reads them through the same cache.
9. `[convention]` With Use Mobile Data off, no byte of an episode is fetched over a metered network.
   The setting doesn't sync, and is in the Podcasts list of the device's settings.
10. `[convention]` Follows sync one document per show, last-write-wins on `updatedAt`, and an
    unfollow is kept as `followed: false`. Progress syncs by rules 24 to 27. Downloads don't sync.
11. `[convention]` Playing an episode queues it alone, and an episode is never shuffled or repeated.
    What ⏮ and ⏭ do during an episode is `docs/features/podcasts.md`'s, the same on every way in.
12. `[convention]` An episode's artwork is downloaded by the podcasts part, stored at one size, and
    crosses an `:api` as pixels only from `PodcastArtworkRepository`.
13. `[enforced]` Only `:device:podcasts:network:impl` uses the XML pull parser (`org.xmlpull.v1` and
    `android.util.Xml`) (detekt `FeedParserOutsidePodcastsNetwork`).
14. `[enforced]` The security rules of `users/{uid}/podcastFollows/{showKey}` allow its owner only,
    with `hasOnly` on `feedUrl`, `followed` and `updatedAt`, and have emulator tests for each case.
15. `[convention]` An episode that runs out of bytes waits, still playing, with `NoConnection` or
    `MobileDataOff` as state, and goes on by itself when the network allows it. ⏯ pauses it, and a
    paused episode never goes on by itself.
16. `[enforced]` `:app`'s network security config allows cleartext in its base config, and forbids
    it, with `includeSubdomains`, for exactly the domains of the table in Decision. The manifest
    names it, and doesn't set `usesCleartextTraffic`.
17. `[convention]` A new service the app talks to joins the table, the config and its test in the
    change that makes its first request.
18. `[enforced]` A string literal that starts with `http://` is written only in the podcasts area
    (`:device:podcasts:*`) and in tests (detekt `CleartextUrlOutsidePodcasts`).
19. `[convention]` An `http://` URL of a podcast feed, image or enclosure, on the default port, is
    asked for as `https://` first, and as given only when the HTTPS request fails to connect or
    answers with neither a 2xx nor 304. A cancelled request isn't retried. The podcasts' OkHttp
    client and the episodes' Media3 upstream each do it, and the stored URL never changes for it.
20. `[convention]` A podcast request sends the URL, the client's default headers, and a feed's own
    validators: no account, cookie, token or anything about the user.
21. `[convention]` `PodcastDirectory` may keep feeds it read in its own memory, as
    `docs/features/podcasts.md` says, and only a successful read. A feed from search is never kept
    in the database, a file or a navigation key.
22. `[convention]` A user's choice of a show's episode order syncs one document per show,
    `users/{uid}/podcastEpisodeOrders/{showKey}`, last-write-wins on `updatedAt`, and is never
    deleted by sync. The follow document is not changed for it.
23. `[enforced]` The security rules of `users/{uid}/podcastEpisodeOrders/{showKey}` allow its owner
    only, with `hasOnly` and `hasAll` on `value` and `updatedAt`, `value` one of `Newest`, `Oldest`
    and `Feed`, don't let an update move `updatedAt` back, and have emulator tests for each case.
24. `[convention]` An episode's progress syncs one document per episode,
    `users/{uid}/podcastProgress/{progressKey}`, last-write-wins on `position` and on `played`, each
    on its own `updatedAt`. An episode never goes back to unplayed, and sync never deletes progress.
25. `[convention]` A sync reads only the progress written since the last one, by the server's
    `syncedAt`, and writes only what changed on the phone. It never reads the whole collection again
    for the same user.
26. `[convention]` Only a settled position asks for a sync: a pause, a stop, an end, or another
    episode. The positions stored while an episode plays don't.
27. `[enforced]` The security rules of `users/{uid}/podcastProgress/{progressKey}` allow its owner
    only, with `hasOnly` on `showKey`, `episodeKey`, `position`, `played` and `syncedAt`, a key made
    of the show's and a SHA-256, `played` only `true` and never removed, and `syncedAt` only the
    server's time, don't let an update move either `updatedAt` back, and have emulator tests for each
    case.

**Conformance.** Rules 13 and 18 are Rolabox's own detekt rules, with unit tests. Rules 14, 23
and 27 are `firebase/test/firestore.rules.test.mjs`, run in CI against the emulator. Rule 16 is `NetworkSecurityConfigTest` in `:app`'s unit tests. Rule 19 is
`HttpsFirstInterceptorTest` in `:device:podcasts:network:impl` and `HttpsFirstDataSourceTest` in
`:device:playback:impl`.
