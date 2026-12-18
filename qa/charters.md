# Charters: the areas to explore

`/rolabox-qa-explore` picks one area per run: the one named, or else the one `explore-log.md` shows explored least
recently (never explored first). A run explores for about 10 minutes, tries what the area suggests and anything it
leads to, and logs what it tried in `explore-log.md`, so the next run on the area tries something else.

The developer adds and changes areas here, in a pull request. The agent can propose one in its report.

| Area | What to try | State changes allowed |
| --- | --- | --- |
| Process death | Android kills the app in the background (Home, then `adb shell am kill com.eduardoflores.rolabox.debug`), then come back: where it opens, what's playing, the queue, the position. During playback, while paused, in Settings, in a podcast | none |
| Rotation and the largest font | The largest font size on every screen: rows cut off, text overlapping, the wheel moved. Rotating the device: does the app stay in portrait, and does anything reset | `font-scale 1.3`, `rotate`, put back at the end |
| Audio focus and calls | Another app takes the audio (`adb shell am start -a android.intent.action.VIEW -d <an audio file>` in another player, an alarm). A call can't be simulated on the emulator without changing its state: say so and check what can be | none |
| Denied permissions | Music, Shuffle Songs and Podcasts with the music permission denied once, denied twice, and dismissed with Back. The notification permission denied. Granting later from Settings through its own screens | none: the prompt only |
| Empty and huge libraries | The `large` set (10,000 short songs by 200 artists), which the skill pushes for this area: scrolling long lists, the first scan, Shuffle Songs. A library with no songs can't be set up yet: report it as not reached | none |
| Bad files | The `broken` set, which the skill pushes for this area: no tags, wrong track numbers, empty and truncated files, a text file named `.mp3`. Playing them, skipping past them | none |
| Airplane mode | Podcasts search, a show's episodes, downloading and playing an episode, covers, with no network and when it comes back | `airplane on`, put back at the end |
| Podcast resume | Play an episode, leave it partway, come back: in the app, after a cold start, after process death. Several episodes, ⏮ and ⏭ (15 s skips during an episode) | none |
