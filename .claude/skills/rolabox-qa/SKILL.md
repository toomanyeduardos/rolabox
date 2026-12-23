---
name: rolabox-qa
description: Check a finished Rolabox Trello card on the emulator with the QA agent, put the result on the card, and save the checks worth keeping as Maestro flows that pass the 10-run gate. Use when the developer runs /rolabox-qa with a card (a Trello link, short link or name such as "playback/08"), or /rolabox-qa sweep [n] to re-check the n Done cards whose last check is oldest. Not for exploring (that's /rolabox-qa-explore) or for writing a card's criteria (/rolabox-qa-criteria).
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

After the check, it offers to turn the items that passed into saved Maestro flows (step 7): a second subagent,
`rolabox-qa-flows`, drafts them, and only a flow that passes the 10-run gate is copied into `.maestro/`.

Each card costs about $1.20 of Sonnet, from $0.65 to $2.05, and 3 to 18 minutes (agenticQA/08's six checks, at list
prices, 2026-12-19). Each flow written costs about $0.65 more (the spike's measure), about 10 minutes of writing, and
12 to 35 minutes of gate: on playback/05 (2026-12-18), the writer took 44 minutes for 4 flows, and their gates 12 to
33 minutes each. A run uses an emulator: say which one, and say if
`prepare.sh` starts one (it shuts it down at the end).

## 1. Pick the cards

**One card.** Fetch it with `trelloReadCard` `get` (a link), or find it with `trelloSearch` `search_cards` (a name),
and confirm the match with the developer if the search returns more than one.

**Sweep.**

1. List the Done list's cards (`trelloReadCard` `list_by_list`, every page).
2. Keep the cards whose description has a `## Acceptance criteria` heading. Leave out template cards.
3. Order them by their newest row in `qa/findings.md`, never-checked first, and take `n`.
4. Show the list with the cost (about $1.20 and 10 minutes each), and say how many Done cards have no criteria yet
   (`/rolabox-qa-criteria next` drafts them).
5. Ask the developer to confirm with `AskUserQuestion` before starting. Then run steps 2 to 6, and 8, for each card,
   one at a time. Collect the bugs, and show them all at step 5, after the last card. Collect the flow candidates too:
   step 7 runs once, after the last card, as it says.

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
- The card's Setup may name another fixture set or API level. Pass `FIXTURES=<set>` (`none` for an empty
  library) or `AVD=Rolabox_API_30` to
  match. Only `Rolabox_API_34` and `Rolabox_API_30` are used; never create an emulator.
- It makes `qa/runs/<run>/flows/`, for step 7, with `common` in it linking to `.maestro/common/`.
- If it fails, show the error and stop. Run `finish.sh` (step 8) if it got as far as writing `run.env`.

Write the card to `qa/runs/<run>/card.md`: its name, its link, its id, and its whole description, as fetched.

## 3. Run the agent

Start the `rolabox-qa` subagent with the `Agent` tool, `subagent_type: rolabox-qa`, in the foreground, with this
prompt:

> Mode: check. Run folder: qa/runs/<run>/. The card is in qa/runs/<run>/card.md. Check every Acceptance criteria and
> Should NOT item on the device, following your instructions and qa/playbook.md, and write qa/runs/<run>/report.md.

Don't help it or give it hints about the app beyond that: its verdicts must be its own.

## 4. Read the report

**The leak check first.** Before you read anything in the run's folder, run
`.maestro/account.sh check qa/runs/<run>`. It redacts any of the QA account's values it finds there and names the file;
with no account in `local.properties` it has nothing to do. If it names a file, tell the developer which one, and
where the value probably came from (a screenshot the agent described, a log line), before going on.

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

## 6. Put the result on the card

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
## 7. Save the checks worth keeping as flows

A check the agent repeats costs AI each time, and a saved flow runs in CI for free. This step turns items that passed
into Maestro flows, following `.maestro/README.md`. Run it while the run's device is still up, before step 8. In a
sweep, run it once after the last card's step 6, on a new run: `prepare.sh <date>-<HHMM>-flows`, then `finish.sh` for
that run at the end of this step. Its `flows/` folder holds every card's flows, and each card's own run folder still
holds its card and report.

### 7.1 Pick the items

1. **Candidates** are the items that:
   - passed in this check, and weren't marked `manual`. A weakened pass is a candidate, but say how it was weakened;
   - aren't already checked by a flow. Read the card's row in `qa/coverage.md`, and the first comment of each flow
     it names, which says the items that flow checks;
   - belong to a Maestro flow: a user's path through the real app and Android, not logic or looks (ADR-009, "Which
     kind of test owns what"). Leave out an item that only a unit or screenshot test can check well, and say so.
2. If there are none, say why in a line, and go to step 8.
3. Ask with `AskUserQuestion`, `multiSelect: true`, at most 4 items per question, which items to write a flow for.
   Each option is an item's number and words. Its description says why it's worth a flow, and that it costs about
   $0.65, about 10 minutes of writing and 12 to 35 minutes of gate. Add a "None" option. In a sweep, label each item with its card.

### 7.2 Write them

Start the `rolabox-qa-flows` subagent with the `Agent` tool, `subagent_type: rolabox-qa-flows`, in the foreground,
once per card, with this prompt:

> Attempt 1. Card: qa/runs/<run>/card.md. Check report: qa/runs/<run>/report.md. Device: qa/runs/<flows run>/run.env.
> Write your flows in qa/runs/<flows run>/flows/ and your report at qa/runs/<flows run>/flows-report-<slug>-1.md.
> Items: <for each: section #n: the item's words>.

`<flows run>` is the card's own run, or the sweep's flows run. `<slug>` is the run's, such as `playback-08`. As in
step 3, give it no hints beyond that.

### 7.3 Check the drafts

Run the leak check on the flows run's folder first, as in step 4: `.maestro/account.sh check qa/runs/<flows run>`.
Then read the writer's report. If it isn't there, save its final message there yourself, and note that it didn't write
it. Then, for each flow in its "Flows" section:

1. The file is in `flows/`, and its name isn't taken in `.maestro/`.
2. Its first comment names the card and the item, and what it doesn't check. It has
   `appId: ${MAESTRO_APP_ID || 'com.eduardoflores.rolabox.debug'}` and no `smoke` or `release` tag.
3. Its assertions check what the item says. Read the flow against the item: an assertion on a pattern where the item
   names exact text, or on a state that comes with the item's state rather than the state itself, is a weakened
   check. Add it to the flow's "Checks only in part" if the writer didn't.
4. **It can fail.** `diff` the flow and its `_mutant-<flow>.yaml`: only the main assertion may differ. Run the mutant
   once yourself, `maestro --device <ANDROID_SERIAL from run.env> test <mutant>`. It must fail, at that assertion.
   A flow whose mutant is missing, changes more, or passes, goes back to the writer as a failed gate (7.5), with what
   you found.

### 7.4 The gate

For each draft that passed 7.3, run the 10-run gate, apart from the writer's own tries:

```bash
ANDROID_SERIAL=<from run.env> .maestro/gate.sh --out qa/runs/<flows run>/gate/<flow>-<attempt> qa/runs/<flows run>/flows/<flow>.yaml
```

- Run it with `run_in_background`: a flow that plays a song takes 12 to 17 minutes, and up to 35 in an emulator's slow spell, past a command's
  time limit.
  Wait for it to finish, and don't poll it. Gate one flow at a time: they share the device.
- A flow tagged `account` (it starts with `common/start-signed-in.yaml`) is gated through `.maestro/account.sh gate`,
  with the same arguments: `gate.sh` refuses it on its own. Saving it (7.6) never adds `smoke`: it stays tagged
  `account` only, and runs only on the developer's machine, never in CI.
- A flow tagged `permission` passes the gate on API 30 too: `AVD=Rolabox_API_30 prepare.sh <flows run>-api30`, the
  gate with that run's `ANDROID_SERIAL`, then `finish.sh <flows run>-api30`. Say that it starts a second emulator.
- The last line says `gate: passed 10 of 10 …` or `gate: failed at run <n> …`. Keep the line for the report.

### 7.5 A flow that fails the gate

It isn't saved. It goes back to the writer, with the failing run:

1. **Attempt 2.** Start the writer again, with the attempt 1 prompt, changed to say "Attempt 2", to write its report
   at `flows-report-<slug>-2.md`, and with only the failed flows as items, plus: "The gate failed <flow> at run <n>.
   The failing run's log, Maestro output and logcat are in qa/runs/<flows run>/gate/<flow>-1/run-<n>/. Fix the flow
   where it is." Then 7.3 and 7.4 again.
2. **After two failed attempts**, show the developer both gate lines and what the writer changed, and ask with
   `AskUserQuestion`:
   - **Try with Opus** (about $2.50): the same prompt as "Attempt 3", with the `Agent` tool's `model: opus`. Then
     7.3 and 7.4. If it fails the gate again, it goes to the developer.
   - **Leave it to me**: the draft, the reports and the failing runs stay in the run's folder.
   - **Drop it.**

A flow that passes the writer's tries but fails the gate has been caught: say so in step 9, with its gate line.

### 7.6 Save the flows that passed

For each flow that passed the gate, show the developer its whole text, its gate line, its "Checks only in part" and
the writer's proposed suite with the reason. Then ask with `AskUserQuestion`, at most 4 flows per call:

- **Save, nightly**: the default. A new flow runs nightly (ADR-009, "How the suite grows").
- **Save, smoke**: for the main path of a user-facing feature. Mark it "(Recommended)" only if the writer proposed
  smoke. It runs on every pull request, so say that the smoke suite then takes about a flow's time longer.
- **Don't save**: the draft stays in the run's folder.

For each one saved:

1. Copy it unchanged: `cp qa/runs/<flows run>/flows/<flow>.yaml .maestro/`. For smoke, add `smoke` to its `tags`
   (make the list if there isn't one). Never copy a `_mutant-` file.
2. **`qa/coverage.md`**: add the flow to the card's row, with a few words in brackets saying what it checks when it
   checks only part of the card, and set the Tier (smoke if any of the card's flows is smoke). A card with no row
   gets one, in the table's order.
3. **The card's `## Flows` section**: fetch the card again, then update its description (`trelloWriteCard`) with a
   line for the flow, in this form, keeping the rest of the description as it is. A card with no such section gets
   one at the end, with the line for `qa/coverage.md`:

   ```markdown
   ## Flows

   - [`<flow>.yaml`](https://github.com/toomanyeduardos/rolabox/blob/main/.maestro/<flow>.yaml) (nightly): <what it checks, in a few words>. All cards and their flows: [`qa/coverage.md`](https://github.com/toomanyeduardos/rolabox/blob/main/qa/coverage.md).
   ```

   The link works once the pull request is merged.

Nothing is committed. The developer reviews every flow in the pull request; its `Flows (smoke)` job runs the flows it
adds.

## 8. Finish

Always, even when a step above failed:

```bash
.claude/skills/rolabox-qa/scripts/finish.sh <run>
```

It prints the crashes and ANRs since the run started. If it shows one that the report doesn't, tell the developer:
the agent missed it.

## 9. Tell the developer

- The result and the counts.
- The link to the card and its comment.
- The bugs filed, with their severity. An S1 is said first.
- Any verdicts you changed in step 4.
- The flows: each one saved, with its gate line, its suite, and what it checks only in part. Each one the gate caught,
  with its gate line and what happened next. The items not written, and why. Any check of yours in 7.3 that sent a
  flow back.
- The writer's **Shared steps proposed**, for the developer to accept or reject. A change to `.maestro/common/` runs
  every flow in the pull request.
- The **Playbook proposals** of both reports, listed for the developer to accept or reject. Never edit
  `qa/playbook.md` yourself. If the developer accepts one, edit the playbook in the working tree for them to commit in
  a pull request.
- What `finish.sh` printed.
