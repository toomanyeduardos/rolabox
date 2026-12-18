---
name: rolabox-qa-criteria
description: Draft the checkable sections (Acceptance criteria, Should NOT, Setup, Stays manual) for Rolabox Trello cards that don't have them, so /rolabox-qa can check them. Use when the developer runs /rolabox-qa-criteria with a card, or with next [n] for the n most recent Done user-facing cards without criteria. Needs no device. Nothing is written to Trello without the developer's yes on each card.
argument-hint: "<card link or name> | next [n]"
disable-model-invocation: true
---

# Draft a card's checkable criteria

`/rolabox-qa` checks only a card's **Acceptance criteria** and **Should NOT** sections (ADR-009 rule 18), which only
cards written to the "Template: user-facing feature" card have. This drafts those sections, with **Setup** and
**Stays manual**, for older cards, from what the card and the code say. The developer approves each draft before it
goes on the card. Arguments: `$ARGUMENTS`

It needs no device, and costs only this session's reading. Trello's ids are in
[trello.md](../rolabox-qa/trello.md).

## 1. Pick the cards

- **A card:** a link, a short link, or a name to search for. If it already has an `## Acceptance criteria` section
  in the template's form, say so and stop, unless the developer asked to redo it.
- **`next [n]`** (default 3): the Done list's cards with no `## Acceptance criteria` heading, most recently active
  first. Take only cards that change what a user sees or does. Skip ADRs, spikes, research, refactors, build and CI
  changes, release and store work, and templates, and list what was skipped and why.

## 2. Read what the card promised, and what the app does

For each card:

- The card's whole description, and its comments. Its Scope, Requirements, Testing, and any old criteria are the
  starting point. The criteria describe what the card promised, not what the code happens to do.
- The template card, "Template: user-facing feature" (https://trello.com/c/xKzCgWZ3). Follow its sections and their
  instructions.
- The area's living doc in `docs/features/`, and the ADRs the card names.
- The code it changed, for the **exact text** the screen shows: string resources, and the text in the screen's
  Kotlin. A criterion quotes the screen's text word for word.
- Its flows in `.maestro/` and its row in `qa/coverage.md`, if any.

## 3. Draft the sections

In the template's form, ready to append to the card:

- **Acceptance criteria:**
  - One item per thing a user can see on the device, each checkable on its own: "Given …, doing … shows …".
  - Each item says how to reach its state with the wheel, as a user would. None needs `pm grant` or a settings
    change, unless the card is about that setting.
- **Should NOT:** what must not happen, also checkable: a crash, a prompt at the wrong time, stale state, a wrong
  screen.
- **Setup:** fixtures, account, API level, starting state.
- **Stays manual:** what the emulator can't show (real audio, Bluetooth, a phone call, a real account), each with
  why. Or "None."

Write each card's draft to `qa/runs/criteria-<date>/<card slug>.md`, so it survives a long review.

If something the card promised can't be found in the code, it may not have been built. Say so in the draft, as a
question for the developer, rather than writing a criterion it would fail.

## 4. Review with the developer

Show each draft in full, and ask with `AskUserQuestion`, at most 4 cards per call, one question each:

- **Add to the card**
- **Skip this card**

The developer can also answer with changes, which you make and show again. Nothing goes to Trello before a yes.

## 5. Write the approved ones

For each approved card:

1. Fetch the card again, so nothing written since the draft is lost.
2. Append the sections to the end of its description, after a blank line (`trelloWriteCard` `update`, `desc` = the
   current description + the sections). Change nothing else in it.
3. If the card already has a heading named "Acceptance criteria" in another form, rename that one to "Original
   criteria", the way agenticQA/04 did, and say so in the review.

## 6. Tell the developer

- The cards updated, as links.
- The ones skipped, and why.
- The questions raised (promised but not found).
- That they can now be checked with `/rolabox-qa <card>`, or with `/rolabox-qa sweep`, which picks up any card with
  criteria.
