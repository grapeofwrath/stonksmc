---
title: "LevelledMobs"
---
With [LevelledMobs](https://modrinth.com/plugin/levelledmobs) installed, `levelledmobs-support: auto` turns this on. StonksMC reads LevelledMobs' data and has no code dependency on it.

- Only mobs of the same level stack.
- New mobs wait to be levelled before they merge.
- Labels become text displays above LevelledMobs' nametag.
- Hostile stacks show health after their label, coloured as LevelledMobs' nametag does. It is the health of the stack's living mob, the one a single kill (no Sharpness) takes first.
- Levelled stacks multiply drops, so LevelledMobs' bonus drops and XP count for every kill.

## Settings

Under `levelledmobs` in the [defaults](stacking-settings.md#defaults) or [`mobs.yml`](per-mob-settings.md).

| Key | Default | Meaning |
|---|---|---|
| `level-tolerance` | `0` | Levels may differ by this much and still merge |
| `wait-ticks` | `20` | Ticks to wait for a level before a new mob may merge |
| `drops-mode` | `multiply` | Drops mode for levelled mobs |
| `show-health` | `hostile` | Levelled stacks that show health: `hostile`, `all` or `none` |
| `health-format` | `" <health_color><health_rounded></health_color><white>ꓧꓑ</white>"` | Added after the label. Takes the [label placeholders](stacking-settings.md#label) |
| `health-tier-size` | `25` | Health per colour of `<health_color>` (LevelledMobs' health-indicator `scale` × `max`) |
| `health-colors` | LevelledMobs' tier colours | `<health_color>` colours, lowest tier first |

Tested with LevelledMobs 4.5.3.2.
