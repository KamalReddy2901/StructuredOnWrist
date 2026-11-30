# Structured on Wrist visual design

Structured’s official iPhone preview uses a light canvas, coral date and creation controls, muted timestamps, and a continuous track of task-colored symbols. The Apple Watch preview uses a dark canvas with more compact timing and completion states. The official watch guide explains the timeline, task details and subtasks. [Official previews](https://structured.app/) · [Watch guide](https://help.structured.app/en/articles/331650)

The round Wear OS design is built for an OLED watch: a true black canvas, neutral greys and one signal accent. Task colours from Structured are kept but only as small marks (medallion rings, time labels and dots), so a busy day does not turn into a wall of tinted cards. The accent means "now" or "the main action": the current-time marker, the active countdown, primary buttons and edge buttons. Times use tabular figures; the Now & Next countdown and the welcome wordmark use the Doto dot-matrix face (SIL OFL, licence in `wear/FONT-LICENSE-Doto.txt`).

## Tokens

| Role | Kotlin | Value |
| --- | --- | --- |
| Canvas | `ink` | `#000000` |
| Raised surface | `panel` | `#151515` |
| Active surface | `panelHigh` | `#202020` |
| Rail and hairlines | `rail` | `#2B2B2B` |
| Text | `paper` | `#EDEDED` |
| Secondary text | `fog` | `#8E8E8E` |
| Tertiary text | `smoke` | `#585858` |
| Accent | `blush` | `#FF4D2E` |
| Destructive container | `wine` | `#2A0D08` |

Section headers are small, uppercase and letter-spaced. Icons are a single monoline set drawn in `WristStyle.kt` (`Glyph`), so stroke weight stays consistent. Each screen uses `ScreenScaffold` with the curved time text and a scroll indicator, and puts its main action (new task, apply, review, connect) in an `EdgeButton`. Settings use `SwitchButton` for on/off values and label/value buttons for cycled values. Date and time selection use the Wear Material 3 pickers. Back and Cancel are quiet, container-less buttons because swiping back also works. Destructive actions use the accent on a dark red container.

Run `./gradlew :wear:testDebugUnitTest --tests '*ScreenshotTest*' -Proborazzi.record=true` to render the main screens with synthetic data into `wear/build/outputs/roborazzi/screenshots`. Reference renders live in `docs/screenshots`.

Date browsing keeps previous and next controls around the date. Inbox shares task styling, with a disconnected timeline. Task details group scheduling, notes, subtasks and editing. Settings group sync, reminders, tile privacy and account controls.
