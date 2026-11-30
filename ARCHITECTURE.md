# Architecture

The `wear` module is a standalone Kotlin and Wear Compose Material 3 application. Its stable application ID is `app.structuredonwrist`, with callback `https://wear.googleapis.com/3p_auth/app.structuredonwrist`. The debug build is installed over wireless ADB on Galaxy Watch 7.

- `StructuredOAuth` discovers and validates the OAuth endpoints, registers the watch as a public client, manages PKCE and state, and serializes access-token refresh.
- `CredentialStore` stores an atomic encrypted record in app-private, excluded-from-backup storage. Android Keystore controls its AES key.
- `RemoteAuthClient` requests authorization in the paired phone's browser and delivers the response to the watch. Exchange and planner HTTPS go directly from the watch. If phone handoff times out, the watch can launch its external browser and use a registered IPv4 loopback callback.
- `Wire` handles bounded HTTPS connections, normal TLS validation, JSON and the MCP HTTP event-stream response representation. `StructuredMcp` negotiates the protocol and requests today's schedule.
- Wear Compose presents Today, day navigation, Inbox, task detail, settings, freshness and a manual renewal check.

The app-scoped planner repository coordinates day and inbox reads and a bounded app-private snapshot cache. Task actions use a fresh source read, review of timing and overlaps, a second preflight, a targeted write, and a read-back. Uncertain writes are reconciled without automatic replay. Structured exposes no conditional write, so a remote edit between preflight and submission remains possible. Authentication and refresh are shared across app consumers. The Galaxy Watch verified on-device code exchange, Today, process restart and forced renewal with desktop-assisted consent. Ordinary phone and watch-browser onboarding require more device testing. Tile providers read only local snapshots and use ProtoLayout time expressions and bounded timeline entries for countdowns and task transitions. Visible app screens use the local clock. WorkManager handles connected periodic refresh and local reminder scheduling. Reminders are opt-in and revalidate time, task state, freshness and quiet hours before delivery. Android may defer scheduled work. The phone-companion fallback would handle OAuth and MCP on Android and send scoped snapshots over Wear OS Data Layer. Hosting requires a supported need and explicit product review.

[Wear OS authentication](https://developer.android.com/training/wearables/apps/auth-wear) · [Wear OS Data Layer](https://developer.android.com/training/wearables/data/overview)

[Tile updates and timeline entries](https://developer.android.com/training/wearables/tiles/update) · [Tile interactions](https://developer.android.com/training/wearables/tiles/interactions)
