# Security and privacy

The app uses HTTPS with platform certificate validation and disables network redirects for API requests and cleartext transport. Discovery starts at Structured's protected resource. Authorization endpoints are checked against the discovered issuer. Public client registration uses the app's package callback and, for direct watch-browser sign-in, a fixed IPv4 loopback redirect. Authorization uses S256 PKCE and state. The loopback listener is temporary, checks the local Host and callback path, and accepts only the matching state. Validate the exact callback origin and path, one matching state value, and one authorization code before exchange. Pending credentials are kept in memory during the phone handoff.

OAuth credentials are stored in a single atomic AES-GCM encrypted record in the watch's no-backup directory. The key is Android Keystore-backed. Sign-out removes the local grant, key, in-memory schedule and bounded planner snapshots. Before completing a new sign-in, the app clears prior planner snapshots. Queues and reminders are later milestones. An issuer-supported remote grant revocation path remains to be identified for this public client. Serialized refresh handles token rotation and rejected grants require sign-in.

Keep device diagnostics limited to connection and operation success. Never copy production schedules, notes, credentials, callback URLs or identity data into Git or logs. Disable backup for the app. Keep future cache and reminders account-scoped and allow private presentation on tiles and notifications.

Tiles use a local-only snapshot and can hide task titles from Settings. The app requests tile updates on current-day refresh and sign-out.
