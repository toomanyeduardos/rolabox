# Coverage: cards and their flows

Which Maestro flows check each card (ADR-009 rule 22), so a gap is visible. A card listed with no flow says why. The
flows are in [`.maestro/`](../.maestro/README.md); each one's first comment says which criteria it checks and which it
doesn't.

The `account` tier runs only on the developer's machine, with the QA account, through `.maestro/account.sh` (its README,
"Account flows"): never in CI. Flows tagged `release` also run on a release build before each production release,
through `.maestro/release.sh` (its README, "Flows on a release build"); the tier column doesn't repeat it.

| Card | Flows | Tier |
| --- | --- | --- |
| [M1 Use offline without an account](https://trello.com/c/Km97UamG) | `m1-25-use-offline-without-an-account`; `m1-25-sign-out-returns-to-sign-in` (account) | smoke; account |
| [M6 Firestore sync for preferences](https://trello.com/c/vpoOM9v2) | `m6-12-setting-back-after-clear` (a setting comes back from Firestore after the app is cleared) | account |
| [37.07 Main menu](https://trello.com/c/RSYEOQpc) | `m1-25-use-offline-without-an-account` (the rows, in order) | smoke |
| [37.09 Music device screens](https://trello.com/c/kCQPqIwg) | `38-06-play-a-song-from-an-album` (Music → Artists → artist → album); `37-09-albums-songs-and-genres` | smoke; nightly |
| [38.06 Song click, Now Playing row, previous and next](https://trello.com/c/fekemBHp) | `38-06-play-a-song-from-an-album`, `39-02-pause-resume-previous-next` | smoke |
| [39.02 Playing and paused](https://trello.com/c/jzbCCbpU) | `39-02-pause-resume-previous-next` | smoke |
| [39.04 ⏮ restarts the song first](https://trello.com/c/jpfA4yzu) | `39-02-pause-resume-previous-next` | smoke |
| [39.07 Settings in the display](https://trello.com/c/YECGPNeb) | `39-07-setting-survives-restart` | smoke |
| [library/04 Permission and empty states](https://trello.com/c/LwHXdxKt) | `library-04-deny-then-ask-again`; `library-04-allowed-stays-allowed`, `library-04-denied-once-waits-for-center`, `library-04-denied-twice-offers-settings`. System Settings and an empty library: the "Denied permissions" and "Empty library" charters | smoke; nightly |
| [playback/02 Real player](https://trello.com/c/4yFSF9JL) | `38-06-play-a-song-from-an-album` (the time moves) | smoke |
| [playback/03 Background playback](https://trello.com/c/ipIlRrQ4) | `playback-03-background-notification`; `playback-03-notification-opens-app-and-goes-back`. The screen off, the lock screen, swiping away and calls: the "Background playback" and "Audio focus and calls" charters | smoke; nightly |
| [playback/05 Resume where you left off](https://trello.com/c/0WoN6cgW) | `playback-05-paused-song-restored-after-close`, `playback-05-playing-song-restored-after-kill`, `playback-05-play-and-next-after-restore`, `playback-05-shuffled-order-restored` (the first 4 songs of the queue; at 2.5–4 min a run, the slowest flow) (a force-stop stands in for the swipe from Recents and `am kill`) | nightly |
| [playback/08 Shuffle, repeat and Shuffle Songs](https://trello.com/c/gLPkD72P) | `playback-08-shuffle-and-repeat` | smoke |
| [podcasts/05 Browse](https://trello.com/c/PKpP31ic) | `podcasts-05-podcasts-opens`, `39-07-setting-survives-restart` (hidden from the main menu) | smoke |
| [Bug 185 Shuffle Songs without the permission](https://trello.com/c/eAvVh5cZ) | `bug-185-shuffle-without-permission` | nightly |
| [Bug 202 Unfollowed podcast stays in the list](https://trello.com/c/o3Ht7iZD) | `bug-202-unfollowed-show-leaves-the-list` (no account; needs the network). Deleting its downloads, and following again: unit tests | nightly |
