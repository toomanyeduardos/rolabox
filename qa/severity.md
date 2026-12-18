# Bug severity

Every bug card has one severity label, so how bad it is shows at a glance on the board. Severity is the impact on
the user. When to fix it is the developer's call, and each level has a default.

| Label | Means | Examples | Default response |
| --- | --- | --- | --- |
| **S1 🔥 Critical** | The app crashes, freezes or loses the user's data, or a core feature can't be used at all | any crash or ANR; the library, settings or podcast progress wiped; nothing plays; the media notification stuck after the app closes | fix now, before other work; blocks a release. Filed at the top of Up Next |
| **S2 ⚠️ Major** | A feature's main path is wrong, with no easy workaround | the wrong song plays; a setting isn't kept; a card's acceptance criterion fails | next up. Filed at the top of Backlog |
| **S3 🔸 Minor** | Wrong behaviour in an edge case, or an easy workaround exists | text cut off at the largest font; the wrong row highlighted after going back | when convenient. Filed in Backlog |
| **S4 💬 Cosmetic** | Polish, with no effect on what works | wording, spacing, a stray animation frame | anytime, or never. Filed in Backlog |

## How it's set

- Pick the highest level whose "Means" fits. When two fit, the higher one wins.
- **A crash or an ANR of the app is always S1.** So is anything that loses what the user saved or played.
- A failed acceptance criterion is at least S2 when it's on the feature's main path, and S3 when it's an edge case.
- A "decide if intended" item gets the severity it would have if it's a bug.
- The QA agent proposes a severity for each bug in its report, with the row above that fits. The developer confirms
  or changes it before the bug is filed, and the skill sets the label. It never proposes below S1 for a crash or ANR.
- A bug filed by hand gets a severity the same way, from this table.
