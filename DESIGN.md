# Structured on Wrist visual design

Structured’s official iPhone preview uses a light canvas, coral date and creation controls, muted timestamps, and a continuous track of task-colored symbols. The Apple Watch preview uses a dark canvas with more compact timing and completion states. The official watch guide explains the timeline, task details and subtasks. [Official previews](https://structured.app/) · [Watch guide](https://help.structured.app/en/articles/331650)

The round Wear OS design uses a deep plum canvas, coral primary actions, and a vertical track of outlined medallions. A short coral marker identifies now. Quiet dots and labels show gaps. Each entry keeps the timing above the title. The ongoing task has a progress arc around its symbol and a remaining-time label. Completed titles use strike-through and a check. Account task colors and locally rendered symbols carry through to details and tiles.

## Tokens

| Role | Value |
| --- | --- |
| Canvas | `#160F16` |
| Raised surface | `#30212D` |
| Primary | `#FFA99F` |
| Text | `#FFF2F6` |
| Secondary text | `#D3BBC7` |
| Timeline rail | `#684556` |

Wear Compose supplies type sizes, scaling at the top and bottom of the circular viewport, and input feedback. Screen headings and task titles use heavier weights. Task rows use a 34 dp medallion beside a bounded two-line title. Action buttons use a 48 dp minimum target. Primary actions are coral, secondary actions sit on plum, and destructive confirmations have a darker red surface. Tile countdowns inherit the coral emphasis and place task names on rounded panels.

Date browsing keeps previous and next controls around the date. Inbox shares task styling, with a disconnected timeline. Task details group scheduling, notes, subtasks and editing. Settings group sync, reminders, tile privacy and account controls.
