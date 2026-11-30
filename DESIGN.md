# Structured on Wrist visual design

Structured’s official iPhone preview uses a light canvas, coral date and creation controls, muted timestamps, and a continuous track of task-colored symbols. The Apple Watch preview uses a dark canvas with more compact timing and completion states. The official watch guide explains the timeline, task details and subtasks. [Official previews](https://structured.app/) · [Watch guide](https://help.structured.app/en/articles/331650)

The design follows Nothing OS 5.0 and is shared with CraftOnWrist and Kamal's other watch apps. It is built from two research reports on OS 5.0 (kept outside the repo). Principles: true black; one surface; state shown by inversion and opacity rather than colour; a single red signal used at most twice per screen; dot-matrix type only for one hero numeral; dots that encode status, never texture; whitespace instead of dividers; no shadows, gradients or blur.

## Type

| Role | Face |
| --- | --- |
| Hero numeral, one per screen | Doto, ROND 100, weight 700 |
| Titles | Geist 16 sp / 600, −0.01 em |
| Body and captions | Geist 14 sp / 400, captions at 50% white |
| Times, durations, counts | Geist Mono 500 |
| Kickers and section labels | Geist 11 sp / 500, uppercase, +0.10 em, 50% white |

Licences are in `wear/FONT-LICENSES.txt`. Nothing's own NDot, NType and Lettera faces are not bundled.

## Tokens

| Role | Kotlin | Value |
| --- | --- | --- |
| Background | `ink` | `#000000` |
| Surface | `panel` | `#1B1B1B` |
| Pressed / raised | `panelHigh` | `#2A2A2A` |
| Hairline (12% white) | `rail` | `#1FFFFFFF` |
| Unlit dots (14% white) | `unlit` | `#24FFFFFF` |
| Text and lit dots | `paper` | `#FFFFFF` |
| Secondary text (50%) | `fog` | `#80FFFFFF` |
| Disabled only (18%) | `smoke` | `#2EFFFFFF` |
| Signal red | `blush` | `#D71921` |
| Destructive container | `wine` | `#2A0B0C` |

Radii: buttons are full stadiums, cards 20 dp. Motion: 100 ms micro, 200 ms standard, 300 ms screen, `CubicBezierEasing(0.2, 0, 0, 1)`, no overshoot.

## Red budget

Red appears only for: the "now" marker and the active task's remaining time on the timeline, the "Now" kicker on Now & Next, overlap warnings, and destructive actions. Primary buttons are always white with black text.

## Motifs

- **Bezel ring** (`DotRing`): 48 dots with a gap at 12 o'clock for the time. Lit at 100% white, unlit at 14%. On Now & Next the lit dots are the time remaining, so they go out one by one like the Glyph Timer. The active task's medallion uses a 20-dot version, and the Now tile uses a segmented `DashedArcLine` in the same way.
- **Completion flash**: confirming a completion lights the whole ring for 320 ms with a click haptic, then applies.
- **Breathing dot** (`BusyDots`): one dot fading 18% to 100% on a 1.6 s cycle while syncing.
- **Dot meter** (`DotMeter`) for subtask progress; dotted timeline rail.
- **Inversion**: switch on = white track and black knob; checked subtask = white circle with a black tick; the current destination in the footer is a white circle.
- Icons are one monoline set (about 1.7 dp stroke) drawn in code (`Glyph`).

Each screen uses `ScreenScaffold` with Geist Mono curved time text, a scroll indicator and an `EdgeButton` for its main action. Date and time selection use the Wear Material 3 pickers. Back and Cancel are quiet text buttons because swiping back also works. Haptics: tick on date swipes, click on confirm and completion, heavy click on delete, toggle feedback on switches.

Run `./gradlew :wear:testDebugUnitTest --tests '*ScreenshotTest*' -Proborazzi.record=true` to render the main screens with synthetic data into `wear/build/outputs/roborazzi/screenshots`. Reference renders, including `small_*` versions at 192 dp, live in `docs/screenshots`.

Date browsing keeps previous and next controls around the date. Inbox shares task styling, with a disconnected timeline. Task details group scheduling, notes, subtasks and editing. Settings group sync, reminders, tile privacy and account controls.
