# Structured on Wrist visual design

Structured’s official iPhone preview uses a light canvas, coral date and creation controls, muted timestamps, and a continuous track of task-colored symbols. The Apple Watch preview uses a dark canvas with more compact timing and completion states. The official watch guide explains the timeline, task details and subtasks. [Official previews](https://structured.app/) · [Watch guide](https://help.structured.app/en/articles/331650)

The design follows Nothing's language and is shared with CraftOnWrist: a true black OLED canvas with a faint dot grid, neutral greys, and one red reserved for "now" and attention (the current-time marker, the live countdown, the leading dot of a progress ring). Primary actions are white pills with black, uppercase mono labels. Task colours from Structured only appear as thin medallion rings and time labels.

## Type

| Role | Face |
| --- | --- |
| Numerals and short screen headlines | Doto, ROND 100, weight 900 (dot matrix) |
| Labels, times, values, section headers | Space Mono Bold, uppercase, tracked |
| Body and task titles | Space Grotesk |

Licences are in `wear/FONT-LICENSES.txt`.

## Tokens

| Role | Kotlin | Value |
| --- | --- | --- |
| Canvas | `ink` | `#000000` |
| Dot grid (1.2 dp dots, 12 dp pitch) | `gridDot` | `#1A1A1A` |
| Surface | `panel` | `#141414` |
| Raised surface | `panelHigh` | `#1E1E1E` |
| Lines and rail | `rail` | `#2A2A2A` |
| Unlit dots | `unlit` | `#262626` |
| Text and lit dots | `paper` | `#F2F2F2` |
| Secondary text | `fog` | `#8E8E8E` |
| Tertiary text | `smoke` | `#585858` |
| Red | `blush` | `#F0282D` |
| Destructive container | `wine` | `#2A0B0C` |

## Motifs

- **Dot rings** (`DotRing`): about 60 dots around the bezel, lit white for elapsed time, red for the current position, unlit `#262626` for the rest. The active task's medallion uses a 20-dot version. The Now & Next tile uses a segmented `DashedArcLine`.
- **Dot meters** (`DotMeter`) replace bars, for example subtask progress.
- **Dotted lines** for the timeline rail and the now line.
- **Pill switches** (`DotSwitch`): an outlined pill with one dot that slides right and turns red when on.
- **Loading** (`BusyDots`): three dots lit in turn.
- Icons are one monoline set drawn in code (`Glyph`).

Each screen uses `ScreenScaffold` with mono curved time text, a scroll indicator and an `EdgeButton` for its main action. Date and time selection use the Wear Material 3 pickers. Back and Cancel are quiet mono text buttons because swiping back also works. Haptics confirm date swipes, switches, completion and edge actions.

Run `./gradlew :wear:testDebugUnitTest --tests '*ScreenshotTest*' -Proborazzi.record=true` to render the main screens with synthetic data into `wear/build/outputs/roborazzi/screenshots`. Reference renders live in `docs/screenshots`.

Date browsing keeps previous and next controls around the date. Inbox shares task styling, with a disconnected timeline. Task details group scheduling, notes, subtasks and editing. Settings group sync, reminders, tile privacy and account controls.
