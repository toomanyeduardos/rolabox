# ADR-004: The UI: the design system, accessibility, screenshot tests and navigation

- **Status:** Accepted
- **Date:** 2026-09-28
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-015 (the design system owns the visual
  language), ADR-016 (screenshot testing), ADR-017 (accessibility) and ADR-012 (navigation), with
  every later revision applied (ADR-000). Rules 1 to 9 keep their former ADR-015 numbers.

## Context

Rolabox's look (a metal device with a display and a wheel, skins and accent colors) must change in
one place, and no screen should invent its own colors, fonts or shapes. How the UI looks must be
tested without an emulator, so a change that breaks a screen, in dark theme or at large text, fails
a pull request. A screen that someone can't read with a larger font is a defect, and the build
should catch as much of that as a build can. And the app's navigation between the auth flow, the
device and the full screens the device opens must survive process death and keep parts independent.

## Decision

### The design system is the only home of the visual language

`:common:designsystem` owns the tokens (colors, the metal colors, fonts, text styles, shapes,
recurring spacing), the brand assets, preview tooling, every composable that knows nothing about an
area (written there from the start; the device host's composables are the exception, in
`:device:host`), and strings whose meaning and role are the same everywhere ("OK", "Back").

- Other modules read tokens through the theme (`MaterialTheme`, `RolaboxType.styles`,
  `RolaboxMetal.colors`). The raw palette, fonts and token sets are `internal`, so a skin can replace
  them without touching a call site. Other modules declare no colors, fonts, text styles, shapes, or
  color, font or style resources.
- Spacing should come from tokens, but a one-off `dp` is allowed; a value used in more than one
  module becomes a token.
- Every design system resource starts with `ds_`. `:app` keeps only what the system reads before a
  theme exists: the launcher icon, the system splash, the window themes and `app_name`, using the
  design system's values where one exists.
- A third party's branding (Google's button) isn't Rolabox's, and lives with the area that uses it,
  in the provider's `internal` subpackage, each exception marked with a `@Suppress` (ADR-000,
  rule 5).

`checkDesignSystemResources` (before every build and in `check`) and detekt's `ForbiddenMethodCall`
and `ForbiddenImport` enforce it.

### Screenshot tests with Paparazzi

Paparazzi renders Compose on the JVM with layoutlib, as ordinary unit tests. It comes only from the
opt-in `rolabox.android.paparazzi` plugin. **Every `@Preview` is snapshotted**: each module's
`PreviewSnapshotTest` scans its `@Preview` composables with ComposablePreviewScanner, using a harness
in `:common:designsystem`'s test fixtures, so a new preview gets a snapshot with no new test. A
module with previews but no plugin or no snapshot test fails `checkScreenshotTests`.

- Previews call stateless composables with explicit state, so nothing needs Hilt or Firebase.
- Each preview renders as a Pixel 6 in portrait, light, dark, and light at font scale 1.5.
- A preview lives in the file that creates what it shows, writes out its own frame, and keeps its
  sample data `private`. There are no `*Previews.kt` files.
- Goldens are in `src/test/snapshots/`, in Git LFS, recorded with `recordPaparazziDebug` in the same
  pull request as the change. CI's `screenshots` job only verifies, and uploads the diffs when it
  fails.

### Accessibility is an architectural rule

A screen or shared component that can't be read or operated with an accessibility setting on is a
defect. This part grows by topic: large text first; screen readers, contrast, touch targets and
reduced motion are added as revisions, each with its rules and enforcement.

**Large text.** The bar is font scale 1.5, the scale the screenshots cover. Text sizes are in `sp`
from the design system, and no code overrides the font scale (no `Density(…)`). At 1.5x no text is
clipped, overlaps or is cut by the screen edge. An ellipsis is only for user or remote content of
unbounded length; the app's own text wraps. Containers of text have a minimum height, not a fixed
one. A row that doesn't fit reflows vertically (`FlowRow`). Every screen scrolls vertically.
`FixedHeightAroundText`, Rolabox's own detekt rule, rejects a fixed size on a composable that shows
text.

Two components have exceptions, each limited to itself: **a row of the device's list** is one line;
text that doesn't fit ends in an ellipsis, and the highlighted row scrolls it sideways (or wraps
where animations are off), so every row can be read in full. **The device's text field** (ADR-005)
is one line, with a short hint when the hint doesn't fit. The **Sign in with Google button** follows
Google's rules first: it scales as one piece, and its label stays on one line.

### Navigation with Jetpack Navigation 3

Destinations are `@Serializable` `NavKey`s that carry identifiers, not models, so back stacks
survive process death. The app stack holds the auth flow, the device (one entry) and the full
screens the device opens; the stack of screens inside the device's display is a second back stack
(ADR-005). Who may change each stack is ADR-001's. Screens report exits as lambdas with identifiers
and never touch navigation state. Leaving a flow (sign-in to the device) replaces its stack, so back
can't return to it. There are no side-by-side layouts: no screen changes its arrangement by window
size. `NavDisplay`'s decorators keep UI state and ViewModels per entry. Every entry is added from
`src/main`.

## Alternatives considered

- **Tokens and components defined where they're used, shared on the second use.** Each module
  drifts, and a skin can't reach every call site.
- **Screenshots with Roborazzi or on an emulator.** Robolectric or a device in CI; Paparazzi needs
  neither.
- **Listing screens to snapshot by hand.** A new screen is forgotten; scanning previews isn't.
- **Accessibility as a checklist in review.** Nothing fails the build, and it decays.
- **Capping the font scale.** Simplest for layouts, and exactly what users with large text need
  not to happen.
- **Navigation 2 or a custom stack.** Navigation 3 keeps the back stack as our own state, which the
  device's two stacks need.

## Consequences

- Restyling or adding a skin is a change to one module. A third party's branding is a visible
  exception.
- Every preview costs three golden images, kept in LFS. Each contributor installs git-lfs.
- Paparazzi's 2.0 line was a pre-release when adopted; it moves to the stable release when it ships.
- Whether an ellipsis is on a label or on an email, and whether a row fits, can't be checked
  statically: those are reviewed against the 1.5x goldens.
- Tablets, landscape and display-size scaling aren't covered yet.

## Rules

1. `[convention]` Rolabox's tokens, brand assets, preview tooling and every composable that knows
   nothing about an area live in `:common:designsystem`. A composable goes there when it is first
   written. The device host's composables are the exception, and live in `:device:host`.
2. `[enforced]` Colors and fonts are defined only in `:common:designsystem`: no `res/font` folder, no
   `<color>` resource, and no `Color(…)`, `FontFamily(…)` or `Font(…)` call anywhere else.
3. `[enforced]` Text styles and shapes are defined only in `:common:designsystem`: no
   `TextStyle(…)`, `RoundedCornerShape(…)` or `CutCornerShape(…)` call, and no import of `sp`, `em`
   or `FontWeight`, anywhere else. Only `:common:designsystem` and `:app` (for its window themes)
   declare `<style>` resources.
4. `[convention]` Spacing should come from the design system's tokens. A one-off `dp` value is
   allowed, and a value used in more than one module becomes a token.
5. `[enforced]` Other modules read tokens through the theme (`MaterialTheme`, `RolaboxType.styles`,
   `RolaboxMetal.colors`). The raw palette, fonts and token sets are `internal` to the design
   system.
6. `[convention]` A third party's branding lives in the part that uses it, in the provider's
   `internal` subpackage. Each value that breaks rule 2 or 3 for it carries a `@Suppress` with a
   comment that names this rule.
7. `[enforced]` Every resource in `:common:designsystem` starts with `ds_`.
8. `[convention]` A string is shared, in the design system, only when its meaning and its role are
   the same everywhere it appears. A string that only has the same text as another stays in its
   part.
9. `[convention]` `:app` holds only the resources the system reads before the app's theme exists:
   the launcher icon, the system splash and its assets, the window themes and `app_name`. They use
   the design system's values wherever one exists.
10. `[enforced]` Paparazzi comes only from the `rolabox.android.paparazzi` plugin. A module that
    declares Paparazzi without applying it fails configuration.
11. `[enforced]` A module with `@Preview` composables applies `rolabox.android.paparazzi` and has a
    `*SnapshotTest` in its `src/test`. The `checkScreenshotTests` task fails otherwise, before every
    build and in `check`.
12. `[convention]` A preview calls a stateless composable with explicit state and callbacks. It
    doesn't need a ViewModel, Hilt, Firebase or anything that changes from run to run. The previews
    are the screenshot test: a screen that changes how it looks changes its previews.
13. `[convention]` A module's screenshot test is `PreviewSnapshotTest` in its own `src/test`, it
    extends `PreviewSnapshot` from the design system's test fixtures, and its class name ends in
    `SnapshotTest`. Modules don't write their own harness.
14. `[convention]` Every preview is snapshotted as a Pixel 6 in portrait, in light, in dark and in
    light at font scale 1.5. A different matrix is a revision of this ADR.
15. `[enforced]` Goldens are verified by `verifyPaparazziDebug` in the CI `screenshots` job on every
    pull request, and by `check` locally. A missing or different golden fails the build.
16. `[convention]` Goldens live in `src/test/snapshots/`, are tracked by Git LFS, and are recorded
    only with `recordPaparazziDebug`, and committed in the same pull request as the change that
    caused them. CI never records.
17. `[enforced]` The `screenshots` job uploads the actual and diff images as the `screenshot-diffs`
    artifact when it fails.
18. `[convention]` Paparazzi stays on its latest 2.0 release. When 2.0 is released as stable, the
    pre-release is replaced by it, and the goldens are recorded again if they change.
19. `[enforced]` A preview is in the file that creates what it shows: a screen's previews in the
    screen's file, a component's in the component's file. No file holds only previews, and no file
    is named `*Previews.kt`. Each preview writes out its own frame (`RolaboxTheme`, and the
    `DeviceScreen` or `DeviceDisplay` it sits in) with no preview wrapper, and its sample data is
    `private` to its file (detekt `PreviewOutsideItsFile`).
20. `[convention]` Accessibility rules live in this ADR, one topic at a time. A new topic is a
    revision that brings its rules and their enforcement. The large-text bar is the font scale of
    rule 14 (1.5).
21. `[enforced]` Text follows the system font scale. No code builds a `Density(…)` to override or cap
    it. Enforced everywhere except in `:common:designsystem`, where it is checked in review.
22. `[enforced]` A composable that shows text has no fixed height: no `.height(…)`, `.size(…)`,
    `.requiredHeight(…)` or `.requiredSize(…)` on it or on a container around it. It uses a minimum
    (`heightIn(min = …)`), or a size multiplied by the font scale (detekt `FixedHeightAroundText`).
23. `[convention]` At font scale 1.5 no text is clipped, overlaps another element or is cut by the
    screen edge. An ellipsis is only for user or remote content of unbounded length, never for the
    app's own labels, titles, buttons or error messages.
24. `[convention]` A horizontal arrangement that doesn't fit at 1.5x is laid out vertically, stacked
    or wrapped, in the same reading order. Text isn't shrunk and the screen doesn't scroll
    horizontally. Where the row fits, the layout at 1.0x is unchanged.
25. `[convention]` Every screen scrolls vertically when its content is taller than the viewport.
26. `[convention]` Previews use `@PreviewLightDark`, which shows light, dark and light at font scale
    1.5 in the IDE. The screenshot harness renders the font scale a preview declares, and adds the
    1.5x render to a light preview that declares none.
27. `[convention]` A pull request that adds or changes a 1.5x golden is reviewed against rules 23 to
    25, not only for whether the image changed.
28. `[convention]` A new composable that shows text, in the design system, in the `:impl` of a part
    with screens or in `:device:host`, is added to `textComposables` in `config/detekt/detekt.yml`,
    so rule 22 sees the containers around it.
29. `[convention]` An exception to rule 21 or 22 carries a `@Suppress` with a comment that names the
    rule and says why.
30. `[convention]` The Sign in with Google button follows Google's branding rules first (ADR-000
    rule 5): it scales as one piece with the font scale, and its label stays on one line. A comment
    at each exception names this rule.
31. `[convention]` A row of the device's list is one line at every font scale. A text that doesn't
    fit ends in an ellipsis, and the highlighted row scrolls it sideways until all of it has been
    shown, or wraps it where the system's animations are off, so every row's full text can be read
    at 1.5x. This is the only exception to rules 23 and 24, and it covers those rows only.
32. `[convention]` The device's text field is one line that follows the font scale. Its hint is
    never cut: the screen gives a short hint too, and the field shows it when the hint doesn't fit.
    The query is the user's text: it scrolls to keep the caret in view while typing, and ends in an
    ellipsis otherwise. TalkBack reads the field as an edit field, with its hint as its label.
33. `[convention]` Destinations are `@Serializable` classes or objects that implement `NavKey`, and
    carry identifiers, not models.
34. `[convention]` The app stack holds the auth flow, the device and the full screens opened from
    it. There are no top-level sections. The stack inside the device's display follows ADR-005.
35. `[convention]` A screen composable receives its exits as lambdas, and exits that open another
    part's screen pass identifiers. Screens don't touch navigation state.
36. `[convention]` A flow that ends in another part of the app (such as sign-in to the device)
    replaces its own back stack, so its screens can't be reached with back.
37. `[convention]` There are no side-by-side layouts. No screen changes how it is arranged based on
    window size.
38. `[convention]` Every entry is added from `src/main`, and no entry depends on the build
    configuration.

**Conformance.** Rules 2, 3 and 7 are `checkDesignSystemResources` and detekt; rule 5 is the
compiler. Rule 10 is `ModuleRules.kt` and rule 11 `checkScreenshotTests`. Rules 15 and 17 are the CI
`screenshots` job. Rule 19 is the `PreviewOutsideItsFile` detekt rule, rule 21 detekt's
`ForbiddenMethodCall`, and rule 22 `FixedHeightAroundText`. Rules 23 to 25 are reviewed against
the goldens at 1.5x. Rule 31's cases are in the `DeviceListLongRows` goldens and `RowTextScrollTest`; rule
32's in `DeviceTextField`'s goldens.
