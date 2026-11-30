# Changelog

## 0.10.0 · Nothing OS 5.0 alignment

- Tokens follow the OS 5.0 research spec, shared with CraftOnWrist: #000000 background, #1B1B1B surfaces, white text at 100/50/18%, 12% white hairlines, 14% white unlit dots and #D71921 red for "now", attention and destructive actions only.
- Geist for text and Geist Mono for times and numbers. Doto is now used only for one hero numeral per screen (the Now & Next countdown, the time being set).
- On and selected states invert to white with black content: switches, checked subtasks, the current destination in the timeline footer and every primary button.
- Removed the decorative background grid; dots now only show status. Bezel ring of 48 dots with a gap for the clock, extinguishing as time runs out; a breathing dot while syncing; a full-ring flash when completing a task.
- Motion at 100/200/300 ms with a non-bouncy cubic-bezier(0.2, 0, 0, 1). Haptics: tick on date swipes, click on confirm, heavy on delete.
- Uppercase only for small tracked kickers. 48 dp touch targets on date controls. Screenshot tests now also render at 192 dp.

## 0.9.0 · Nothing-style pass

- Shared design system with CraftOnWrist: black canvas with a faint dot grid, greys, and one red (#F0282D) reserved for "now" and attention.
- Type: Doto dot-matrix for numerals and screen headlines, Space Mono for uppercase tracked labels and times, Space Grotesk for body text.
- Primary actions are white pills with mono labels; destructive actions stay red on a dark red container.
- Glyph-style dot rings show progress around the bezel on Now & Next and around the active task. The tile's Now view gets a segmented progress ring.
- Dotted timeline rail and now line, dot meters for subtasks, pulsing dots while loading, and pill switches with a single sliding dot.
- Haptics on date swipes, switches, completion and confirm actions. Curved time text uses Space Mono.

## 0.8.0 · OLED redesign

- Replaced the plum and coral palette with true black, neutral greys and a single signal-red accent. Task colours now appear only as rings, labels and dots.
- Adopted native Wear OS structure: curved time text, scroll indicators and an edge button for each screen's main action.
- Replaced the stack of footer buttons on the timeline with round icon controls, drawn as one monoline icon set.
- Settings now use switches and label/value rows instead of buttons that read "X on" or "X off".
- Date and time selection use the Wear date and time pickers instead of repeated ±1 day, hour and minute buttons.
- Now & Next shows a dot-matrix countdown (Doto, SIL OFL) with a progress ring around the screen edge.
- Tiles use the same tokens, with letter-spaced headers.
- Added Robolectric/Roborazzi screenshot tests with synthetic data; reference images are in `docs/screenshots`.

## 0.7.1 · Date swipes

- Swipe left or right across the daily timeline to browse the next or previous day.

## 0.7.0 · Visual redesign

- Rebuilt the day timeline with a connected rail, task-color medallions, a current-time marker and a progress arc on the active task.
- Applied the warm dark palette and action hierarchy to the Inbox, countdown, details, editors, settings and tiles.

## 0.6.0 · Editor, recurring tasks and sync reliability

- Reworked the watch text editor so typing can proceed to review without keeping the keyboard open.
- Added timed task creation, daily/weekly/monthly series, icon selection from Structured and explicit private recurrence controls.
- Added HTTP rate-limit handling and cancellation of reminder jobs that no longer match fresh schedules.

## 0.5.0 · Sync, reminders and task editing

- Added WorkManager sync with an adjustable interval, foreground stale refresh and shared snapshot reuse.
- Added opt-in watch reminders with quiet hours, title privacy, vibration and late-alert limits.
- Added Inbox creation and safe editing of titles, notes, subtasks, colours and Structured start alerts, plus confirmed deletion for eligible tasks.

## 0.4.0 · Task controls

- Added completion, reopening, subtask toggles, time adjustments, date changes and Inbox moves for eligible private tasks.
- Added review, overlap warnings, a fresh conflict check, and read-back confirmation for edits.

## 0.3.0 · Now & Next and tiles

- Added local countdowns, current task progress, free time, overlapping tasks and an in-timeline clock marker.
- Added Now & Next, Today’s Timeline and Up Next tiles with app destinations, freshness and a title privacy toggle.
- Verified physical tile rendering and the Now & Next tap-through on Galaxy Watch 7.

## 0.2.0 · Read-only timeline

- Added task colours, symbol fallbacks, duration and completion display, task details, date browsing and Inbox.
- Added bounded snapshots for offline viewing, freshness and cache clearing on account changes.
- Verified Galaxy Watch 7 token exchange with desktop-assisted consent and direct live Today reads after an app restart and forced token renewal.

## 0.1.0 · Native authentication milestone

- Added a standalone Wear OS app with its own application ID, direct Structured OAuth and MCP, a native Today proof screen, secure credential storage and a renewal check. Added a local watch-browser fallback after the first phone-handoff attempt failed to open the phone browser.
- Preserved Phase 0 as Git checkpoint `f9c6fc1`.

## Phase 0 · 30 November 2026

- Verified independent desktop OAuth and refresh rotation.
- Captured the complete live MCP inventory and redacted reads.
- Verified and cleaned up one approved disposable fixture.
