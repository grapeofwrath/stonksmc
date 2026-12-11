---
title: "Commands"
---
| Command | Does | Permission |
|---|---|---|
| `/stonks reload` | Applies edited `config.yml` and `mobs.yml` | `stonksmc.reload` |
| `/stonks stack info` | Shows the stack you're looking at: size, max, spawn reason, AI, and any breeding cooldown | `stonksmc.stack.info` |
| Middle-click a mob holding any hoe | Shows the same as `/stonks stack info` | `stonksmc.stack.inspect` |
| `/stonks stack merge [radius]` | Merges alike mobs within the radius (default 10) | `stonksmc.stack.admin` |
| `/stonks stack split [radius]` | Splits stacks within the radius back into single mobs (default 10, at most 500 mobs) | `stonksmc.stack.admin` |

`stonksmc.stack.inspect` defaults to everyone. The rest default to op.
