---
title: "Stacking settings"
---
In `config.yml` under `stacking`. Apply with `/stonks reload`. The whole file is on [Configuration](configuration.md#default-configyml).

## General

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Mob stacking on or off |
| `worlds.mode`, `worlds.list` | `blacklist`, `[]` | Worlds where mobs stack: every world except the list, or only the list |
| `entity-types.mode`, `entity-types.list` | `blacklist`, bosses, villagers, golems | Mob types that stack, as above |
| `merge-interval` | `40` | Ticks between checks for stacks to merge |
| `max-checks-per-run` | `400` | Most mobs checked per run |
| `chunk-cap-count` | `stacks` | What `chunk-cap` counts: `stacks` or `mobs` |
| `levelledmobs-support` | `auto` | `auto`, `true` or `false`. See [LevelledMobs](levelledmobs.md) |

## Defaults

Everything under `stacking.defaults`. Each can be changed per mob type in [`mobs.yml`](per-mob-settings.md).

| Key | Default | Meaning |
|---|---|---|
| `spawn-reasons` | Natural, bred, spawners, eggs and most others | [Spawn reasons](https://jd.papermc.io/paper/org/bukkit/event/entity/CreatureSpawnEvent.SpawnReason.html) whose mobs stack. Left out: `COMMAND` (`/summon`), `CUSTOM` (other plugins' mobs), `BUCKET`, and built mobs like golems |
| `merge-radius` | `6.0` | Blocks within which mobs merge |
| `max-size` | `50` | Largest stack |
| `min-to-stack` | `2` | Alike mobs needed nearby before a new stack forms |
| `chunk-cap` | `8` | Most stacks (or mobs) of one type per chunk. Spawns past it are cancelled, except bred babies. `0` = no cap |
| `lay-whole-stack` | `true` | A stacked chicken lays one egg per chicken, at most half the stack (rounded up). `false`: lays like one chicken |
| `match-traits` | all `true` | Traits that must match to merge: `age`, `sheep-color`, `sheared`, `villager-profession`, `slime-size`, `variant`, `equipment`, `spawn-reason` (spawner mobs apart from the rest), `level` |
| `max-kills-per-hit` | `0` | Most mobs one death can take. `0` = no cap |
| `enchantments-player-only` | `true` | Enchantment kills only count for players |

### Label

Under `display`.

| Key | Default | Meaning |
|---|---|---|
| `format` | `<yellow>x<size></yellow> <white><type></white><ai>` | [MiniMessage](https://docs.advntr.dev/minimessage/format.html). Placeholders: `<size>`, `<max>`, `<type>`, `<health>`, `<health_rounded>`, `<health_color>`…`</health_color>`, `<max_health>`, `<level>`, `<ai>` |
| `mode` | `auto` | `name` (the mob's name), `text-display` (a label above the mob), or `auto` (text-display with LevelledMobs support) |
| `always-visible` | `true` | Show the name label without looking at the mob |
| `hide-at-size-1` | `true` | No label on single mobs |
| `text-display-offset` | `0.55` | Height of a text-display label above the head |
| `ai-tag` | `" <gray>(idle)</gray>"` | Shown at `<ai>` when the stack's AI is off |

### Deaths

`death-causes` sets how many mobs one death kills, by [damage cause](https://jd.papermc.io/paper/org/bukkit/event/entity/EntityDamageEvent.DamageCause.html): `one`, `all` or a number. `default` covers the rest.

```yaml
death-causes:
  default: one
  FALL: all
  FIRE_TICK: 5
```

`enchantments` adds kills for an enchantment on the killer's weapon: `per-level` extra kills per level, for the listed `causes`.

```yaml
enchantments:
  "minecraft:sharpness":
    per-level: 1
    causes: [ENTITY_ATTACK]
```

### Drops

| Key | Default | Meaning |
|---|---|---|
| `drops.mode` | `loot-table` | `loot-table`: each extra kill rolls the loot table. `multiply`: the first kill's drops, times the kills |
| `drops.max-rolls` | `64` | Most loot-table rolls per death; the rest multiply |

XP is always multiplied.

### Interactions

| Key | Default | Meaning |
|---|---|---|
| `interactions.shear-whole-stack` | `true` | Shears shear the whole stack, one durability per mob. `false`: one mob at a time |
| `interactions.feed-whole-stack` | `true` | Breeding food feeds the whole stack, one item per mob. `false`: one mob at a time |

### AI

| Key | Default | Meaning |
|---|---|---|
| `ai.disable` | `false` | Turn off AI on stacks. They still fall and can be pushed |
| `ai.min-size` | `2` | Smallest stack that goes idle |
| `ai.spawn-reasons` | `[SPAWNER, TRIAL_SPAWNER]` | Only stacks from these spawn reasons go idle |
