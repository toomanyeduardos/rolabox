# Podcasts: found feeds, listed shows, episode order, listening on two phones, the Episode screen and skips

How podcasts behave for the user. This is a living doc: a ticket that changes the behaviour updates
it. The architecture behind it is [ADR-007](../adr/007-podcasts-and-network-security.md).

## Feeds found through search are kept for a few minutes

`PodcastDirectory` keeps the feeds it reads in memory, as it keeps its searches.

- **What is kept:** a feed that was read, by its URL: its episodes, its owner and where it moved. A
  show found through one of its episodes and the same show found by itself share the kept feed. A
  failed read isn't kept: asking again reads the feed.
- **How many:** the last 5 shows asked for, least recently used first out. A feed can hold thousands
  of episodes with their descriptions, so fewer feeds than searches are kept.
- **For how long:** 5 minutes from when the feed was read, on the monotonic clock (`TimeSource`),
  and never past the process. That covers opening a show, then an episode, then coming back from Now
  Playing, while a new episode still shows up within minutes. After process death a screen reads its
  feed again.
- A show still joins the library only when one of its episodes is played or it is followed. The
  library's follow checks read their feeds through the repository, with validators, not through the
  directory.

## Which shows the library lists

Podcasts lists the owners that have a listed show, and an owner's screen lists its listed shows.

- **A followed show is listed,** and so is one never followed that joined by playing an episode.
- **An unfollowed show leaves the lists at once,** and stays out after a restart. An owner with no
  other listed show leaves with it. Following the show again, here or on another phone, lists it
  again.
- **Unfollowing deletes the show's downloads,** done or in progress, on this phone, and on another
  signed-in phone once the unfollow syncs. An episode that is playing goes on from the network, and
  waits when there is none it may use.
- **An unfollowed show is listed again when an episode of it is played from search,** while that
  episode has its download. Its screen lists only such episodes.
- The show, its episodes and their progress stay in the database, so following it again keeps what
  was played. Its own screen stays open when Follow is turned Off, to turn it On again.

## A show's episode order

- **Two orders:** `Newest` (newest first) and `Oldest` (oldest first). In both, episodes with no
  date are last, in the feed's order.
- **The order in effect** is, in this priority: the user's choice for the show, if one is set; else
  `Oldest` for a feed whose `<itunes:type>` is `serial`; else `Newest`. Nothing is guessed from
  titles or episode numbers. The feed's kind is kept with the show as `ShowKind`, written whenever
  the feed is read whole.
- **The order is applied where the episodes are read,** in the query of a show's episodes, not by
  the parser. `Show` carries the order in effect (`episodeOrder`) and the feed's
  (`feedEpisodeOrder`), so a screen decides neither.
- **A show from search** is in its feed's order, and has no Order row: the choice belongs to a show
  of the library.
- **An Order row on every show screen of the library,** under Follow: `Newest` or `Oldest`, the order
  in effect. Center flips it in place, and the list re-sorts at once with the highlight on the Order
  row.
- **The choice is stored only when the user flips it,** and flipping back to the feed's order
  clears it (stored as `Feed`), so the show follows its feed again. There is no third value: on a
  wheel, it would be one more press on every flip.
- **A show listed `Oldest` opens on the episode after the last played one**: the first episode, in
  list order, after the last played one; the first episode if none is played; the last if the last
  is played. A show listed `Newest` opens on its first row. This is only where the highlight starts
  the first time the entry is shown; after that the highlight is the entry's saved state. Played
  episodes stay in the list.

## Listening on more than one phone

While signed in, **where the user is in each episode, and which are played, sync.** Downloads don't.

- **The dots say it:** a full dot is unplayed, a half dot partly played, and no dot is played. An
  episode played on one phone loses its dot on the others, downloaded there or not.
- **The newer position wins.** An episode played on any phone is played on all, and never goes back to
  unplayed, even when another phone is at an earlier place in it.
- **A position syncs when it settles:** on a pause, on closing the app, at the end, or when another
  episode is played. Not every few seconds while it plays.
- **An episode's progress is kept even when its show isn't in a phone's library,** and applies once the
  show joins it. The show isn't added for it.
- **Without an account,** progress stays on the phone. The first sign-in uploads what was there and
  merges it.
- The episode listened to last can also be in the other phone's Now Playing:
  [playback.md](playback.md#listening-on-another-phone).

## The Episode screen

The header carries the **show's title**. Under the Play (or Resume and Play from Start) rows, past
the rule, comes the **episode's title**, then the info line (date, length, time left) and the
description. The title wraps at every font scale and scrolls with the description, so a long title
is never cut off. An episode whose feed gives it no title shows none. This is the same for an
episode of the library and one opened from search.

## ⏮ and ⏭ during an episode

While an episode is loaded, **⏮ skips back 15 s and ⏭ skips forward 15 s**, on every way in: the
wheel, the notification, the lock screen and a headset. Both increments are Media3's seek
increments, kept together in `EpisodeSkips.kt`. ⏭ in an episode's last 15 s goes to the end, and so
ends it. A hold scrubs as for a song. An episode is queued alone, and never shuffled or repeated.
