# Repository guidance

- Follow the staged milestones in [ROADMAP.md](ROADMAP.md). The Galaxy Watch 7 is the device acceptance target.
- Keep the Phase 0 Node CLI, its authentication implementation, `MCP-INVENTORY.json` and `READ-EVIDENCE.json` available. Native development lives under `wear/`.
- Use Structured's documented MCP and OAuth APIs. Verify arguments against the checked-in inventory and check official docs for dependency and platform changes.
- Read [PRODUCT.md](PRODUCT.md), [ARCHITECTURE.md](ARCHITECTURE.md), [SECURITY.md](SECURITY.md) and [TESTING.md](TESTING.md) before feature work.
- Checkpoint stable work before major changes. Build, test, and install incremental versions on the physical watch when reachable. Update the changelog and verified milestone status.
- Keep secrets and raw authenticated planner data out of logs, test fixtures and Git. Use synthetic data in automation. Obtain user approval before live mutation tests, use a disposable fixture, and verify cleanup.
- Ask for interactive authentication, physical-device steps, material product decisions, sensitive permissions or new infrastructure when required.
