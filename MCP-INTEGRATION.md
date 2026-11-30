# Structured MCP integration

Use the public Streamable HTTP endpoint, `https://mcp.structured.app/mcp`. Registration, OAuth authorization and token endpoints come from its advertised authorization server metadata. Native sign-in requests the `email` scope only. The issuer rejected the tested private-use scheme with HTTP 400 `validation_failed`. The fallback uses the verified IPv4 loopback redirect type.

The client offers MCP `2025-11-25` and accepts compatible negotiated Streamable HTTP versions it implements. It uses the negotiated protocol and, if issued, the session ID on later requests. Tool results primarily use `structuredContent`. A single text block containing a JSON object can be parsed as a fallback. Plain text is unsuitable for the native schedule. The watch currently calls `get_today(timezone)`.

The exact schemas for 20 tools are in [MCP-INVENTORY.json](MCP-INVENTORY.json). [FEASIBILITY.md](FEASIBILITY.md) records live operation results. `get_tasks_for_day(day, timezone)`, `list_tasks(day_from, day_to, timezone, limit)` and `get_inbox()` cover the planned browsing views. Range reads can truncate at 200 with no cursor. There is no dedicated task-by-ID read, duplicate tool, account timezone or advertised task change subscription.

Keep a bounded refresh window. Treat shared and recurring scopes separately. Mutations with uncertain outcomes must be reconciled against a fresh read before retry. Respect Structured plan limits and use `get_supported_symbols` for assignable symbols.

[Structured MCP guide](https://help.structured.app/en/articles/9871042) · [MCP transport specification](https://modelcontextprotocol.io/specification/2025-11-25/basic/transports)

## Scheduled creation and recurring controls

Timed creation uses `create_task`. Series creation uses `create_recurring_task` with `get_account.limits.recurring_tasks` and an account-assignable symbol. The watch confirms creation by looking up the returned ID in the start day. A weekly draft repeats on its selected start weekday. Creation errors require refreshing before any manual retry.

The watch addresses a private occurrence with `recurring_id` and `day`. Completion uses `complete_task` and reopening uses `update_task(is_completed: false)`. Deletion confirmation distinguishes `delete_scope: this`, `future` (inclusive), and `all`. It requires the expected acknowledgement and a fresh source read. Shared and imported recurring tasks remain read-only. When a task zone differs from the display zone, occurrence controls stay disabled because the displayed day may differ from the recurrence day.
