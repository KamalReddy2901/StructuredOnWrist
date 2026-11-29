# Architecture

The `wear` module is a standalone Kotlin and Wear Compose Material 3 application. Its stable application ID is `app.structuredonwrist`, with callback `https://wear.googleapis.com/3p_auth/app.structuredonwrist`. The debug build is installed over wireless ADB on Galaxy Watch 7.

- `StructuredOAuth` discovers and validates the OAuth endpoints, registers the watch as a public client, manages PKCE and state, and serializes access-token refresh.
- `CredentialStore` stores an atomic encrypted record in app-private, excluded-from-backup storage. Android Keystore controls its AES key.
- `RemoteAuthClient` requests authorization in the paired phone's browser and delivers the response to the watch. Exchange and planner HTTPS go directly from the watch. If phone handoff times out, the watch can launch its external browser and use a registered IPv4 loopback callback.
- `Wire` handles bounded HTTPS connections, normal TLS validation, JSON and the MCP HTTP event-stream response representation. `StructuredMcp` negotiates the protocol and requests today's schedule.
- Wear Compose presents connection state, a minimal Today list and a manual renewal check for Phase 1.

Once physical authentication passes, a repository will coordinate read-only day and inbox requests, app-private cache, and display freshness. WorkManager, tiles and notifications follow their acceptance gates. The phone-companion fallback would handle OAuth and MCP on Android and send scoped snapshots over Wear OS Data Layer. Hosting requires a supported need and explicit product review.

[Wear OS authentication](https://developer.android.com/training/wearables/apps/auth-wear) · [Wear OS Data Layer](https://developer.android.com/training/wearables/data/overview)
