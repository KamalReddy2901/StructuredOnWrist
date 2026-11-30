# Structured on Wrist

An unofficial, standalone Wear OS app for the [Structured](https://structured.app) day planner. It shows your day as a round timeline on the Galaxy Watch 7, keeps working offline from a local snapshot, and lets you complete, edit and create tasks without your phone.

![Timeline, Now, task detail, date browsing, Inbox, Settings, pickers and dialogs (demo data)](docs/screenshots/overview.png)

## Features

- **Today timeline** with free time between tasks, a live NOW marker and a Doto dot-matrix countdown for the current task
- **Date browsing** by swiping sideways or with the date picker, plus the **Inbox**
- **Task controls**: complete, reopen, rename, add notes, recolour, delay, delete, and create timed, inbox or repeating tasks (with clear scopes for recurring ones)
- **Tiles**: Now & Next, Today's Timeline, Up Next
- **Complication**: Now / Next for any watch face that takes short or long text
- **Background sync** every 30, 60 or 120 minutes, with optional watch reminders, quiet hours and title privacy
- Nothing OS 5.0 design shared with CraftOnWrist: true black, Geist and Geist Mono, one red accent

Current version: 0.11.0. On-watch sign-in, live reads and token renewal work on a Galaxy Watch 7. Phone-browser onboarding is still under test. See the [roadmap](ROADMAP.md), [architecture](ARCHITECTURE.md), [design system](DESIGN_SYSTEM.md) and [device test checklist](TESTING.md).

## Tech stack

Kotlin, Jetpack Compose for Wear OS (Material 3 1.7.2), Wear Tiles, complication data source, WorkManager, OAuth against Structured's public MCP endpoint, Robolectric + Roborazzi screenshot tests (`docs/screenshots`). Single `wear` module, AGP 9.2, Gradle 9.4.1, compileSdk 37.

## Build and install

Use JDK 17 or newer with Android SDK 37.0 and Build Tools 36.0.0. The Gradle wrapper pins 9.4.1.

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew :wear:testDebugUnitTest :wear:assembleDebug
"$ANDROID_HOME/platform-tools/adb" devices
"$ANDROID_HOME/platform-tools/adb" install -r wear/build/outputs/apk/debug/wear-debug.apk
```

Open Structured on Wrist, tap **Connect**, and complete authorization in the paired Android phone's browser. If the phone browser fails to open, tap **Use watch browser** and complete consent in the external browser on the watch. **Test renewal** is a milestone diagnostic. Install updates with `-r` to retain the local grant.

For a Galaxy Watch over Wi-Fi: turn on Developer options (Settings → About watch → Software → tap *Software version* 5 times), enable **ADB debugging** and **Wireless debugging**, then:

```sh
adb pair WATCH_IP:PAIRING_PORT          # enter the 6-digit code
adb connect WATCH_IP:DEBUG_PORT
adb -s WATCH_IP:DEBUG_PORT install -r wear/build/outputs/apk/debug/wear-debug.apk
```

Always update with `install -r`. Uninstalling removes the stored Structured sign-in.

## Tiles and complication

Add **Now & Next**, **Today’s Timeline** or **Up Next** from the Wear OS tile carousel. Tiles show the last available snapshot. Refresh Today in the app for new Structured data. Settings can hide task titles on tiles.

For the complication, long-press a watch face → Customise → pick a slot → **Structured: Now / Next**. It shows the current task with time left, or the next one.

## Sync, reminders and editing

Settings changes the background sync interval between 30, 60 and 120 minutes or turns it off. Android schedules this work around network and power conditions. The worker refreshes Today and tomorrow and updates the tiles from the local snapshots.

Watch reminders are opt-in. Use Settings to enable start, advance, near-end, end or transition reminders and choose quiet hours, title privacy and vibration. These notifications are separate from Structured alerts, so turn off watch reminders if Structured already mirrors alerts to the watch. Delivery is best-effort.

Use **New task** in Inbox or **New timed task** on a day. **New repeating task** lets eligible Structured accounts create a daily, weekly or monthly schedule. Weekly series repeat on the selected start weekday. Eligible private tasks can also be renamed, annotated, recoloured and deleted, with icons loaded from Structured. Private recurring occurrences support completion, reopening, and explicit deletion scopes for this occurrence, this date onward, or the entire series. Structured start-alert changes show a preview because they replace the task’s existing Structured alerts.


## Phase 0 desktop probe (development only)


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
