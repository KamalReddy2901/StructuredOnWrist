# Data model

Phase 1 displays the response date and task titles with scheduled time or all-day status. Expanded fields are defined in [MCP-INVENTORY.json](MCP-INVENTORY.json), and redacted live examples are in [READ-EVIDENCE.json](READ-EVIDENCE.json).

For the timeline model, preserve ordinary task UUIDs and use recurring series UUID plus occurrence day when an occurrence has a null task ID. Keep title, note, day, time, task and query zones, duration, completion and creation timestamps, colour, symbol, subtasks, alerts, import/sharing flags, energy and ordering where relevant. Avoid keeping opaque metadata or identities that the UI does not use.

`day` is a local calendar date. `start_time` is fractional hours from midnight and can cross a date boundary. `duration` is minutes. Derive elapsed end time from the start instant and duration. Values in a requested zone must be interpreted in that zone once. Preserve an explicit source task zone for display or validated edits when supplied. An unset task timezone can represent a floating time. Test DST gaps and overlaps, cross-midnight values and device timezone changes.

Classify inbox from `is_in_inbox` and all-day from `is_all_day` before interpreting times. `completed_at` determines completion regardless of clock time. Cache day/inbox snapshots by account and day/zone with last successful refresh. Room or a lightweight bounded snapshot store is sufficient for the planned read-only rollout.
