# Trello: where QA results go

Shared by `/rolabox-qa`, `/rolabox-qa-explore` and `/rolabox-qa-criteria`. Use the Trello connector's tools, with
these ids. If one is refused as not found, look it up again (`trelloReadBoard` `list_labels`, or `get` for lists) and
tell the developer this file is out of date.

## Board and lists

| What | Id |
| --- | --- |
| Board "Rolabox" | `ari:cloud:trello::board/workspace/6ab412ee6245e4140be2edfc/6ab4144eacab88d325078373` |
| List "Backlog", where S2 to S4 bugs go | `ari:cloud:trello::list/workspace/6ab412ee6245e4140be2edfc/6ab414528eed7bd1ded9776e` |
| List "Up Next", where S1 bugs go | `ari:cloud:trello::list/workspace/6ab412ee6245e4140be2edfc/6ab41455cc5d5de78d72b372` |
| List "Done", what `sweep` and `next` read | `ari:cloud:trello::list/workspace/6ab412ee6245e4140be2edfc/6ab41462848c6cfda3a816eb` |

## Labels

| Label | When | Id |
| --- | --- | --- |
| ✅ QA verified | every item passed, and no bug was found | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6ab4144eacab88d325078379` |
| ❌ QA failed | an item failed, or a bug was filed from the check | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b21b4194946c1064a29a1db` |
| ❓ QA inconclusive | nothing failed, but an item was inconclusive | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b2561509d2b777544a4be94` |
| 🪳 Bug | on every bug card filed | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6ab4144eacab88d32507837c` |
| S1 🔥 Critical | a bug's severity ([`qa/severity.md`](../../../qa/severity.md)) | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b2566702d3b4bebbcfb5eb7` |
| S2 ⚠️ Major | | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b256671a152c19e07d5580e` |
| S3 🔸 Minor | | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b256671d7dd1f008da19e59` |
| S4 💬 Cosmetic | | `ari:cloud:trello::label/workspace/6ab412ee6245e4140be2edfc/6b256672660707f808baf6b5` |

A card carries one QA label: detach the other two before attaching the new one (detaching a label the card doesn't
have is harmless). If the developer declined every bug of a check whose items all passed, the result is ✅.

## Templates

- **Template: user-facing feature** (https://trello.com/c/xKzCgWZ3): the sections a card needs before it can be
  checked: Acceptance criteria, Should NOT, Setup, Stays manual.
- **Template: bug** (https://trello.com/c/ydQkL1ed): the description every filed bug follows. Read it with
  `trelloReadCard` and fill each section from the report's bug.

## Filing a bug

Only after the developer has said yes to that bug (see the skill). Then:

1. `trelloWriteCard` `create`, where its severity says ([`qa/severity.md`](../../../qa/severity.md)):
   - **S1:** at the top of Up Next.
   - **S2:** at the top of Backlog.
   - **S3 and S4:** at the bottom of Backlog (`pos: "bottom"`), below the S2 bugs.

   The name is the bug's title, and the description is the bug template filled in, with its **Severity** line.
   "Found while checking" links the card checked, or names the charter area explored. "Found by" names the skill, the
   run folder and the build.
2. `attach_label` 🪳 Bug, and the severity's label.
3. The bug's link and severity go in the result comment on the card checked, and in `qa/findings.md`.
4. For an S1, tell the developer at the end of the run, first.

A bug the developer marks "decide if intended" is filed the same way, with **Kind:** decide if intended and its name
starting with "Decide if intended: ".
