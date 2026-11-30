# Structured on Wrist

An unofficial standalone Wear OS companion for Structured. Build 0.6.0 provides Today, date browsing, Inbox, task details, cached viewing, Now & Next tiles and task controls for eligible private tasks. Open a task to review and apply changes. On-watch exchange, live reads and renewal succeeded on Galaxy Watch 7 using desktop-assisted consent for development. Regular phone and watch-browser onboarding remain under test. See the [roadmap](ROADMAP.md), [architecture](ARCHITECTURE.md) and [device test checklist](TESTING.md).

## Build and install

Use JDK 17 or newer with Android SDK 37.0 and Build Tools 36.0.0. The Gradle wrapper pins 9.4.1.

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew :wear:testDebugUnitTest :wear:assembleDebug
"$ANDROID_HOME/platform-tools/adb" devices
"$ANDROID_HOME/platform-tools/adb" install -r wear/build/outputs/apk/debug/wear-debug.apk
```

Open Structured on Wrist, tap **Connect Structured**, and complete authorization in the paired Android phone's browser. If the phone browser fails to open, tap **Use watch browser** and complete consent in the external browser on the watch. **Test renewal** is a milestone diagnostic. Install updates with `-r` to retain the local grant.

## Tiles

Add **Now & Next**, **Today’s Timeline** or **Up Next** from the Wear OS tile carousel. Tiles show the last available snapshot. Refresh Today in the app for new Structured data. Settings can hide task titles on tiles.

## Sync, reminders and editing

Settings changes the background sync interval between 30, 60 and 120 minutes or turns it off. Android schedules this work around network and power conditions. The worker refreshes Today and tomorrow and updates the tiles from the local snapshots.

Watch reminders are opt-in. Use Settings to enable start, advance, near-end, end or transition reminders and choose quiet hours, title privacy and vibration. These notifications are separate from Structured alerts, so turn off watch reminders if Structured already mirrors alerts to the watch. Delivery is best-effort.

Use **New task** in Inbox or **New timed task** on a day. **New repeating task** lets eligible Structured accounts create a daily, weekly or monthly schedule. Weekly series repeat on the selected start weekday. Eligible private tasks can also be renamed, annotated, recoloured and deleted, with icons loaded from Structured. Private recurring occurrences support completion, reopening, and explicit deletion scopes for this occurrence, this date onward, or the entire series. Structured start-alert changes show a preview because they replace the task’s existing Structured alerts.

## Phase 0 desktop probe

A macOS command-line probe for Structured's public MCP endpoint. See [FEASIBILITY.md](FEASIBILITY.md) for experiment results, [MCP-INVENTORY.json](MCP-INVENTORY.json) for the complete schema inventory, [READ-EVIDENCE.json](READ-EVIDENCE.json) for redacted response structures and [HANDOFF.md](HANDOFF.md) for the production design brief.

Requires Node.js 22 or later and access to the macOS login Keychain.

```sh
npm ci
npm run check
node probe.mjs discover
STRUCTURED_BROWSER='BrowserOS neo' node probe.mjs login
node probe.mjs inventory
node probe.mjs refresh
node probe.mjs read
```

`login` registers a public OAuth client on first use, listens on `127.0.0.1:48765`, and opens browser consent. Omit `STRUCTURED_BROWSER` to use the macOS default browser. Enter sign-in information and approve in the browser. The callback expires after ten minutes. Client registration and OAuth credentials live in the Keychain item named **Structured on Wrist Phase 0**. The CLI prints protocol and token-lifecycle metadata.

`inventory` can run in a fresh process and renews a stored access token near expiry. `refresh` forces refresh before inventory. `read` reports redacted structures and timings for today, tomorrow, a seven-day range, historical dates and inbox, plus checks for imported records and truncation. It defaults to `Asia/Kolkata`; set `STRUCTURED_TIMEZONE` to change the IANA display zone. Run commands serially, especially while refreshing the grant.

The explicit `disposable-test` command creates and modifies one private labelled task. Run it only with account-owner approval, verify the result in the official app, then run `disposable-cleanup` to delete it and check absence. The fixture UUID is stored in a mode-0600 checkpoint in `~/Library/Caches`, outside the repository. A pending checkpoint prevents blind retries if the network fails during creation.
