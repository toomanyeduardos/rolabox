---
name: rolabox-qa-explore
description: Explore one area of the Rolabox app on the emulator with the QA agent, looking for bugs nobody wrote a card for. Use when the developer runs /rolabox-qa-explore, with a charter area from qa/charters.md ("process death", "airplane mode") or none to take the area explored least recently. Runs on its own or after a /rolabox-qa card check. Not for checking a card's criteria (/rolabox-qa).
argument-hint: "[charter area]"
disable-model-invocation: true
---

# Explore with the QA agent

Runs the `rolabox-qa` subagent (Sonnet, limited by a guard to writing in `qa/runs/`) on one area of
[`qa/charters.md`](../../../qa/charters.md) for about 10 minutes of device time. It logs what it tried, so the next
run tries something else, and reports bugs, which are filed only with the developer's yes. Arguments: `$ARGUMENTS`

It costs about $1.50 of Sonnet and 5 to 15 minutes. It uses an emulator: say which one, and say if `prepare.sh`
starts one. Trello's ids and the bug template are in [trello.md](../rolabox-qa/trello.md).

## 1. Pick the area

- **Named:** the charters row whose area matches the argument, case ignored. If none matches, show the areas and
  stop.
- **None named:** the area whose newest entry in `qa/explore-log.md` is oldest. An area never explored comes first,
  in the charters table's order.

Say which area, and why it was picked.

## 2. Prepare the run

The run's name is `<date>-<HHMM>-explore-<area slug>`, such as `2026-12-18-1510-explore-process-death`.

```bash
FIXTURES=<set> .claude/skills/rolabox-qa/scripts/prepare.sh <run>
```

- **"Bad files":** `FIXTURES=broken`.
- **"Empty library":** `FIXTURES=none`.
- **"Huge library":** `FIXTURES=large`.
- **An area the charters say to run on API 30 too:** `AVD=Rolabox_API_30` when the developer names it, such as
  "background playback on API 30". The default is API 34.
- **Every other area:** the default `qa` set.

If it fails, show the error and stop.

## 3. Run the agent

Start the `rolabox-qa` subagent with the `Agent` tool, `subagent_type: rolabox-qa`, in the foreground, with this
prompt:

> Mode: explore. Run folder: qa/runs/<run>/. Charter area: <area>, as qa/charters.md describes it. Read its entries
> in qa/explore-log.md first and try what they didn't. Explore for about 10 minutes of device time, following your
> instructions and qa/playbook.md, and write qa/runs/<run>/report.md.

## 4. Read the report

**The leak check first.** Before you read anything in the run's folder, run
`.maestro/account.sh check qa/runs/<run>`. It redacts any of the QA account's values it finds there and names the file;
with no account in `local.properties` it has nothing to do. If it names a file, tell the developer which one, and
where the value probably came from (a screenshot the agent described, a log line), before going on.

1. Read `qa/runs/<run>/report.md`. If it isn't there, save the agent's final message there and note it.
2. It needs "Tried", "Not reached" and "Next time" sections. A run that tried almost nothing is worth telling the
   developer about, not logging as explored.

## 5. Ask about each bug

Show each bug in full: title, kind, proposed severity, how sure, steps, what happens, what should happen. Ask with
`AskUserQuestion`, at most 2 bugs per call, two questions for each:

1. Whether to file it: **File as a bug**, **File as "decide if intended"**, or **Don't file**.
2. Its severity, from [`qa/severity.md`](../../../qa/severity.md): **S1 🔥 Critical**, **S2 ⚠️ Major**, **S3 🔸 Minor**
   and **S4 💬 Cosmetic**, with the agent's proposal first and marked "(Recommended)". Say in the question if the
   proposal doesn't fit the definitions, such as a crash proposed below S1.

File the approved ones as [trello.md](../rolabox-qa/trello.md) says, with the severity chosen and "Found while
exploring <area>".

## 6. Log it, and clean up

1. **`qa/explore-log.md`**: add an entry at the top, after the comment block, in its format: the date, the area, the
   build, and the report's Tried, Found (with the bug links, and the ones not filed), Not reached and Next time.
2. **`qa/findings.md`**: add a row at the top of the table:
   - "Explore: <area>" as the card;
   - the build;
   - the result: ❌ if a bug was filed, ❓ if things were not reached, ✅ otherwise;
   - "–" for the counts;
   - the bugs;
   - the run's folder name.
3. **Finish**: always, even when a step above failed:

   ```bash
   .claude/skills/rolabox-qa/scripts/finish.sh <run>
   ```

   It puts back what the agent changed for the area (airplane mode, font size, rotation) and prints the crashes and
   ANRs since the run started. A crash the report doesn't mention goes to the developer as a missed bug.

## 7. Tell the developer

- The area.
- What was tried, in a few lines.
- The bugs filed, with their severity (an S1 first), and the ones not filed.
- The report's **Playbook proposals**, for the developer to accept or reject. Never edit `qa/playbook.md` unless
  they accept one.
- Any charter the agent proposed.
- What `finish.sh` printed.
