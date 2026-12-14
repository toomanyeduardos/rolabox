# ADR-005: The device: a screen stack driven by the wheel, run by a host module

- **Status:** Accepted
- **Date:** 2026-10-01
- **Author:** Eduardo Flores
- **Reviewers:** AI-assisted review
- **Revised 2026-12-06:** Consolidated from the former ADR-018 (device navigation), ADR-019 (the
  device host module) and ADR-032 (typing on the device), with every later revision applied
  (ADR-000). What each control does, and how Now Playing behaves, moved to
  [`docs/features/device.md`](../features/device.md). Rules 1 to 19 keep their former ADR-018
  numbers.
- **Revised 2026-12-12:** Rule 18: Shuffle Songs with nothing to play opens Music instead of showing
  a toast. It had been silent, against the rule, and a toast can say that the audio permission is
  missing but can't ask for it, which Music does.

## Context

The signed-in app is drawn as a music player: an aluminum body with a small **display** and a
**wheel** below it. The display shows one screen at a time, from a tree (main menu → Music → Artists
→ albums → songs → Now Playing), and is never touched: every interaction goes through the wheel's
turn, its center button, and MENU, ⏮, ⏭ and ⏯ on its ring. The same control means different things
on different screens, and playback outlives the screens. The designs are in `player-designs/device`.

That is a navigation inside the app's navigation (ADR-004): who owns the stack inside the display,
how a screen that can't be tapped gets input, how the phone's back relates to MENU, and how a
screen such as Search takes text without touch.

## Decision

### Two stacks

- **The app stack** (ADR-004) holds the auth flow, the device as one entry, and the full screens
  opened from it.
- **The screen stack** is what the display shows: a second, linear Navigation 3 back stack, with its
  own `NavDisplay` inside the display, starting at the main menu. `:device:ui:impl` decides every
  push; the device host pops it, on MENU (ADR-001).

A list's highlight is saved state of its entry, so MENU returns to the row the user left, also after
process death. The display's header shows the title the top screen gives (the app's name only on the
main menu), and a record while an item is loaded, spinning while it plays.

### The wheel is an input device with a fixed vocabulary

The wheel reports what the user did (turn by steps, with acceleration applied; center; MENU and its
hold; ⏮, ⏭ and their holds; ⏯), and knows nothing about the screens. The host routes them:

- **Turn and center** go to the top screen only.
- **MENU and its hold** are the host's, the same on every screen, except that a screen in a mode of
  its own (Now Playing's scrub) takes MENU to leave the mode.
- **⏮, ⏭ and their holds** go to handlers `:device:ui:impl` provides; a screen in a mode of its own
  is told a playback button was pressed, to leave the mode, and doesn't take it.
- **⏯** plays the highlighted row when it can be played, and is a playback handler everywhere else.

A device screen has no tap, click, drag or scroll handling. It still reports exits as lambdas with
identifiers (ADR-004). What each control does on each screen is the table in
[`docs/features/device.md`](../features/device.md).

### The system's back leaves the app

On every device screen the system's back leaves the app. It never pops the screen stack and never
leaves a mode: MENU is the only way back inside the display. Neither the host nor a screen handles
back. On a full screen, back is the app stack's.

### Device screens and full screens

A screen that needs touch or the keyboard (the auth flow, the account) is a **full screen** on the
app stack, an ordinary Material screen with no device drawn. The device's settings are device
screens: a value changes in place with center. The Settings menu's Account row is the one way out of
the display. No screen mixes the two kinds, with one exception: **typing**.

### Typing on the device

A device screen may take text through **one field at the top of its list**, which is a row the
wheel can highlight. The keyboard is the phone's, drawn over the wheel.

- **The host owns typing**: showing and hiding the keyboard, focus, reading the keyboard's inset,
  moving the device up just enough to keep the display above the keyboard, and stopping the wheel's
  events while typing (a touch outside the keyboard only ends typing). It saves whether the device is
  typing with the screen's entry.
- **The screen owns the text** and what it does, saved with its entry. It places the host's field,
  never `DeviceTextField` or a keyboard API itself.
- Typing ends when the keyboard goes, whatever made it go, or on Enter or Esc on a hardware
  keyboard. The screen then highlights its first result, or the field. Center on the field types;
  MENU on a row highlights the field; MENU on the field goes back.

### Playback state lives above the screens

What is loaded, whether it plays, its position, its queue and the volume belong to the playback
area (ADR-006), exposed as `Flow`s. A paused item is loaded. No entry's ViewModel owns playback
state, since every entry can be popped while the music plays. Now Playing is only ever the top of
the screen stack, and is popped when the queue ends, unless nothing left could be played, in which
case it stays to say so. Its modes are its state, not destinations.

A play that fails loads nothing, pushes nothing, and says why in a toast; no failure of an action is
silent. Shuffle Songs with nothing to play is the exception to the toast: it opens Music, which says
why and can ask for the audio permission. A song that fails while the queue plays is no action's:
Now Playing says so in the display.

### The device host is one module

`:device:host` owns the assembled device, the display and its header, the screen stack and its
`NavDisplay`, and the routing of wheel events. It has no destination, ViewModel or Hilt module, names
no screen and depends on no area: what it needs (start key, entries, playback handlers, the record's
state) arrives as parameters. A device screen receives turn, center, MENU while in a mode, ⏯ on a
playable row, and the typing state through its contract, and gives its title through it; it never
sees the stack or the router. The device's parts and their look are the design system's (ADR-004).

### One layout, in portrait; large text

The app is locked to portrait, and the device has one layout. Text on the display follows the font
scale (ADR-004): a row is as tall as its text, a list row is one line and scrolls when highlighted,
and Now Playing gives space to its text before its cover. The wheel's label and icons keep their
size, as a marked exception.

## Alternatives considered

- **One Navigation 3 stack for everything.** The display's screens would be app destinations, and
  the device's body would redraw with each, or float above a stack that isn't its own.
- **Screens that read the wheel themselves.** Every screen would reinvent MENU, acceleration and the
  playback buttons, and could get them wrong.
- **The system's back pops the screen stack.** The phone's back would then do two jobs depending on
  depth; after sign-in it has one.
- **`:app` assembles the device, or the host is folded into `:device:ui`.** `:app` grows with every
  screen; the host's contract is Compose code that can't live in a JVM `:api`.
- **Typing in a full screen, or an on-display keyboard driven by the wheel.** Leaving the device to
  type breaks the illusion for search; a wheel keyboard is slow and needs a TalkBack design of its
  own.
- **Touch on the display.** The product is a device operated by its wheel.

## Consequences

- A device screen is small: it renders rows and reports exits, and the host handles everything else.
- Detekt rules have to recognise device screen files, by their imports, to check rules 3, 9 and 11.
- Screen readers need a design of their own for a display that isn't touched and a custom wheel
  gesture: a topic ADR-004 will add.
- On Android 10 and 11, back from the device finishes the activity, so the app starts again at the
  main menu; on 12 and later the screen stack is kept, as after Home.

## Rules

1. `[convention]` The signed-in app is one device destination on the app stack. What the display
   shows is a second, linear back stack, the screen stack, that starts at the main menu. The device
   host runs it and pops it, and `:device:ui:impl` decides every push (ADR-001, rule 14).
2. `[convention]` Device screens follow ADR-004 for keys, entries, exits and state. A part provides
   its device screens and its full screens as separate sets of entries.
3. `[enforced]` A device screen has no tap, click, drag or scroll handling. Its only inputs are the
   wheel events the device host gives it (detekt `TouchInputInDeviceScreen`).
4. `[convention]` The wheel reports events from a fixed vocabulary and knows nothing about the
   screens. A turn is a number of steps, with acceleration already applied.
5. `[convention]` Turn and center go to the top screen only. MENU and its hold are handled by the
   device host, and ⏮, ⏭ and their holds by `:device:ui:impl`'s handlers, and no screen changes what
   they do, except that a screen in a mode of its own takes MENU to leave the mode. ⏯ plays the
   highlighted row when that row can be played, and is handled by `:device:ui:impl` everywhere else.
   A screen in a mode of its own is told of a playback button, to leave the mode, and doesn't take
   it.
6. `[convention]` What turn and center do depends on the screen. What ⏮ and ⏭ do depends on whether
   an item is loaded. The controls table in `docs/features/device.md` is the reference for every
   control.
7. `[convention]` A list's highlight is saved state of its entry, and is restored when the user
   comes back to it.
8. `[convention]` Now Playing is only ever the top of the screen stack, and it is popped when the
   queue ends, back to the screen under it, unless the queue stopped because nothing left could be
   played: then it stays to say so, until MENU. Its modes, such as scrub, are state of the screen and
   not destinations.
9. `[enforced]` On every device screen the system's back leaves the app. It never pops the screen
   stack and never leaves a mode, and MENU is the only way back inside the display. Neither the
   device host nor a screen handles the system's back (detekt `SystemBackInDevice`). On a full
   screen, back is the app stack's. That back leaves the app is tested on a device.
10. `[convention]` Playback state belongs to the playback area and is observed as `Flow`s, and
    whether the loaded item is playing is part of it, and so is each start of an item, the loaded
    one again included. A paused item is loaded. Only ⏯ and playing a row change whether it is
    playing. No entry's ViewModel owns playback state.
11. `[enforced]` A screen that needs touch or the keyboard is a full screen on the app stack, not a
    device screen. No screen mixes the two, except a device screen's one text field (rule 25). The
    device's settings are device screens. The account and everything under it are full screens,
    opened from the Settings menu's Account row, and nothing else leaves the display (detekt
    `TouchComponentInDeviceScreen`, for the mixing).
12. `[enforced]` The device's body, display, rows and wheel, and the wheel's event vocabulary, live
    in `:common:designsystem` (detekt `DeviceComponentOutsideDesignSystem`). The screen stack and the
    routing of events live in `:device:host`. The main menu and the mapping from exits to keys live
    in `:device:ui:impl`.
13. `[convention]` The app is locked to portrait, and the device has one layout.
14. `[convention]` Text on the display follows the system font scale (ADR-004). A list row is one
    line: a text that doesn't fit ends in an ellipsis, and the highlighted row scrolls it sideways,
    or wraps it where the system's animations are off (ADR-004, rule 31). The wheel's label and
    icons don't follow the font scale, as an exception marked under ADR-004's rule 29.
15. `[enforced]` The playback area is `:device:playback:{api,impl,testing}` and
    `:device:playback:ui:{api,impl}`. No `:device:playback:ui:*` module depends on
    `:device:playback:impl`, or on `:device:playback:testing` outside test configurations.
16. `[convention]` Now Playing's scrub and volume behave as `docs/features/device.md` says. Scrub is
    the screen's state, belongs to one start of one item, and ends without seeking on any playback
    button, a start of an item, the end of the queue, or the app going to the background. The Now
    Playing row of the main menu is hidden until an item is loaded.
17. `[convention]` Playing a row queues the whole list it was selected from, in the order it is
    shown, and starts from that row, except an episode, which plays alone (ADR-007). What ⏮ and ⏭
    do is `docs/features/device.md`'s, and their threshold belongs to the playback area. The first
    and the last are the ends of the order the queue plays in, which Shuffle decides, and with
    Repeat All ⏮ and ⏭ wrap at them (ADR-006).
18. `[convention]` A play that fails loads nothing, pushes nothing, and tells the user why in a
    toast, with a message for each kind of failure. The one exception is Shuffle Songs with nothing
    to play, the audio permission missing included: it loads nothing and opens Music, whose screen
    says why. No failure of an action is silent. A song that fails while the queue plays is no
    action's failure: Now Playing says so in the display.
19. `[convention]` The display's header shows the title of the screen on top of the screen stack,
    which that screen gives through the host's contract (rule 24). The app's name is the main menu's
    title only. The header's record is shown while an item is loaded, spinning while it plays and
    still while it is paused.
20. `[convention]` `:device:host` owns the assembled device with the display's header, the screen
    stack and its `NavDisplay`, back inside the display, and the routing of wheel events. It pops,
    and it never decides what is pushed. MENU pops unless the top screen takes it through the
    contract (rule 22). The one pop it is asked for is a named screen, popped only if it is on top:
    Now Playing when the queue ends. It doesn't handle the system's back, and its `NavDisplay` has no
    back handling.
21. `[convention]` `:device:host` has no navigation destination, no ViewModel and no Hilt module,
    and depends on no area. What it needs from the product arrives as a parameter.
22. `[convention]` A device screen receives turn and center through `:device:host`'s contract, and
    MENU only while it is in a mode of its own or has a row other than its field highlighted, to
    leave it, and ⏯ only while its highlighted row can be played, to play it. While it is in a mode
    of its own it is told that a playback button was pressed, to leave the mode: it isn't told
    which, and the button still goes to the handlers. It takes no other input: not hold MENU, ⏮, ⏭,
    their holds or the system's back. It gives its title through the same contract. It doesn't name
    its key, and it never sees the stack or the router.
23. `[convention]` The device's parts and their look stay in `:common:designsystem` (ADR-004).
    `:device:host` assembles them, and defines no color, text style or shape.
24. `[enforced]` Only `:device:host` draws the display and its header (detekt
    `DeviceDisplayOutsideHost`). The header shows the title that the top screen gives through the
    contract, and every device screen gives one. The state of the record arrives as a parameter
    (rule 21).
25. `[convention]` A device screen may take text, through one field at the top of its list, which
    is a row the wheel can highlight. The keyboard is the phone's, drawn over the wheel. A screen
    that needs anything else operated by touch or the keyboard is still a full screen (rule 11).
26. `[enforced]` Only `:device:host` shows or hides the keyboard, gives the field focus or reads the
    keyboard's inset, and only through the host's field does a device screen place a text field. A
    device screen doesn't use Compose's keyboard controller, focus requesters, key events or the
    keyboard's inset, and doesn't call `DeviceTextField` itself (detekt `KeyboardInDeviceScreen`).
27. `[convention]` While typing, the wheel sends no event, a touch outside the keyboard only ends
    typing, and nothing on the display is highlighted. The device keeps its size and layout, and
    moves up only as far as it takes to keep the display above the keyboard.
28. `[convention]` Typing ends when the keyboard goes, whatever made it go, and with a hardware
    keyboard on Enter or Esc. Nothing on the device handles the system's back (rule 9).
29. `[convention]` When typing ends the screen highlights its first result, or the field when there
    is none. Center on the field starts typing. MENU on a row highlights the field, and MENU on the
    field goes back one screen.
30. `[convention]` The screen owns the text and saves it with its entry, and the host owns whether
    the device is typing and saves it with the same entry.
31. `[convention]` The field is the design system's `DeviceTextField`, under ADR-004's rule 32.

**Conformance.** Rules 3, 9, 11, 12, 24 and 26 are Rolabox's own detekt rules, which recognise a
device screen file by its imports of `:device:host` or a device component; `:device:host` and
`:common:designsystem` are excluded. The lists they read (`components`, `names`) are in
`config/detekt/detekt.yml`, and a new component is added there. Rule 15 is `ModuleRules.kt`.
`DeviceBackTest`, an instrumented test in `:app`, shows back leaving the app. The routing of rules
5, 20 and 22 is `WheelEventRouterTest`; rule 19 is `ScreenTitlesTest`.
