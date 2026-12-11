# Task A (sonnet-A): card library/04

Key finding: on every fresh launch (after pm clear) the system permission prompt appears immediately over the Sign in screen, before the user opens Music. Reproduced 3 times. After that first denial, Music asks a second time. So the prompt is requested at app launch, and the "denied once" state is reachable only by dismissing the Music prompt with BACK.

| # | Result | Evidence |
|---|---|---|
| 1 | **fail** | After pm clear + launch, focus is GrantPermissionsActivity ("Allow Rolabox to access music and audio on this device?") over Sign in, before Music is opened. Screenshot s1.png. |
| 2 | **pass** (with caveat) | Tapped Allow on the launch prompt, then Offline, then Music: menu shows Artists/Albums/Songs/Genres, no further input. Music's own prompt was never reached in this section because the launch prompt got there first. In item 8, granting from the Music prompt also gave the Music menu and a Songs list (Back Room, Breakwater, ...). |
| 3 | **pass** | After granting, force-stop and relaunch: app opened on the main menu, Music opened Artists/Albums/Songs/Genres, no prompt. READ_MEDIA_AUDIO granted=true. |
| 4 | **pass** (via BACK) | Launch prompt denied, then Music showed a second prompt. Dismissing it with BACK gave the row "Allow music access to browse your songs. Select to ask again." (flags USER_SET, not FIXED). Tapping "Don't allow" on that second prompt instead gave the Settings row (see 9), so denial at launch plus denial in Music counts as two. I could not reach the "denied once" row by tapping Don't allow in Music after a launch denial. |
| 5 | **pass** | Down, down, up: the single row stayed the same (checked state unchanged; with one row this is weak evidence). MENU returned to the main menu (Rolabox / Music / Podcasts...). |
| 6 | **fail** | Reopening Music without a kill: no prompt (pass). After force-stop and relaunch: the permission prompt appeared immediately on launch, before opening Music. |
| 7 | **pass** | Center on the row showed the system prompt (GrantPermissionsActivity). |
| 8 | **pass** | Tapped Allow: granted=true, Music menu appeared, Songs lists the fixture songs. |
| 9 | **pass** | Launch prompt denied, Music prompt denied: row "Allow music access in Settings. Select to open Settings." Flags USER_SET\|USER_FIXED. |
| 10 | **pass** | force-stop and relaunch: no launch prompt this time; Music still shows the same Settings row. |
| 11 | **pass** | Center: focus moved to com.android.settings (SpaActivity), App info page for Rolabox ("No permissions granted"); no permission prompt. Screenshot s_settings.png. |

## Bugs

1. **Permission prompt shown at launch, before Music is opened** (items 1, 6). Steps: pm clear, launch. Expected: Sign in screen with no prompt; prompt only the first time Music is opened. Actual: the system prompt appears over Sign in at once, and again on every relaunch while permission is not granted and not fixed-denied (seen after force-stop in the "denied once" state). Confidence: high.
2. **Consequence for the denial counting**: the launch denial plus the Music denial reach Android's "don't ask again" after what the user sees as one denial in Music. So the "denied once" row is reachable only by dismissing the Music prompt with BACK. Confidence: medium (depends on bug 1; the path I used was BACK, not Don't allow).

Inconclusive notes: item 5 does not show that the wheel is inert on a list with more than one row (only one row exists). Item 2 and item 8 were checked after a launch grant and a Music grant respectively, not in the exact "not asked yet, grant from Music" flow, because that flow can't be reached while bug 1 exists.

Files in this folder: h.sh (adb helpers), s1.png, s_denied1.png, s_settings.png, s_item7.png.
