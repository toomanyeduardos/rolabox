# Rolabox

## Architecture decisions

The architecture is defined by the ADRs in `docs/adr/`. They are the single source of truth; this
file only points to them.

@docs/adr/README.md

- Before adding a module, adding a dependency between modules, putting code in a layer, or adding
  a repository or use case, read the **Rules** section of the relevant ADR and follow it.
- If a request contradicts an accepted ADR, stop and say which ADR and rule it conflicts with.
  Don't deviate quietly, and don't edit the ADR to make the change fit.
- Most changes need no ADR edit. Follow ADR-000's "When to write what": a decision the code
  explains needs nothing; product behaviour goes in the area's living doc in `docs/features/`; a
  change to an architectural rule is a revision of its area's ADR, in place, with a dated
  **Revised** line and new rules appended (rule numbers never change). Propose a new ADR, from
  `docs/adr/template.md`, only for a new area that no ADR owns, and say so before writing it.
- Code cites an ADR rule (`ADR-NNN rule N`) only in a check's message, a test of that check, or a
  `@Suppress` comment. Other comments explain in their own words. `checkAdrs` fails on a citation
  of a rule that doesn't exist.
- Accepted ADRs are only edited as ADR-000 allows.

## Git workflow

Never commit, push, rebase or open pull requests. Leave all changes in the working tree for the
developer to review and commit.

## Common commands

```bash
./gradlew check                  # build, tests and all static analysis
./gradlew unitTest               # unit tests of every module (debug + JVM modules)
./gradlew ktlintCheck detekt     # lint only
./gradlew ktlintFormat           # auto-fix formatting
./gradlew moduleGraph            # regenerate the module dependency graph
./gradlew checkAdrs              # the ADR index, the cap of 12 and every cited rule
```
