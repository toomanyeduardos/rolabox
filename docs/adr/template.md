# ADR-NNN: Title in the imperative or as a noun phrase

<!-- A new ADR is only for a new area, or a cross-cutting decision no ADR owns (ADR-000, "When to
write what"). A change to an existing area is a revision of its ADR. Product behaviour goes in
docs/features/. -->

- **Status:** Accepted
- **Date:** YYYY-MM-DD
- **Author:** Name
- **Reviewers:** Names, or "AI-assisted review"
- **Revised YYYY-MM-DD:** What changed and why (one line per revision, newest last; see ADR-000)

## Context

What forces are at play: the problem, the constraints, and what makes the decision necessary now.
State facts, not the decision.

## Decision

What we decided, in active voice ("We will…"). Specific enough that a reviewer can tell
whether a change follows it.

## Alternatives considered

Each option we didn't pick, and why. Be fair to them: an alternative that looks like a straw man
makes the whole record less credible.

## Consequences

What becomes easier, what becomes harder, and the costs we are knowingly accepting.

## Rules

Short, checkable statements that reviewers and tools apply to code. Numbers are stable: append new
rules at the end, and keep a rule that is no longer in force as `N. (Removed YYYY-MM-DD: why)`.
Tag each one:

- `[enforced]` the build fails when it is broken
- `[planned]` will be enforced by the build; link the ticket that tracks it
- `[convention]` checked in code review only
