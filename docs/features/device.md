# The device: what each control does

How the device behaves for the user. This is a living doc: a ticket that changes the behaviour
updates it. The architecture behind it is [ADR-005](../adr/005-the-device.md).

## What each control does

An item is **loaded** from the moment it starts until its queue ends. A loaded item is either
**playing** or **paused**: a paused item is loaded.

| Control | On a list | On Now Playing |
| --- | --- | --- |
| Turn | Moves the highlight | Scrub mode: moves the marker. Otherwise: changes the volume |
| Center | Opens the highlighted row, or plays it | Selects scrub. In scrub: seeks to the marker and leaves scrub |
| MENU | Goes back one screen. Does nothing on the main menu | In scrub: leaves scrub without seeking. Otherwise: goes back one screen |
| Hold MENU | Goes to the main menu | Goes to the main menu |
| ⏮ | Restarts the loaded item, or goes to the previous one at its start. Nothing if none is loaded | The same. In scrub: leaves scrub without seeking first |
| ⏭ | Next item if one is loaded. Otherwise nothing | Next item. In scrub: leaves scrub without seeking first |
| Hold ⏮ ⏭ | Seeks in the loaded item. Otherwise nothing | Seeks. In scrub: leaves scrub without seeking first |
| ⏯ | On a playable row, plays it. On any other row, plays or pauses the loaded item | Plays or pauses. In scrub: leaves scrub without seeking first |

- **What the wheel does depends on the screen, not on playback.** Turning changes the volume only
  on Now Playing. That is what lets the user browse while something plays.
- **What ⏮ and ⏭ do depends on playback, not on the screen.** They never move in the tree.
- **⏯ on a playable row does what center does:** it plays that row in place of what was loaded,
  and Now Playing is pushed. A playable row is the last level of the tree, such as a song or an
  episode. On every other row ⏯ plays or pauses the loaded item, and does nothing when nothing is
  loaded. So on a list of songs ⏯ never pauses: pausing is done from a list that isn't playable,
  or from Now Playing.
- **Only ⏯ and playing a row change whether the item is playing.** ⏯ pauses a playing item, and
  plays a paused one from where it was. Playing a row always starts playing. ⏮, ⏭, their holds and
  a seek move in the item or in the queue and leave the rest as it was: a paused item stays paused.
- **A hold of ⏮ or ⏭ seeks for as long as the button is held,** backwards or forwards, at one
  speed that is faster than playing, and stops when the button is released. It stops at the start
  and at the end of the item, and the item doesn't end during the hold: a hold never changes the
  item. On release a playing item goes on from where the hold left it, so one left at its end ends
  then, and the next item starts or the queue ends. A paused item stays where the hold left it.
- **Scrub is a mode of the Now Playing screen, not a destination.** Center selects it, and while it
  is selected a turn moves a marker on the bar, with its times. The music keeps playing from where
  it was. Center is the accept: it seeks to the marker and leaves scrub. So is waiting: scrub ends
  on its own after 3 s without a turn, counted again from each turn, and seeks to the marker. MENU
  is the cancel: it leaves scrub without seeking, and Now Playing stays. A second MENU goes back one
  screen. With nothing selected, a turn changes the volume, and the volume bar returns to the time
  after 2 s. The mode and the marker are the screen's own state, and the screen stack doesn't change.
- **How far a turn moves the marker depends on how fast the wheel turns, and on the item's length.** A
  slow turn, under one rotation a second, is for landing on a moment: 1 s for each of the 16 steps of
  a rotation, and 2 s in an item longer than 10 minutes. From there a rotation is 10 % of the item, 20 %
  from two rotations a second and 40 % from three, and never less than 1 s, or 2 s, for each step the
  wheel reports. So a fast spin crosses a 1 h episode in two to three rotations, and a song of up to
  4 minutes always moves 1 s for each step. A song and an episode of the same length move the same.
- **Scrub belongs to the song it was selected on.** When another song is loaded, by ⏮, by ⏭ or by
  the queue moving on, or when the queue ends, scrub ends and nothing is sought: a marker is never
  applied to a song it wasn't set on. ⏮ ends scrub also when it restarts the same song: the
  playback state says when an item starts, and a marker belongs to one start of its song.
- **A playback button wins over scrub.** ⏮, ⏭, ⏯ and a hold of ⏮ or ⏭ leave scrub without seeking,
  and then do what they always do. That holds when the button changes nothing, as ⏭ on the last
  song: the button was pressed, and scrub is over. The marker is never sought after a button, since
  the user has just said where the song should be.
- **Scrub ends when the app goes to the background,** and nothing is sought. The app is left with
  the system's back or with Home, and the 3 s wait is not an accept the user can see from outside
  the app. Now Playing is on the time when they return.
- **Playing a row queues its whole list, and starts from that row.** The queue is the list the row
  was selected from, in the order it is shown, including the rows before it. Song 3 of 10 is
  followed by songs 4 to 10, and ⏮ at its start goes back to song 2. Now Playing is then pushed.
- **⏮ restarts the loaded item first.** When the item's position is past 3 s, ⏮ starts it again at
  0:00. At 3 s or less it starts the previous item of the queue at 0:00, so a second ⏮ soon after
  the first goes back one. The first item has no previous one, and ⏮ restarts it at any position.
  The threshold is the playback area's, since the position is its state: the handler of ⏮ asks for
  the previous item, and doesn't read the position.
- **⏭ starts the next item of the queue at 0:00,** wherever the loaded item is, and does nothing
  on the last.
- **Shuffle and Repeat change the order and the ends** ([ADR-006](../adr/006-library-artwork-and-playback.md)). ⏮ and
  ⏭ move through the order the queue plays in, which is the list's unless Shuffle is on, and with
  Repeat All they wrap: ⏭ on the last starts the first, and ⏮ at the start of the first starts the
  last. The main menu's Shuffle Songs plays the whole library in a random order.
- **Now Playing is only ever the top of the screen stack.** It is pushed by playing something, or by
  the main menu's Now Playing row. When the queue ends, nothing is loaded: Now Playing is popped
  if it is showing, and the main menu's row goes away. When it stopped because nothing left could be
  played, Now Playing stays, as below.
- **The volume is the system's media volume.** The wheel and the hardware keys change the same
  value, and each shows the other's change. One step of the wheel is one step of that volume
  ([ADR-006](../adr/006-library-artwork-and-playback.md)).

## When playing fails

Playing a row can fail: the list it is in can't be read from the library, or the song is no longer
in it. Nothing is loaded in place of what was, Now Playing isn't pushed, and the user is told why
in a **toast**, with a message for each kind of failure. The playback area's error doesn't reach a
composable: the ViewModel turns it into a UI type ([ADR-002](../adr/002-data-flow-async-and-errors.md), rule 24).

A toast is the system's, and is drawn over the device and not in its display. It is the least that
tells the user, chosen so that no failure is silent before the display has a message of its own.
Shuffle Songs with nothing to play is the one exception: it opens Music, which says why in the display and
asks for the permission when that is what is missing ([playback.md](playback.md#shuffle-songs-on-the-main-menu)).
This is about an action that fails. A screen that has nothing to show, or can't load its content,
says so in the display.

## When a song can't be played

A file can fail with no action to answer: corrupt, truncated, an unsupported codec, DRM, or gone. It is skipped
([ADR-006](../adr/006-library-artwork-and-playback.md)), the queue goes on, and Now Playing says so in the display, not in a toast.

- **A skip takes the cover art's place for 4 s:** the song's title, the count when there were several in a row, and
  why. Nothing else on the display moves, and the wheel works as usual. A skip is a start of an item, so it ends scrub.
- **When nothing left in the queue can be played,** playback stops and nothing is loaded, so the record and the main
  menu's row go away. Now Playing stays and says so, until MENU goes back or another row is played.
- **Another screen showing tells nothing of it.** The device has no message outside Now Playing, and the list under
  the user's hand shouldn't change.

