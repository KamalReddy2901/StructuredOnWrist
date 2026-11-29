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
