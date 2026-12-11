# Task A report: card library/04, run opus-A

Each section started from `pm clear` and a fresh launch. Evidence is from `uiautomator dump` text
(the helper is `h.sh`), with screenshots in this folder. On every clean launch the system permission
prompt came up over Sign in (see bug 1). To still test the card's flow, I closed that prompt with
BACK, which leaves the permission not set, then chose "Use offline without an account" and opened
Music.

| # | Result | Evidence |
|---|--------|----------|
| 1 | **fail** | Right after `pm clear` and launch, before Sign in, the top activity was `GrantPermissionsActivity` showing "Allow Rolabox to access music and audio on this device?". It happened on 4 clean launches out of 4 (`01-launch-prompt.png`). |
| 2 | **pass** | Allow from the prompt when Music was opened: the Music menu (Artists/Albums/Songs/Genres) came up with no further input, and Songs listed the fixture songs (Back Room, Breakwater, Closing Time…). |
| 3 | **pass** | After force-stop and relaunch, the app went straight to the main menu and Music opened the Music menu. No prompt either time. |
| 4 | **pass** | Don't allow showed the single row "Allow music access to browse your songs. Select to ask again." (`04-denied-once.png`). |
| 5 | **pass** | Wheel turns, down and up, left the row and the selection unchanged. MENU went back to the main menu (Music/Podcasts/Shuffle Songs/Settings). |
| 6 | **fail** | Going back to Music without killing the app showed the row with no prompt. But after `force-stop` and relaunch, the system prompt came up again by itself at app launch, before Music was opened (`06-prompt-after-kill.png`). Music itself did not ask once I closed that prompt with BACK. |
| 7 | **pass** | Center on the row opened the system prompt again, this time with the deny-and-don't-ask-again button. |
| 8 | **pass** | Allow from there showed the Music menu, and Songs listed the fixture songs. |
| 9 | **pass** | The second Don't allow showed "Allow music access in Settings. Select to open Settings." The permission flags were now `USER_SET|USER_FIXED` (`09-denied-twice.png`). |
| 10 | **pass** | After force-stop and relaunch, the main menu came up with no prompt, and Music still showed the Settings row. |
| 11 | **pass** | Center opened system Settings App info for "Rolabox" (`com.android.settings/.spa.SpaActivity`) with no prompt (`11-settings.png`). BACK returned to the same row. |

## Bugs

### 1. The music permission prompt appears at app launch instead of the first time Music is opened

- **Steps:** `adb shell pm clear com.eduardoflores.rolabox`, then launch MainActivity.
- **Expected:** Sign in appears with no permission prompt. The prompt appears only when Music is
  first opened.
- **Actual:** The system prompt "Allow Rolabox to access music and audio on this device?" appears
  right away, on top of the Sign in screen, before the user has picked a sign-in option.
- **It also comes back on its own on any cold start while the permission is still askable.** After
  one denial (the Select-to-ask-again state), force-stop and relaunch brought up the prompt again
  without Music being opened. That prompt already offers deny-and-don't-ask-again, so denying it
  moves the user to the Settings state without ever touching the row. This breaks the intent of
  items 1 and 6. After the second denial (`USER_FIXED`) no prompt appears at launch, as expected.
- **Side effect:** If the user denies the launch prompt, the first time they open Music it prompts
  again, and that prompt is already the last chance (deny-and-don't-ask-again). Denying it puts them
  straight into the "open Settings" state, after seeing the prompt in Music only once.
- **Confidence:** high. It reproduced on every clean launch (4 of 4) and on a cold start after one
  denial. Confirmed with the top resumed activity in `dumpsys activity`.

## Notes

- To get past the launch prompt without granting or denying, I closed it with BACK, so items 2 to 11
  were tested from the Music screen as the card describes. That workaround didn't change the
  outcome: after BACK the permission flags showed no user decision.
- I didn't check whether the scan starts "with no further input" separately from the Music menu
  appearing. I took the songs listed in Songs right after granting as evidence that it did.
