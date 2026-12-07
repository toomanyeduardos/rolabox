# ADR-000: Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-09-24
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** The 51 ADRs written up to 1.0.3 were consolidated into one ADR per area,
  and ADRs became living documents: a changed decision revises its area's ADR in place instead of
  adding a superseding one. Product behaviour moved to `docs/features/`. Supersession chains (one
  ADR was partly superseded by five later ones) had made the current rules hard to find, and nearly
  every ticket was adding an ADR. Rules 1 and 2 changed, and rules 6 to 9 were added.

## Context

Rolabox is built by one developer, and part of its purpose is to show how architectural decisions
are made, not just what the code looks like. Without a written record, the reasoning behind a
decision lives only in a PR description or in someone's head. Future contributors (human or AI)
then either follow a rule without knowing why, or break it without knowing it existed.

The first version of this ADR kept accepted ADRs immutable after 1.0: a changed decision needed a
new ADR that superseded part of an old one. By December 2026 that had produced 51 ADRs, 13 of them
partly superseded, some by as many as five later ADRs. Finding the rule in force meant reading a
chain. Many of the ADRs also recorded product behaviour, such as how far ⏭ skips during an episode,
which isn't architecture and changes with the product.

## Decision

We will record architectural decisions as Architecture Decision Records (ADRs) in `docs/adr/`,
following Michael Nygard's lightweight format with two additions borrowed from MADR (Markdown
Architectural Decision Records): an explicit **Alternatives considered** section, and a **Rules**
section of checkable statements.

**One ADR per area.** Each ADR covers one area of the architecture (modules and layers, data flow,
the account and sync, the UI, the device, playback, podcasts, releases) and holds every rule in
force for it. The set is small on purpose. ADR-000 caps it at 12 (rule 7).

**ADRs are living documents.** When a decision changes, its area's ADR is revised in place, in the
PR that makes the change. Each revision adds a dated **Revised** line to the header saying what
changed and why, and the PR review is the discussion. Git history keeps every earlier version, so
the reasoning that was replaced is never lost, but the file always reads as the current decision.
Nothing is "superseded" any more.

**Rule numbers are stable.** Code, checks and tests cite rules as `ADR-NNN rule N`. A rule keeps its
number for good: a new rule is appended at the end, and a rule that is no longer in force stays in
the list as `N. (Removed YYYY-MM-DD: why)`. Rules are never renumbered.

**When to write what.** Most tickets need no ADR change at all. Decide in this order:

1. **The code explains it, or it is inside one module.** Write nothing beyond the code and its
   comments.
2. **It is product behaviour**: what the user sees and how a feature acts (how far a skip goes,
   how long a cache lives, the order of a list). Edit the area's doc in
   [`docs/features/`](../features/). Feature docs are plain living docs, edited freely, with no
   status or rules.
3. **It changes or adds an architectural rule in an existing area**: something hard to reverse,
   that crosses modules, or that would make a reviewer ask "why is it done this way?". Revise that
   area's ADR.
4. **It is a new area, or a cross-cutting decision no area owns.** Only then write a new ADR, from
   [`template.md`](template.md).

**Format.** Files are named `NNN-kebab-case-title.md` with a three-digit number. Every ADR is listed
in the [index](README.md) with its status. Numbers of ADRs that were consolidated are listed in the
index's "Former ADRs" table, which says where each one's rules went.

**Authorship.** Each ADR names its **Author** and its **Reviewers**. Rolabox is a solo project,
so decisions are reviewed with an AI assistant and recorded as "AI-assisted review".

**Proposal and review.** A new ADR, or a revision, is proposed in a pull request, and merging it
accepts it, so there is no separate "Proposed" status. The founding set (ADR-000 to ADR-007) and
the consolidation of December 2026 were each reviewed and merged in one PR, because the decisions
depend on each other.

**Statuses.**

| Status | Meaning |
| --- | --- |
| Accepted | In force. |
| Deprecated | No longer relevant, with nothing replacing it. Kept only while code still cites it. |

**Third-party rules come first.** Some elements aren't Rolabox's to design: a third party publishes
rules for them that an app must follow to use them, such as Google's branding guidelines for the
Sign in with Google button. Where those rules and an ADR's rules can't both be followed, the third
party's rules take precedence, for that element only. The element still follows every ADR as far as
the third party's rules allow, and each place where it can't carries a comment that names this rule
and the ADR rule it sets aside, so every exception is visible in review. Where an ADR's rule is
`[enforced]`, the exception is a `@Suppress` with that comment, not a change to the check. This is
about rules a third party imposes, not about a library's defaults or conventions.

**Target state.** An ADR may describe a state the code doesn't match yet. When it does, it says so
and tags the affected rules `[planned]` with the ticket that will close the gap.

## Alternatives considered

- **No written record; rely on PR descriptions and commit messages.** Free to produce, but the
  reasoning is scattered, hard to find, and never marked as replaced when a decision changes.
- **A single living architecture document.** Easy to read as a snapshot, but one file for every
  area grows past what anyone reads, and a revision to one area shows up as a change to all of it.
  One living ADR per area keeps the snapshot and the per-area history.
- **Immutable ADRs, superseded by new ones (classic Nygard, and this ADR until December 2026).**
  Keeps each decision's text exactly as accepted, but the current rule for an area ends up spread
  over a chain of ADRs, and the count grows with every change. Git history already keeps the old
  text, which was the main thing immutability bought.
- **Plain Nygard format (Context, Decision, Status, Consequences) only.** Shorter, but without a
  place for rejected alternatives, and without rules concrete enough to review code against.
- **Full MADR.** More structured (decision drivers, pros and cons for every option), but heavier
  than a project this size needs.

## Consequences

- Reviewers can read the reasoning behind the structure before reading the code, one file per
  area, with no chain to follow.
- A revision's history is in Git, not in the folder. Reading why a rule used to be different needs
  `git log -p` on the ADR.
- Writing or revising an ADR slows down big decisions a little. That's intended. Product changes
  don't pay that cost: they edit a feature doc.
- The Rules sections give code review, and the tooling that helps write code, one place to check
  against. `checkAdrs` keeps the index, the cap and every `ADR-NNN rule N` citation honest.
- ADRs can still go stale if the code drifts from them without anyone revising them. The
  `[enforced]` tag exists to keep that set small and shrinking.

## Rules

1. `[convention]` A change that contradicts an accepted ADR revises that ADR in the same pull
   request (rule 2).
2. `[convention]` An ADR is revised in place, and each revision adds a dated **Revised** line saying
   what changed and why. A rule keeps its number: new rules are appended, and a rule no longer in
   force stays as `N. (Removed YYYY-MM-DD: why)`.
3. `[enforced]` Every ADR is listed in [`docs/adr/README.md`](README.md) with its current status.
4. `[convention]` Each new ADR or revision is proposed in a pull request.
5. `[convention]` A third party's rules for its own element, such as branding guidelines, take
   precedence over the rules of any ADR, for that element only. The element follows the ADRs as far
   as those rules allow, and each exception carries a comment (a `@Suppress` where the rule is
   enforced) that names this rule and the ADR rule it sets aside.
6. `[convention]` A new ADR is written only for a new area or a cross-cutting decision that no
   existing ADR owns. Product behaviour goes in `docs/features/`, not in an ADR.
7. `[enforced]` There are at most 12 ADRs in `docs/adr/`. Raising the cap is a revision of this ADR.
8. `[enforced]` Every `ADR-NNN rule N` cited in the repository names an ADR that exists and a rule
   in it that isn't removed.
9. `[convention]` Code cites an ADR rule only where it enforces it or makes an exception to it: a
   check's message, a test of that check, or a `@Suppress` comment. Explanatory comments say why in
   their own words.

**Conformance.** Rules 3, 7 and 8 are `checkAdrs`, which `check` runs (`AdrRules.kt` in
`build-logic`, with `AdrRulesTest`). It reads the README's index up to its Former ADRs table, and
every text file of the repository for citations. Rules 1, 2, 4, 6 and 9 are for review, which
`/adr-enforcer` helps with.
