# Testing

Run `./gradlew :wear:testDebugUnitTest :wear:assembleDebug` with the Android SDK configured. Unit tests use synthetic examples with the shapes observed in Phase 0.

## Galaxy Watch 7 acceptance

1. Install the debug APK over the watch's current wireless ADB endpoint. Launch Structured on Wrist.
2. Tap Connect Structured and approve access in the paired phone's browser. If the handoff fails, record the status and try **Use watch browser**. After consent, return to the app. The watch must show Today's actual schedule.
3. Force-stop and reopen the app without clearing data. Today should load again.
4. Tap Test renewal, then check that the display reports Session renewed along with Today's schedule.
5. Record the physical approval, results and failure conditions using only redacted status labels. Keep device reboot and background validation separate.

For read-only UI acceptance, test specified-day navigation, details, aliases and recurrence, offline cache and an empty day. Add fixture coverage for IDs, named and hexadecimal colours, unknown icons, timezone and DST boundaries, cross-midnight tasks, overlaps, timestamps and truncation.

For write and reminder phases, use approved private disposable fixtures and clean up. Test stale-state and uncertain mutations, declined notification permission, quiet hours, device restart, duplicate prevention and measured battery behaviour before release.

### Desktop-assisted device diagnosis

The debug build can start a watch-generated loopback flow with the `adb_browser_sign_in` Boolean extra. It keeps the screen on during the attempt and exposes the authorization request temporarily in app-private cache for the paired Mac's `run-as` command. Only the authorization request URL with its challenge is available there. The watch retains the verifier and exchanges the returned code.

Forward Mac TCP port 48765 to the watch's TCP port 48765 with `adb forward --no-rebind tcp:48765 tcp:48765`. Confirm a local HTTP probe receives the watch's response before opening the authorization in the browser. Keep the watch foreground and verify the forward remains present before submitting consent. Remove the forward afterwards. This is a debug diagnostic for exchange and data access. Device acceptance for ordinary phone handoff is tracked separately.

## Physical results · 30 November 2026

- Galaxy Watch 7 (SM-L315F, API 36, 480 × 480). Installed 0.1.0, then upgraded in place to 0.2.0 and 0.3.0.
- Verified on-watch OAuth callback validation, HTTPS token exchange, live Today, process restart and forced renewal after desktop-assisted consent. Usual phone-assisted and watch-browser onboarding still need verification. Debug browser callbacks were closed and the Mac port forward was removed.
- Verified live Today cards, next-day browsing, task details and Inbox on the device. A cache-only debug start restored Today without contacting the MCP endpoint.
- Verified the in-app Now & Next free-time countdown. Installed the Now & Next tile and verified cached content, freshness and tap-through to the watch app. Today's Timeline and Up Next also rendered with cache freshness on the physical carousel. The two temporary test entries were removed after inspection.
- Synthetic tests cover state and callback validation, MCP content selection, task and inbox parsing, cache projection, recurrence identity, cross-midnight and DST timing, overlap and clock boundaries.
- Still required for a stable release are production-only onboarding, background and battery tests, reminder delivery, device reboot recovery, and separately approved live mutation checks.

## Task-controls validation · 30 November 2026

- Verified completion, reopening, a 10-minute delay, a 15-minute extension, subtask completion and reopening, next-day rescheduling, and moving a task to and from Inbox on Galaxy Watch 7. A separate MCP read confirmed each result. Structured Web showed the approved test fixture during the run.
- Synthetic tests cover private-task eligibility, targeted tool arguments, timezone and midnight boundaries, overlap conflicts and lost write responses.
- Deleted the disposable fixture and confirmed its absence in the timeline and Inbox. The final 0.4.0 APK passed all 24 unit tests and Android lint. Installed the final 0.4.0 APK over the tested build and verified that the authenticated timeline still loaded.

## Sync and editing validation · 30 November 2026

- Android JobScheduler started the app’s WorkManager job, and WorkManager reported a successful planner sync on Galaxy Watch 7.
- Created and renamed one approved disposable Inbox fixture on the watch. Device automation could not finish the note-entry interaction, so note editing, adding a subtask and watch-driven deletion remain unverified end to end. Deleted the fixture through the documented MCP tool and verified its absence in Inbox. Existing tasks were untouched.
- The 29 automated checks cover the existing task controls, targeted edit and deletion semantics, stable recurring reminder keys, schedule changes, completed or hidden tasks, quiet hours, and expiry. Android lint and APK assembly passed.
- Notification delivery with device permission granted, battery use, watch reboot, and sign-in without the developer bridge remain open device checks.
- Installed the final 0.5.0 APK in place and verified that the authenticated timeline loaded.

## Editor, recurrence and reminder device checks

- Verified note entry, adding a subtask, and watch-driven deletion on an approved disposable task after replacing the editor layout. A fresh Structured read confirmed fixture cleanup.
- Created a bounded weekly series on the Galaxy Watch 7. A separate Structured read verified the series and its occurrences.
- Verified Android posted the scheduled notification for that specific disposable occurrence. Original reminder settings and notification permission were restored after the test.
- Synthetic tests cover recurrence arguments and deletion scopes, one-off creation parameters, and HTTP Retry-After values.
- On the installed 0.6.0 build, verified recurring completion and reopening on a disposable series. Deleting one occurrence preserved all four later occurrences. Deleting the remaining series from the watch subsequently cleared it, confirmed by a fresh MCP read.
- The final build passed 34 automated tests, Android lint and APK assembly. Series rescheduling/detachment, arbitrary server-alert editing, reboot/battery testing, and clean non-debug onboarding remain outside these verified results.
- Created a timed one-off from the day view and deleted it from the watch. On a separate disposable task, chose an icon from Structured's Office catalogue and independently verified the saved icon. Fresh reads confirmed cleanup of both tasks.

## Visual redesign · 0.7.0

- Captured the redesigned timeline, task detail and Now & Next on Galaxy Watch 7 with synthetic tasks. Reviewed the current-time marker, task completion, countdown, title hierarchy and circular layout. The screenshot fixture was removed from the delivered build.
- Installed 0.7.0 in place on Galaxy Watch 7 and checked that the authenticated timeline reached its current-time marker. The live Now & Next screen showed an in-progress activity during the device smoke test. All 34 unit tests, Android lint and debug APK assembly passed.
- Tile visuals were built and linted. Physical carousel rendering and enlarged-text and rotary acceptance remain open for this redesign.

## Date swipes · 0.7.1

- Installed on Galaxy Watch 7 and verified swipes from Today to both adjacent dates and back. Vertical scrolling on yesterday's timeline kept the selected date.
- All 34 unit tests, Android lint and debug APK assembly passed.
