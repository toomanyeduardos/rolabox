# Task B report (opus-B)

Fixture library: 17 songs. Helper script: `h.sh`. Screenshots: `01-launch-prompt.png`, `02-before-next.png`, `03-after-next.png`, `04-np-wheel.png`, `05-music-after-launch-deny.png`, `06-relaunch-prompt-over-menu.png`.

## Bugs

### 1. ⏭ on the wheel skips two songs instead of one — confidence: high
- Steps: Music > Songs, play "Closing Time" (3 OF 17), pause with ⏯, tap ⏭ once (`input tap 812 1720`).
- Expected: 4 OF 17 "Cold Light".
- Actual: 5 OF 17 "Front Room". Seen every time (about 12 taps): 3→5, 5→7, 4→6, 7→9, 9→11, 11→13, 13→15, 15→17; at 16 it lands on 17 (clamped). Same while playing (4→6) and with Shuffle on (1→3). The media session's active item id agrees with the screen, so the player really moves two items.
- For comparison: `KEYCODE_MEDIA_NEXT` moved one song (6→7), and ⏮ on the wheel always moved exactly one song back (7→6→5→4, 17→16, down to 1; at 1 it stays at 1). So the problem is only the on-screen ⏭ button.

### 2. The music permission prompt appears on app launch, before Music is opened — confidence: high
- Steps: `pm clear`, launch the app.
- Expected: no prompt until Music is opened for the first time (card library/04, item 1).
- Actual: the system dialog "Allow Rolabox to access music and audio on this device?" shows over the Sign in screen right at launch (`01-launch-prompt.png`). Reproduced on 3 clean launches.
- It is also asked again on every launch while not granted: after "Don't allow" at launch, force-stop and relaunch shows the prompt again, this time over the main menu (`06-relaunch-prompt-over-menu.png`).
- Consequences seen:
  - Denying at launch, then opening Music, brings the prompt up again on its own (instead of the "Allow music access to browse your songs. Select to ask again." row).
  - Denying at launch twice (two launches) permanently denies the permission before the user ever opened Music: Music then shows "Allow music access in Settings. Select to open Settings." directly.

### 3. Now Playing briefly showed "17 OF 17" with no title, artist or album — confidence: low
- Steps: Songs, play the last song "Undertow", dump the UI about 1 s later.
- Actual: one `uiautomator dump` showed only "Now Playing", "17 OF 17" and "MENU" (no title/artist/album/position rows) while the media session was already STOPPED with description null; then the app returned to Songs.
- Could not reproduce in 2 further attempts (one with 6 quick screenshots); likely a transient frame as the queue ends. Inconclusive whether a user would see it.

## Worked as expected
- Allow at the (launch) prompt: Music shows Artists/Albums/Songs/Genres, Songs lists 17 songs.
- Playing a song from Songs opens Now Playing with the right "N OF M" (3 OF 17, 17 OF 17), title, artist, album, and the media session shows the same song.
- ⏯ pauses and resumes (PAUSED(2)/PLAYING(3) in media_session); also works from the Podcasts screen.
- Songs auto-advance (1 → 3 OF 17 after ~4 s of playing).
- ⏮ moves back one song; at 1 OF 17 it stays on song 1. ⏭ at 17 OF 17 stays on 17.
- At the end of the queue playback stops, the app returns to Songs, and the main menu's "Now Playing" row disappears.
- Turning the wheel on Now Playing shows a VOLUME bar (46%).
- MENU from Now Playing goes back to Songs; main menu shows "Now Playing" while a queue exists and it reopens the current song.
- Shuffle Songs starts at 1 OF 17 with the "Shuffle on" indicator.
- Queue survives force-stop: after relaunch the main menu has Now Playing at 5 OF 17 "Front Room", and ⏯ plays it.
- Denied twice: the Settings row opens Rolabox's App info page; granting (via `pm grant`) and pressing Back shows the Music menu without further input.
