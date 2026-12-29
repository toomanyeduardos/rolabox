# Playback: Shuffle, Repeat, closing the app and listening on another phone

What Shuffle, Repeat and Shuffle Songs do, what closing the app does, and what comes from the user's other phones. This
is a living doc: a ticket that changes the behaviour updates it. The architecture behind it is
[ADR-006](../adr/006-library-artwork-and-playback.md).

## The two settings

| Setting | Values | Default | Stored as (ADR-003) |
| --- | --- | --- | --- |
| Shuffle | Off, Songs, Albums | Off | `shuffle`: `OFF`, `SONGS`, `ALBUMS` |
| Repeat | Off, One, All | Off | `repeat`: `OFF`, `ONE`, `ALL` |

- **They are preferences,** in `UserData`, stored by `:common:userdata` and synced as fields of
  `users/{uid}/settings/preferences` like Clicker, with their rules tests (ADR-003, rules 23, 24 and 28).
  They are the user's choice, not this installation's, so they sync (ADR-003, rule 27).
- **Each is a row of the device's Settings,** whose value steps in place on center ([device.md](device.md)): Off, Songs, Albums, Off, and Off, One, All, Off.
- **They change only there.** The media notification, the lock screen, a Bluetooth device and any other
  controller of the session are not offered shuffle or repeat (below), so a setting never changes from
  outside the device.
- **Playback reads them itself.** `:device:playback:impl` observes them through `UserDataRepository`,
  so the settings screen only stores them, as it does Clicker, and a value that arrives by sync applies
  as one set on the phone does.

## Shuffle: the order the queue plays in

The **list** is still what ADR-005 says: the list the row was selected from, in the order it is shown.
Shuffle decides the **play order**, the order in which the queue goes through it.

- **Off:** the play order is the list's order, from the selected row, with the rows before it before
  it (ADR-005, rule 17).
- **Songs:** the selected row plays first, and then every other song of the list once, in a random
  order. Every song plays once in a round, and none twice.
- **Albums:** the selected row's album plays first, from that row to the end of the album, and then
  the list's other albums in a random order, each whole and in its own order (disc, then track, as the
  album's list shows it). The songs of the first album that come before the selected row play last, so
  each song still plays once in a round. A list with one album, such as an album's own list, plays in
  its order, from the selected row, as with Off.
- **⏮ goes back through the play order,** which is the order the songs were played in: at or below
  3 s it starts the song that played before this one. ⏭ starts the next one in the play order. The
  ends that ADR-005 names, "the first item" and "the last", are the ends of the play order.

## Repeat: what happens at the ends

- **Off:** after the last song of the play order, the queue ends, and nothing is loaded (ADR-005).
- **One:** when the loaded song ends, it starts again at 0:00, and that is a start of an item (ADR-005,
  rule 10). ⏮ and ⏭ move through the queue as with Off, and do nothing at its ends as with Off: Repeat
  One repeats only what ends on its own.
- **All:** after the last song, the first starts. ⏭ on the last song starts the first, and ⏮ on the
  first song, at or below 3 s, starts the last.
- **All, with Shuffle on:** each round has a new order. When the last song of a round ends, or ⏭ is
  pressed on it, the next round is a new random order of the whole list, by the same Shuffle value, and
  it never starts with the song that just played. ⏮ on the first song of a round goes to the last song
  of that round's order, not to the song that played before it.

## Changing a setting while a queue plays

Both apply at once, and the loaded song is never interrupted: it keeps playing, or stays paused, where
it is.

- **Shuffle turned on, or from one value to the other:** the loaded song becomes the first of a new play
  order, and the rest of the list follows it by the new value, as if the song had just been selected.
  ⏮ at its start then restarts it, since nothing is before it.
- **Shuffle turned off:** the play order is the list's order again, at the loaded song: the song after
  it in the list is next, and the one before it is previous.
- **Repeat:** the next end, or the next ⏮ or ⏭ at an end, follows the new value. The order doesn't
  change.

## Shuffle Songs on the main menu

- **It plays the whole library, every song of every album, in a random order,** starting from a random
  song. It is the list Songs, shuffled as Shuffle Songs would shuffle it, and Now Playing is pushed
  (ADR-005).
- **It doesn't read or change the Shuffle setting.** Its queue is shuffled because of how it was
  started, not because of the setting, so turning Shuffle off while it plays leaves it shuffled, and
  turning it to Albums leaves it by songs.
- **With nothing to play, it opens Music,** which says why and what to do: it asks for the audio
  permission, or opens Settings when Android won't ask again, or says that it is looking for music or
  found none. That holds without the permission even when songs were indexed before it was revoked,
  since none of them could be read. What is loaded stays loaded. Once there is music, the user is in
  Music, and shuffling doesn't start by itself.
- **Any other failure is told in a toast,** as for a song
  ([device.md](device.md#when-playing-fails)).
- **Repeat applies to it** as to any queue. With Repeat All, each round is a new random order of the
  library.
- **The row plays on center.** It isn't a song, so it isn't a playable row in ADR-005's sense, and ⏯ on
  it plays or pauses what is loaded, as on any other row that isn't a song.
- **It is a play of its own in the `:api`,** next to `play(source, from)`: a call that shuffles a source
  and starts from a random item.

## Now Playing

- **An icon for Shuffle and one for Repeat show while they are on,** with a different one for Repeat
  One. Shuffle Songs' queue shows the Shuffle icon, since it plays shuffled, whatever the setting says.
- **The time is the audio's own length** once the player has read it, as the system's controls show
  it. Until then it is the library's length, or the feed's for an episode, which can be shorter: a
  feed's length often leaves out the ads inserted into the audio.
- The icons are drawn by the design system ([ADR-004](../adr/004-ui-design-system-accessibility-and-screenshots.md)) and
  are in `player-designs/device`.

## Closing the app

- **Swiping the app away from the recents stops playback,** playing or paused. The service stops, the media
  notification goes, and where it was is stored. Opening the app again loads it, paused, at that place.
- **The media notification shows only while something plays, and for ten minutes after a pause.** Opening the app
  loads what was stored and shows none until it plays. So closing the app never leaves one behind.
- **Going to the background doesn't stop playback:** Home, another app and the screen turning off leave it playing.
- **An episode still downloading finishes its download** after the app is closed. Only the audio stops.
- **The system may still offer to resume,** on a card of its media controls, and a headphone button can. Nothing
  plays until one is pressed (ADR-006, rule 43).

## What is restored

The point that ADR-006 restores after the app is killed gains the order, so a shuffled queue comes
back as it was. It stays on the phone and is never synced (ADR-006, rule 11).

- **A shuffled queue stores its play order,** as the `PlaybackItemId`s of the round it is in, and
  whether it was started by Shuffle Songs. A queue in the list's order stores no order, as now, since
  the library gives it again.
- **The order is stored when it changes,** on a play, a change of Shuffle and a new round, and not
  every few seconds as the position is: the whole library's order is too large to write that often.
- **The point's index is into the play order** when there is one, and into the list's order when there
  isn't.
- **A song that is gone leaves the stored order** as it leaves the queue (ADR-006), and the point gives
  way to the song now at its place, as it does today.
- **An order that can't be read, or that doesn't hold the stored song, is dropped:** the queue comes
  back with a new order by the same rules, from the stored song.
- **The settings are not part of the point.** They are preferences, read as they are when the queue
  comes back. A queue stored shuffled and restored with Shuffle off is in the list's order, at the
  stored song, as if Shuffle had been turned off while it played.


## Listening on another phone

While signed in, an episode listened to on one phone can be picked up on another (what syncs is in
[podcasts.md](podcasts.md#listening-on-more-than-one-phone)).

- **With nothing loaded, the episode listened to last is loaded, paused, where it was left,** when the
  app is opened or as sync brings it while the app is open. Only an episode last listened to on
  *another* phone is: a phone never brings back its own after its queue ended.
- **What is loaded always stays,** a paused song or episode too, and nothing that plays is interrupted.
- **The same episode, paused here, goes on to where the other phone left it.**
- **None is loaded when** it is played, or its show isn't in this phone's library, or something else was
  listened to later on this phone among the podcasts. An older episode isn't loaded in its place.
- Songs don't sync, so a song played on another phone is never loaded.
