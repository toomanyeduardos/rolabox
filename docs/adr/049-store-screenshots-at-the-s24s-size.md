# ADR-049: Store and README screenshots render at a Galaxy S24's size and density, with its system bar insets and nothing drawn in them

- **Status:** Accepted
- **Date:** 2026-12-03
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Supersedes:** ADR-039 rule 1, in part: the screenshots' size, density and insets. Light and dark,
  the single harness, and ADR-041's graphics are unchanged

## Context

[ADR-039](039-store-and-readme-screenshots.md) renders the store and README screenshots as a Pixel 6:
1080 × 2400 (20:9) at 420 dpi, with no system bars. Next to the app on a real phone, a Samsung Galaxy
S24 with 3-button navigation, they look stretched:

- **The size is different.** The S24 is 1080 × 2340 (19.5:9) at 480 dpi (xxhdpi). Measured with
  `adb shell wm size` and `wm density`.
- **The device sits in the wrong place.** Paparazzi reports zero window insets, so `DeviceBody`'s
  `statusBarsPadding()` and `navigationBarsPadding()` add nothing, the device fills the whole height
  and the wheel sits at the very bottom. On the phone the status bar takes 103 px at the top and the
  3-button navigation bar 144 px at the bottom (`adb shell dumpsys window windows`, portrait), so the
  wheel sits above the navigation bar and the brushed metal shows behind both bars.

Layoutlib passes window insets to the views it renders: a parent view that replaces the insets it is
given with others in `dispatchApplyWindowInsets` makes Compose's `WindowInsets.statusBars` and
`navigationBars` read the replacements, with no change to app code (spike, ticket 166). Paparazzi's
own `showSystemUi` draws a status and navigation bar of its own, which is not what the phone shows.

From 1.0 on, ADR-039 can't be revised in place (ADR-000 rule 2), so this record supersedes its rule 1
in part.

## Decision

We will render the store and README screenshots **as a Galaxy S24 in portrait with 3-button
navigation**:

- **Size and density:** 1080 × 2340 at 480 dpi, in light and in dark, at font scale 1.0, as ADR-039
  says otherwise.
- **Insets:** the harness wraps each screen in a host view that hands the content a status bar inset
  of 103 px at the top and a navigation bar inset of 144 px at the bottom, the ones the S24 gives the
  app. `DeviceBody` pads for them as it does on the phone, so the wheel moves up and the brushed metal
  fills the bar areas.
- **Nothing is drawn in the bars:** no clock, no icons, no navigation buttons, no scrim. A capture
  from the phone would show the user's own clock and notifications; the store images show the app.
- **App code and the goldens don't change.** Only `StoreScreenshot` in `:common:designsystem`'s
  test fixtures does. ADR-016's previews still render as a Pixel 6 with no insets.
- **The Play icon and feature graphic keep ADR-041's sizes,** with no insets, at the Pixel 6's
  density unless their case asks for another.

## Alternatives considered

- **Keep the Pixel 6.** Nothing to change, and Play takes it. But the images don't match the phone
  the app is built and checked on, and the wheel's place at the very bottom is a layout the app never
  shows.
- **Paparazzi's `showSystemUi`.** One flag. But it draws layoutlib's own status and navigation bars,
  which look like neither the S24's nor an empty bar, and its sizes are layoutlib's, not the S24's.
- **Pad the content in the harness instead of giving it insets.** Simpler. But the brushed metal
  would stop at the padding instead of filling the bars, and the harness would duplicate what
  `DeviceBody` does with real insets, so the two could drift apart.
- **Capture on the phone.** ADR-039 already turned this down: not reproducible, and the README needs
  music and episodes the maintainer may not have.

## Consequences

- A store render and a capture from the S24 have the same size, with the display and the wheel at the
  same heights.
- The images are tied to one phone's numbers. A different reference phone, or gesture navigation,
  means new numbers in the harness and a new ADR.
- The bars are empty. On the phone the system may draw a translucent scrim behind the 3-button
  navigation bar, which the renders don't show.
- The README and Play images change size, so all of them are regenerated and uploaded again.

## Rules

1. `[convention]` Store and README screenshots render at 1080 × 2340 and 480 dpi, with a 103 px
   status bar inset and a 144 px navigation bar inset, and nothing drawn in either bar. The values
   live only in `StoreScreenshot`.
2. `[convention]` Play's icon and feature graphic render with no insets, at ADR-041's sizes.
3. `[convention]` App code doesn't change to make a store screenshot look right; the harness supplies
   what the phone would.

**Conformance.** The values are constants in `StoreScreenshot`, the one harness ADR-039 rule 1
allows, and a change to them is reviewed against this record. ADR-039 rules 2 to 6 still hold.
