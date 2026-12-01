# ADR-046: The player waits for the download of the episode it plays, and fetches only what the download won't have soon

- **Status:** Accepted
- **Date:** 2026-11-28
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Supersedes:** [ADR-031](031-podcasts.md) (in part: in "Stream while downloading", the player fetching what isn't
  downloaded yet itself, and "a region the two fetch at the same time is fetched twice, which is accepted")

## Context

[ADR-031](031-podcasts.md) downloads an episode when it is played, and the player reads it through a
`CacheDataSource` over the cache that the download writes. What isn't in the cache yet, the player fetched from the
network itself, without writing it. ADR-031 accepted that the two fetch some bytes twice, on the assumption that
the overlap is small.

It isn't. Spike #172 measured 46.17 MB moved to play a 38.39 MB episode, all of it in the 4.4 s the download took. A
second run, with every request of the player and of the download logged (#176, 2026-11-28, Wi-Fi, a 26,196,234-byte
episode), moved 34,081,044 bytes, 30 % more than the file:

- The player and the download each opened a request from byte 0 to the end of the file, 2 ms apart. The player
  opened first.
- The download read the whole file in 2.6 s.
- The player read 2,150,519 bytes: its buffer, about 50 s of audio. Then its loader paused, as ExoPlayer's does
  when the buffer is full, and the request stayed open, idle, for 52 s. `CacheDataSource` only looks at the cache
  again as it reads, so it found the finished download when the loader went on, and closed the request.
- The other ~5.7 MB came into that idle connection's TCP receive window, which grows large on a fast link, and was
  never read: it was thrown away when the request closed.

So the overlap has two parts: the player's buffer, fetched while the download fetches the same bytes, and the
window of a request left open and idle. The second is large only on a fast network. The first is there on any
network. On a slow one the two requests share the bandwidth, so the download doesn't get ahead until the player's
buffer is full.

Two more facts shape the decision:

- **A download's bytes are readable only in pieces.** Media3's `CacheDataSink` writes the cache in pieces of 5 MB by
  default, and a piece becomes readable when it is complete. A player that waits for the download waits for a whole
  piece: half a second on fast Wi-Fi, 40 s on a 1 Mbps network.
- **Every request goes through the publisher's tracking redirects.** This episode's enclosure goes through podtrac,
  pdst.fm, swap.fm and mgln.ai before megaphone's CDN, and its first request took 1.45 s to open. Rolabox doesn't
  control those services, and each request is a hit on them.

The conditions that matter most aren't reproducible on demand: a phone in a car or in the mountains, on a network
that is slow, stalls and drops. The decision has to hold there, and be tested with those conditions made on purpose.

## Decision

We will have **the player wait for the download** for the bytes it is about to have, and fetch from the network only
what the download won't have soon.

- **The player's network side waits.** The upstream of the player's `CacheDataSource` is
  `WaitForDownloadDataSource`. For bytes not in the cache, it asks where the episode's download is. While the
  download will soon have them, it waits, and reads them from the cache as the download writes them. Otherwise it
  fetches them from the network, without writing, as before: only the download writes the cache.
- **When it waits.** The download is under way, or was just added on a network it may use, and fetched a byte or
  opened within the last 8 s. The bytes aren't behind where it started. At its rate so far, it gets to them within
  5 s. 8 s is how long Media3's own HTTP waits for a byte before it gives up
  (`DefaultHttpDataSource.DEFAULT_READ_TIMEOUT_MILLIS`). With no network, or only one Use Mobile Data rules out, the
  download can't start, so the player doesn't wait for it, and says at once what it waits for (ADR-031).
- **Where the download is** is kept by `DownloadProgress`, which the download's HTTP tells as it reads, by cache key.
  `play` marks a download as expected when it adds or resumes it, since the player opens its first request before
  the download does.
- **One stream.** `WaitForDownloadDataSource` reads on from the cache and the network in turn, and ends only at the
  end of the episode, since the `CacheDataSource` above it takes an end as the end of the file. That one switches to
  the cache by itself once it holds the bytes it reads next, as it does today.
- **The download writes pieces of 256 KB,** not Media3's 5 MB, so a waiting player has its first bytes in about 2 s
  on a 1 Mbps network. Each piece is a file of Media3's and a row in its database.
- **An episode's pieces are removed by its cache key, through Media3.** They are named and placed by Media3, spread
  over the cache's subfolders, and linked to the episode only by its key. `DownloadManager.removeDownload` with the
  key, or `Cache.removeResource`, removes all of them, however many there are. Nothing deletes them by file.

What happens on each network:

| Network | The player | Bytes fetched twice |
| --- | --- | --- |
| Fast | Reads from the cache as each piece lands | None |
| Slow, faster than the episode's bit rate | Reads each piece as it lands, and starts after the first one | None |
| Slower than the bit rate | Waits for the download, which is what it would wait for anyway | None |
| A stall shorter than 8 s, as in a tunnel | Waits, and goes on when the download does | None |
| A stall longer than 8 s, a dead zone | Plays what was downloaded, then fetches itself, which fails with no network, and waits as ADR-031 says | Only what the player fetches before the download comes back |
| A seek far ahead of the download | Fetches at once, as before | What the download later fetches again |

## Alternatives considered

- **Bound the player's requests to ranges of about 1 MB.** The server can't send past the end of a range, so the
  idle window goes away. But the player's buffer is still fetched while the download fetches it, about 2 MB per
  episode on a slow network, so on the networks where data costs most it changes little. Each range is another
  request through the tracking redirects: about 2–4 per play instead of 2, and one per MB after a seek. Each open
  costs the redirect chain's time again (1.45 s on Wi-Fi). A server that ignores `Range` would make each range
  re-read the file from its start. Sending later ranges to the CDN's final URL avoids the trackers, but that URL is
  signed and expires, and it moves the extra requests to the CDN rather than removing them.
- **Block on the cache (`FLAG_BLOCK_ON_CACHE`).** No byte is fetched twice, but the download holds its lock on the
  whole rest of the file, so the player couldn't start until the download ends: 40 s or more for a large episode on
  a slow network. A seek ahead of the download would wait for it too.
- **Accept the overlap, and record the measured number in ADR-031.** No code, but it means 20–30 % more data for
  every new episode on a fast network, and about 2 MB more on a slow one, which is where data costs most.
- **Media3's default pieces of 5 MB with the waiting player.** No more files, but the first audio waits for 5 MB: 40 s
  on a 1 Mbps network.

## Consequences

- An episode played as it downloads is fetched once, on any network that keeps up, and a play goes through the
  publisher's redirects once, for the download, where it went through them twice. That is fewer requests to
  services Rolabox doesn't control, not more.
- The player can't get ahead of the download. Where the download is slower than the episode, playback waits for it,
  which it would also do fetching itself over the same network.
- The first audio waits for the first piece of 256 KB, about 2 s on a 1 Mbps network, where the player alone needed
  less. On a fast network the difference doesn't show.
- A download that is queued behind others, which happens only with two already running, is waited for up to 8 s
  before the player fetches itself.
- A stalled download is waited for up to 8 s before the player fetches itself. In a dead zone that fetch fails too,
  so the waiting state ADR-031 describes comes up to 8 s later than it did.
- A download is now many files: about 100 for a 26 MB episode and 400 for a 100 MB one. Removing an episode is still
  one call, by its key.
- Rolabox has code of its own in the player's read path, between Media3's cache and the network, where a mistake
  shows as a stall. Its tests make slow, stalled and cut-off networks on purpose, with a real player, a real download
  and a server on the loopback.

## Rules

1. `[enforced]` The player never fetches what the download will soon have: an episode played as it downloads, on a
   network slower than the player reads, or one that stalls briefly, is fetched once, by the download alone
   (`WaitForDownloadTest`).
2. `[enforced]` The player waits for a download only while it is under way or just added, has fetched or opened
   within 8 s, and will get to the bytes within 5 s at its rate. Otherwise it fetches them itself, without writing:
   a seek far ahead of the download is fetched at once, and a stalled or gone download isn't waited for
   (`DownloadProgressTest`, `WaitForDownloadTest`, `StreamWhileDownloadingTest`).
3. `[convention]` A download writes the cache in pieces of 256 KB, `PIECE_BYTES` in `EpisodeCache`.
4. `[enforced]` An episode's downloaded bytes are removed only through Media3, by its cache key
   (`DownloadManager.removeDownload` or `Cache.removeResource`), which removes all of its pieces. Rolabox's code
   never deletes them by file or by folder; Android erasing the app's data when an account is deleted
   ([ADR-037](037-deleting-an-account.md)) removes the cache as a whole (`WaitForDownloadTest`).
