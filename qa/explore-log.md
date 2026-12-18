# Explore log: what has been explored

One entry per exploration, newest first, added by `/rolabox-qa-explore` from the run's report. The skill reads it to
pick the area explored least recently, and the agent reads it to try something not tried before in that area. Each
entry lists what was tried, so the next run starts elsewhere.

<!-- Each entry:
## <date>: <charter area> (<build>)

- **Tried:** <each thing tried, one line each>
- **Found:** <bugs and "decide if intended" items, or nothing>
- **Not reached:** <what it meant to try and couldn't, and why>
- **Next time:** <ideas left untried>
-->

## 2026-12-18: Process death (e9863ba4, Rolabox_API_34)

- **Tried:**
  - `am kill` while playing and while paused: the process survives, since the playback service is in the foreground.
  - A real death (Home, swipe away in Recents, `am kill`, the process gone, launch): the queue and position come
    back (paused Back Room at 0:09, 1 OF 18). The same after Shuffle Songs (Cold Light at 3.5 s).
  - After a death, the Now Playing row is on the main menu; opening it shows Repeat One kept, and ⏭ moves on.
  - A death in Settings → Main Menu: it reopens there with the highlight kept, and MENU goes back to Settings.
- **Found:** [After the app was killed, Now Playing shows for 2 s, then drops to the main menu](https://trello.com/c/pPEbYw3B)
  (S3). Not filed: "Home and launch go to the main menu", which came from the tool's reset, since fixed.
- **Not reached:** a death while playing (the foreground service); a podcast episode; whether a shuffled order
  survives a death (not compared).
- **Next time:** a death with Repeat or Shuffle on, near the end of a song, in a scrolled list, twice in a row; a
  podcast episode partway.
