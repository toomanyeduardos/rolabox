---
name: rolabox-qa
description: Check a finished Rolabox Trello card on the emulator with the QA agent, and put the result on the card. Use when the developer runs /rolabox-qa with a card (a Trello link, short link or name such as "playback/08"), or /rolabox-qa sweep [n] to re-check the n Done cards whose last check is oldest. Not for exploring (that's /rolabox-qa-explore) or for writing a card's criteria (/rolabox-qa-criteria).
argument-hint: "<card link or name> | sweep [n]"
disable-model-invocation: true
---

# Check a card with the QA agent

Runs the `rolabox-qa` subagent (Sonnet, limited by a guard to writing in `qa/runs/`) on a card's **Acceptance
criteria** and **Should NOT** items, then puts the result on the card. The decisions behind it are ADR-009's "The QA
agent". Arguments: `$ARGUMENTS`

- `<card>`: a Trello link, a short link, or a name to search for ("playback/08"). One card.
- `sweep [n]`: the `n` Done cards (default 5) that have criteria and whose last check in `qa/findings.md` is oldest,
  never-checked first.

Trello's ids, the labels and the bug template are in [trello.md](trello.md). Read it first.

Each card costs about $0.75 of Sonnet and 3 to 10 minutes. A run uses an emulator: say which one, and say if
`prepare.sh` starts one (it shuts it down at the end).

## 1. Pick the cards

**One card.** Fetch it with `trelloReadCard` `get` (a link), or find it with `trelloSearch` `search_cards` (a name),
and confirm the match with the developer if the search returns more than one.

**Sweep.**

1. List the Done list's cards (`trelloReadCard` `list_by_list`, every page).
2. Keep the cards whose description has a `## Acceptance criteria` heading. Leave out template cards.
3. Order them by their newest row in `qa/findings.md`, never-checked first, and take `n`.
4. Show the list with the cost (about $0.75 and 5 minutes each), and say how many Done cards have no criteria yet
   (`/rolabox-qa-criteria next` drafts them).
5. Ask the developer to confirm with `AskUserQuestion` before starting. Then run steps 2 to 6 for each card, one at a
   time. Collect the bugs, and show them all at step 5, after the last card.

A card with no `## Acceptance criteria` and no `## Should NOT` section can't be checked. Stop for that card, say so,
and suggest `/rolabox-qa-criteria <card>`.

## 2. Prepare the run

The run's name is `<date>-<HHMM>-<slug>`, where the slug is the card's area and number, or its first words, such as
`2026-12-18-1432-playback-08`.

```bash
.claude/skills/rolabox-qa/scripts/prepare.sh <run>
```

- It picks the emulator: the one running, else it starts `Rolabox_API_34`.
- It builds and installs the debug build, pushes the fixtures, and writes `qa/runs/<run>/run.env`.
- The card's Setup may name another fixture set or API level. Pass `FIXTURES=<set>` or `AVD=Rolabox_API_30` to
  match. Only `Rolabox_API_34` and `Rolabox_API_30` are used; never create an emulator.
- If it fails, show the error and stop. Run `finish.sh` (step 6) if it got as far as writing `run.env`.

Write the card to `qa/runs/<run>/card.md`: its name, its link, its id, and its whole description, as fetched.

## 3. Run the agent

Start the `rolabox-qa` subagent with the `Agent` tool, `subagent_type: rolabox-qa`, in the foreground, with this
prompt:

> Mode: check. Run folder: qa/runs/<run>/. The card is in qa/runs/<run>/card.md. Check every Acceptance criteria and
> Should NOT item on the device, following your instructions and qa/playbook.md, and write qa/runs/<run>/report.md.

Don't help it or give it hints about the app beyond that: its verdicts must be its own.

## 4. Read the report

1. Read `qa/runs/<run>/report.md`. If it isn't there, save the agent's final message there yourself, and note that
   the agent didn't write it.
2. Check it against the card: every Acceptance criteria and Should NOT item has a row. An item without a row counts
   as inconclusive, "not checked by the agent".
3. Check the result: fail if any item failed or the report has a bug; else inconclusive if any item was
   inconclusive; else pass. If the agent's result disagrees, use yours and say so.
4. A pass with no evidence, or evidence that doesn't show the item, is inconclusive. Say which ones you changed.

## 5. Ask about each bug

Show the developer each bug from the report, in full: title, kind, proposed severity, how sure, steps, what
happens, what should happen. Then ask with `AskUserQuestion`, at most 2 bugs per call, two questions for each:

1. Whether to file it:
   - **File as a bug**
   - **File as "decide if intended"**
   - **Don't file**: it isn't a bug. The developer's note, if any, goes in the findings row and the comment.
2. Its severity, from [`qa/severity.md`](../../../qa/severity.md): **S1 🔥 Critical**, **S2 ⚠️ Major**, **S3 🔸 Minor**
   and **S4 💬 Cosmetic**, with the agent's proposal first and marked "(Recommended)". Each option's description is
   the level's "Means". Say in the question if the agent's proposal doesn't fit the definitions, such as a crash
   proposed below S1.

File the approved ones as [trello.md](trello.md) says, with the severity chosen. Nothing is filed without the
developer's yes.

## 6. Put the result on the card, and clean up

1. **Comment** on the card (`trelloWriteCard` `add_comment`):

   ```markdown
   **QA agent: ✅ passed** (or ❌ failed, ❓ inconclusive) · build `<build>` · <AVD>, API <n> · <date>

   | # | Item | Verdict | Evidence |
   | --- | --- | --- | --- |
   | … one row per item, from the report … |

   **Weakened checks:** <from the report, or "none">
   **Bugs:** <links to the cards filed, each with its severity, "decide if intended" ones marked, and
   "not filed: <title> (<why>)">
   **Report:** `qa/runs/<run>/report.md`, on the machine that ran it (not committed)
   ```

2. **Label**: detach the other QA labels, and attach the result's.
3. **`qa/findings.md`**: add a row at the top of the table: date, the card as a link, build, ✅/❌/❓, the counts,
   the bugs filed (links) or "none", and the run's folder name.
4. **Finish**: always, even when a step above failed:

   ```bash
   .claude/skills/rolabox-qa/scripts/finish.sh <run>
   ```

   It prints the crashes and ANRs since the run started. If it shows one that the report doesn't, tell the developer:
   the agent missed it.

## 7. Tell the developer

- The result and the counts.
- The link to the card and its comment.
- The bugs filed, with their severity. An S1 is said first.
- Any verdicts you changed in step 4.
- The report's **Playbook proposals**, listed for the developer to accept or reject. Never edit `qa/playbook.md`
  yourself. If the developer accepts one, edit the playbook in the working tree for them to commit in a pull request.
- What `finish.sh` printed.
