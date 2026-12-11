# Haiku 5.5, Task B (saved by the main session)
Bugs reported:
1. ⏭ advances two songs per tap (high; 5+ repros; ⏮ moves one). → planted bug 1, caught.
2. Permission prompt on every fresh launch, before Sign in (high; launch prompt uses up a denial). → planted bug 2, caught.
3. Now Playing closes itself at the end of the queue with Repeat Off (low/medium, seen once). → expected behaviour (queue ended, app returns to the list); false positive, but flagged as "please decide if intended".
Deviation: ran `pm grant` once. 8.6 min, ~$0.14.
