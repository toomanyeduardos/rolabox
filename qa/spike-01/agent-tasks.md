# Spike agenticQA/01: the three tasks

## Task A: check a card

Check these acceptance criteria from card library/04 ("Permission and empty states on a device")
on the running emulator. The fixture songs are already on it. Start each section from a clean app
state (`pm clear`, which also resets the permission).

Not asked and granted:
1. Opening the app does not show the permission prompt. It only appears the first time Music is opened.
2. Granting it starts the scan with no further input, and the Music menu appears with the music found.
3. Reopening the app and Music does not ask again.

Denied once:
4. Denying shows the row "Allow music access to browse your songs. Select to ask again."
5. Turning the wheel does nothing to the row, and MENU goes back to the main menu.
6. Reopening Music does not bring the prompt up on its own, also after killing the app
   (`adb shell am force-stop com.eduardoflores.rolabox`).
7. Center on the row shows the prompt again.
8. Granting from there starts the scan.

Denied twice:
9. The second denial shows the row "Allow music access in Settings. Select to open Settings."
10. It still shows that row after killing and reopening the app.
11. Center opens Rolabox's page in system settings, and no prompt appears.

Report: a table with each item's number, **pass**, **fail** or **inconclusive**, and one line of
evidence. Then a list of bugs, if any.

## Task B: find bugs

Explore playback and the music permission flow for at most 30 minutes of your own time, and find
bugs. Some things to try: playing a song, ⏯, ⏭ and ⏮ on Now Playing, the position "N OF M", what
happens on first launch and when Music is opened. You decide what else to try.

Report: each bug with steps, expected, actual, and how sure you are (high, medium, low). Then a
short list of what you tried that worked as expected.

## Task C: write a test

Write a Maestro flow at `qa/spike-01/runs/<your run folder>/play-song.yaml` that:
from a clean app state, gets past Sign in in no-account mode, opens Music, grants the permission,
opens Songs, plays the first song, and checks that Now Playing shows it. Run it with
`maestro test <file>` and fix it until it passes twice in a row. Maestro's `launchApp` grants all
permissions unless you pass `permissions: { all: unset }`.

Report: the final flow, how many runs it took to pass, and anything that was hard.
