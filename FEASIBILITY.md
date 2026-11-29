# Structured on Wrist · Phase 0

**30 November 2026. The Structured MCP integration is feasible.** An independent public client can sign in, renew authorization without browser interaction, read live planner data, and create, edit and delete a disposable task in Structured. A standalone Galaxy Watch 7 app is promising. Structured accepted its Wear OS callback at registration, and the device handoff remains the next test. Structured remains the system of record.

## 1. OAuth and authentication lifecycle

| Check | Result |
| --- | --- |
| Discovery | Both live discovery documents returned HTTP 200. An unauthenticated MCP initialize returned HTTP 401 and a Bearer challenge pointing to the resource-specific metadata path, which returned the same resource and issuer. The resource advertises `email`. The issuer advertises DCR, authorization code and refresh grants, public clients and S256. |
| Independent registration | **Verified.** Supabase returned HTTP 201 and an independent client ID with `token_endpoint_auth_method: none` and `http://127.0.0.1:48765/oauth/callback`. The reusable client retains its registration in macOS Keychain. An earlier standalone probe also registered successfully and discarded its response. |
| Browser consent and authenticated MCP | **Verified.** Structured Cloud sign-in and consent completed in BrowserOS neo. The local client validated state, exchanged the authorization code with PKCE S256 using only `email`, then initialized MCP and read the tool inventory. |
| Token lifetime and issuance | **Verified.** The code exchange returned a bearer access token with `expires_in: 3600` and a refresh token. |
| Refresh and rotation | **Verified.** A separate CLI process loaded the credentials from Keychain, forced a refresh, received a different refresh token and another 3,600-second access token, and successfully initialized MCP. A later process reused the resulting grant for authenticated reads and writes without browser interaction. |
| Restart and unattended operation | **Verified on the running Mac** with separate CLI processes and the login Keychain available. Device reboot, a locked Keychain, and Android/Wear OS scheduled background execution remain untested. |
| Expired or revoked grant | The unauthenticated endpoint returned 401. The probe refreshes within 30 seconds of scheduled expiry or once after an initialization 401, and reports when reauthorization is required. Supabase documents refresh token invalidation and renewed consent after grant revocation. Structured-specific expired or revoked token behaviour and revocation propagation remain untested. [Supabase OAuth 2.1 flows](https://supabase.com/docs/guides/auth/oauth-server/oauth-flows) |
| Native callback registration | **Verified at DCR.** The issuer returned HTTP 201 and echoed `https://wear.googleapis.com/3p_auth/app.structuredonwrist.phase0` for a separate public client. This was a registration-only probe for a provisional package name. Browser consent, code return and token exchange from the watch remain untested. |

Sources: [Structured connection guide](https://help.structured.app/en/articles/9871042), [protected-resource metadata](https://mcp.structured.app/.well-known/oauth-protected-resource/mcp), [authorization-server metadata](https://zgfbpcdjhiakkczmfldk.supabase.co/.well-known/oauth-authorization-server/auth/v1).

## 2. MCP tools, schemas and capabilities

The official MCP TypeScript SDK 2.4.0 initialized Streamable HTTP and negotiated protocol **2025-11-25**. Structured identified itself as server **2.13.2**. The SDK followed tool-list cursors to completion and returned **20 tools**, each with input and output schemas. The complete response inventory, including schema constraints, annotations, server instructions and resource URIs, is in [MCP-INVENTORY.json](MCP-INVENTORY.json). Required top-level inputs are marked with an asterisk below. The JSON includes conditional requirements.

| Tool | Input parameters |
| --- | --- |
| `get_account` | None |
| `get_supported_symbols` | `category*` |
| `get_today` | `timezone*` |
| `get_tasks_for_day` | `day*`, `timezone*` |
| `list_connections` | None |
| `get_shared_timeline` | `connection_id*`, `day*`, `timezone*` |
| `list_tasks` | `day_from`, `day_to`, `timezone`, `is_completed`, `is_imported`, `title_contains`, `limit` |
| `get_inbox` | None |
| `create_task` | `title*`, `note`, `symbol*`, `color`, `day`, `start_time`, `duration`, `is_all_day`, `timezone`, `energy_level`, `subtasks`, `alerts`, `alert_sound` |
| `create_recurring_task` | `title*`, `day*`, `recurring_type*`, `interval`, `end_day`, `weekdays`, `note`, `symbol*`, `color`, `start_time`, `duration`, `is_all_day`, `timezone`, `energy_level`, `subtasks`, `alerts`, `alert_sound` |
| `edit_subtasks` | `id`, `recurring_id`, `day`, `update_action`, `operations*` |
| `update_task` | `id`, `recurring_id`, `update_action`, `title`, `note`, `symbol`, `color`, `day`, `new_day`, `start_time`, `duration`, `is_all_day`, `is_in_inbox`, `is_completed`, `order_index`, `energy_level`, `timezone`, `recurring_type`, `interval`, `end_day`, `weekdays`, `subtasks`, `alerts`, `alert_sound` |
| `complete_task` | `id`, `recurring_id`, `day` |
| `delete_task` | `id`, `confirmation_title`, `recurring_id`, `delete_scope`, `day`, `for_everyone` |
| `update_connection_permissions` | `connection_id*`, `can_share_tasks_with_you`, `you_share_timeline` |
| `remove_connection` | `connection_id*` |
| `share_task` | `task_id`, `recurring_id`, `scope`, `day`, `connection_ids*` |
| `get_task_participants` | `task_id`, `recurring_id` |
| `remove_task_participants` | `task_id`, `recurring_id`, `scope`, `day`, `participant_ids`, `all_others` |
| `leave_shared_task` | `task_id`, `recurring_id`, `scope`, `day` |

The server advertises `tools.listChanged` and `resources.listChanged`. It returned five resources: a general symbol catalogue, two day/inbox MCP App resources, and their two legacy aliases. It also returned two cached widget resource templates. The symbol catalogue was read successfully as `text/plain`. Use `get_supported_symbols` to choose assignable icons because the catalogue can include icons outside the account's plan. Prompts and resource subscriptions were absent from the negotiated capabilities. An HTTP GET during the bounded probe responded with `application/json`. No change notifications arrived during inventory. Tools and resources list changes refer to the inventory, and task-change events have no advertised interface.

## 3. Reads and response shapes

| Experiment | Observed result |
| --- | --- |
| Today and tomorrow | `get_today(timezone)` and `get_tasks_for_day(day, timezone)` both returned nonempty timelines, echoed the requested calendar day and IANA zone, and included `structuredContent` plus plain text. |
| Seven calendar days | `list_tasks(day_from, day_to, timezone, limit: 200)` returned tasks and an exact `recurring_range`, with `truncated: false`, for both today through day six and tomorrow through day seven. |
| Historical schedule | The preceding seven calendar days returned tasks, an exact `recurring_range` and `truncated: false`. |
| Inbox | `get_inbox()` returned `view`, `accent_color` and task records. Inbox task dates can be null. One observed inbox record had a numeric start field despite having no date, so use `is_in_inbox` for classification. |
| Task detail | List results include task notes, completion, dates, timing, colours, symbols, subtasks, alerts, timezone, metadata and import references when available. There is no dedicated task-by-ID read. |
| Imported filter | `list_tasks(is_imported: true)` succeeded and returned an empty sample. Imported task payloads remain unverified. |
| Truncation | Setting `limit: 1` returned `truncated: true` and a text explanation. Schema default is 50, range 1–200, maximum date span 3,660 days, with no task cursor or offset. Narrow the date windows when truncated. A single overfull day may require the day-specific tool and a separate completeness check. |

Use `structuredContent` for the native UI. Depending on the call and result, the separate MCP `content` array included plain text, JSON serialized as text, or both. [Redacted reads and timing evidence](READ-EVIDENCE.json)

### Field semantics

- **Identity.** Ordinary tasks have UUIDs. A read-back after editing the disposable task preserved the same UUID. Recurring instances were observed with `id: null`, a UUID `recurring_id`, and `day`. Use the series-and-occurrence-day pair for display identity and the documented recurring write parameters. Scope changes can return a new ID.
- **Dates and times.** `day` is a `YYYY-MM-DD` calendar date and `start_time` is hours from midnight, including fractional hours. `duration` is minutes. There is no separate end-time field. Derive it with the task's date and zone, and test cross-midnight and daylight-saving boundaries. Task timezone can be null. Day queries require an IANA zone. A range read of the same disposable UUID at 20:00 Asia/Kolkata returned 14:30 in UTC, confirming conversion for an explicitly zoned task. Account-wide timezone is absent from the account tool schema.
- **Completion and creation.** `completed_at` is a timestamp or null, with ISO 8601 offsets observed. `created_at` was observed on an inbox task. The schema allows legacy subtask completion timestamps without an offset.
- **Presentation.** Both named and hex task colour values were observed. Icons are Structured symbol codes. Use an app-owned glyph mapping with a fallback for unknown codes. Nested subtasks have their own IDs, titles and completion timestamps. Alerts are arrays, with allowance and sound options limited by plan. A silent start reminder was configured on the disposable task.
- **Privacy and provenance.** List responses may carry free-text notes, arbitrary metadata, shared participant information and external import references. The evidence file substitutes format markers for values and excludes personal task content and IDs.

## 4. Feature capability matrix

**Verified** means observed in an authenticated response or completed operation. **Partially supported** means the schema exposes the feature while some behaviour or payload remains unverified. **Unsupported** means the negotiated surface has no dedicated feature. **Untested** applies to behaviours pending execution.

| Feature | Status | Evidence |
| --- | --- | --- |
| Today, tomorrow, seven days | Verified | Successful live day and range reads. |
| Arbitrary date ranges, historical schedules, future schedules | Verified | Explicit past and future dates. Range and page-size limits apply. |
| Inbox, all-day and recurring tasks | Verified | All three appeared in live reads. |
| Task details | Partially supported | Expanded task records in lists. No by-ID getter. |
| Stable task IDs and recurring occurrence identity | Verified | One ordinary UUID persisted across edit and read-back. Recurring responses included series UUID and occurrence day. |
| Completion state | Verified | Read timestamps and disposable complete/reopen. |
| Colours and icons | Verified | Both read, colour changed successfully. |
| Start, end and duration | Partially supported | Start and duration verified. End time is derived. |
| Notes, descriptions and subtasks | Verified | Live notes and nested disposable subtask. |
| Alerts and reminders | Verified | A silent start alert was written and read back from the mutation. Device notification delivery untested. |
| Create, rename, reschedule and change duration | Verified | Disposable task only. |
| Complete and reopen | Verified | `complete_task`, then `update_task(is_completed: false)`. |
| Duplicate | Unsupported as a dedicated operation | Creating a copy would require an explicit read and create workflow. |
| Delete | Verified | MCP returned `deleted`. A fresh timeline query confirmed absence. |
| Recurrence exceptions | Partially supported | Schema exposes detachment, future split and series changes. No recurrence mutation was performed. |
| Imported calendar events | Partially supported | Recognized by schema and accepted filter. Result was empty. |
| Account timezone | Unsupported as an account attribute | Supply an IANA display timezone and honor per-task timezone. |
| Real-time task change notifications | Unsupported in the negotiated surface | Tool/resource inventory hints are advertised. Task subscriptions and delivery were absent from the observed interface. |

## 5. Approved disposable write test

The approved private fixture was created with a supported symbol and alerts disabled, then renamed and moved to today at 20:00 local time. Duration changed from 15 to 25 minutes and the colour changed. Completion returned a timestamp and reopening cleared it. A nested subtask and a silent start reminder were added. Fresh range reads in Asia/Kolkata and UTC confirmed the final task by UUID and verified time conversion. The user confirmed the renamed task, rescheduled time, duration and subtask in the official Structured app. MCP then returned `deleted` for the fixture and a fresh read confirmed that it was absent. The client removed the local cleanup checkpoint. Existing tasks were untouched.

## 6. Sync and performance

Eight sequential authenticated reads in the saved sample took **408–583 ms**, median **461 ms**. Separately observed initializations took roughly **0.94–1.35 s**. These are single-Mac observations. The server issued no MCP session ID. Multiple runs initialized successfully with the persistent OAuth grant, so design around fresh connections after process restart.

The public guide specifies no MCP polling allowance, and the bounded inventory sample exposed no rate-limit headers. Use a small date window, a cached snapshot with a last-updated time, a refresh at app open or user request, and backoff for transient failures or HTTP 429 if encountered. Measure a low-frequency periodic sync on the device before relying on background freshness. Android WorkManager periodic jobs have a 15-minute minimum interval and execution can be delayed by constraints or power management. [Structured connection guide](https://help.structured.app/en/articles/9871042), [WorkManager scheduling](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)

## 7. Wear OS architecture

| Option | Phase 0 assessment |
| --- | --- |
| **A. Standalone watch with phone-assisted sign-in** | **Preferred.** The issuer accepted the candidate package-specific Wear callback. AndroidX `RemoteAuthClient` can open the paired phone browser and deliver the authorization code to the watch. Keep state and the verifier on the watch, validate the callback there, and exchange and renew directly from the watch using app-private Keystore-backed credential storage. After onboarding, storage and requests can stay on the watch over available connectivity. Verify the actual callback, state round trip, bearer exchange, restart and background refresh on Galaxy Watch 7 first. |
| **B. Android companion plus Wear OS Data Layer** | Fallback if the watch handoff fails or direct networking is unsuitable on the device. The phone handles OAuth and MCP over a supported native redirect, stores credentials, and sends a bounded snapshot and freshness timestamp to the watch. Test phone browser sign-in, paired delivery and stale/offline behaviour. |
| **C. Authorized intermediary** | Revisit only if a supported flow requires one and Structured allows it. It would add hosting, a larger credential boundary and responsibility for schedule data. Current evidence supports proceeding without one. |

Sources: [Wear OS authentication](https://developer.android.com/training/wearables/apps/auth-wear), [Wear OS Data Layer](https://developer.android.com/training/wearables/data/overview), [OAuth for native apps](https://www.rfc-editor.org/rfc/rfc8252).

## 8. Production candidates and remaining work

Start with Today, an Up Next tile using dated tasks and completion state, an inbox list, and task details. Add completion/reopen for private non-recurring tasks after validating stale-state and write retries. Shared edits can affect other participants. Recurring and imported tasks have distinct identity and mutation rules and should be exercised before offering edits for them. Tiles should show cached freshness and handle missing data.

The outstanding checks are browser-to-watch handoff and renewal on Galaxy Watch 7, unattended mobile sync and battery use, and Structured-specific recovery after expiry or revocation. No production app was implemented.

## Phase 1 checkpoint · Galaxy Watch 7

The watch reported Android API 36, a 480 × 480 physical screen and Asia/Kolkata. The native app installed and launched over wireless ADB. On the initial phone-assisted attempt, the watch registered its production callback and bound to the Wear OS authorization service. The paired phone did not display the browser and the watch received no response during observation. The source and installed APK now also offer direct watch-browser sign-in through an IPv4 loopback callback. The issuer rejected a separate private-use URI scheme probe with HTTP 400 `validation_failed`. Direct phone handoff and direct watch-browser onboarding remain unverified.

The watch browser opened, but the app had no saved grant when reopened after that attempt. In a separate debug run, BrowserOS neo reached the consent redirect from the watch-generated request. Delivery failed when wireless ADB went offline and its localhost forward disappeared. After fresh pairing and reconnection, a new consent flow reached the forwarded watch listener. The browser showed a rejected request, then delivering the same active consent callback to the verified loopback listener succeeded. The watch validated state, exchanged the authorization code over HTTPS, and displayed Today with live task rows. Force-stopping and reopening the activity restored the grant and reloaded Today. The on-watch renewal control then renewed the grant and re-read Today without a browser. The temporary desktop-browser path is a debug-only diagnostic. Production onboarding without ADB still needs an end-to-end test.
