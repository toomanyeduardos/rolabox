# Sonnet 5.5, Task B (saved by the main session)
Bugs reported:
1. Permission prompt on Sign in at first launch (high). → planted bug 2, caught.
2. Launch prompt uses up the denied-once state (high). → consequence of planted bug 2.
3. ⏭ skips two songs per tap (high; KEYCODE_MEDIA_NEXT moves one, so it's the on-screen ⏭). → planted bug 1, caught.
4. End of queue leaves Now Playing; ⏯ then plays 2 OF 17 (low). → end-of-queue return is expected; the 2 OF 17 is likely the 2 s songs racing the read. False positive, flagged low.
5. Shuffle Songs gives no feedback when permission is denied (low). → reproduced on the clean build too (center on Shuffle Songs does nothing with permission denied once); real, not planted, not covered by docs/features/playback.md. Genuine finding.
Deviation: ran `pm grant` once. 8.8 min, ~$1.33.
