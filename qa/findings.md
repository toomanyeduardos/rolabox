# Findings: past QA agent results

One row per card check or exploration, newest first. The skill adds the row after each run, from the report.
`/rolabox-qa sweep` reads it to pick the cards whose last check is oldest. The full report stays in
`qa/runs/<run>/report.md` on the machine that ran it, which isn't committed (ADR-009 rule 14). The Trello card holds
the result too.

Result is ✅ (every item passed), ❌ (an item failed) or ❓ (no failure, but an item was inconclusive). Bugs are the
cards filed, or "proposed" when the developer chose not to file them.

| Date | Card or charter | Build | Result | Pass / fail / inconclusive | Bugs | Run |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-12-24 | [#202 Unfollowed podcast comes back after app restart](https://trello.com/c/o3Ht7iZD) | 82abb6bc + the fix, uncommitted | ❓ | 3 / 0 / 2 (4 weakened; 1 changed to inconclusive) | none | 2026-12-24-1608-bug-202-unfollow |
| 2026-12-23 | [#202 Unfollowed podcast comes back after app restart](https://trello.com/c/o3Ht7iZD) | 82abb6bc | ❌ | 0 / 3 / 2 (2 weakened; 1 changed to inconclusive) | the card itself (S2); [Back on the music permission prompt sends the user to Settings](https://trello.com/c/DcY93DOw) (S3) | 2026-12-23-1945-bug-202-unfollow |
| 2026-12-18 | [playback/05 Resume where you left off](https://trello.com/c/0WoN6cgW) | c0513b49 | ❓ | 6 / 0 / 2 (3 weakened; 1 changed to inconclusive) | none | 2026-12-18-1331-playback-05 |
| 2026-12-18 | Explore: Process death | e9863ba4 | ❌ | – | [Now Playing drops to the main menu after a death](https://trello.com/c/pPEbYw3B) (S3); 1 not filed (a tool artifact) | 2026-12-18-1740-explore-process-death |
| 2026-12-18 | [playback/08 Shuffle, repeat and Shuffle Songs](https://trello.com/c/gLPkD72P) | e9863ba4 | ❓ | 9 / 0 / 1 (2 weakened) | none | 2026-12-18-1715-playback-08 |
