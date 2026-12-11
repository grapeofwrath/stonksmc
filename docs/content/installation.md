---
title: "Installation"
---
Requires **Purpur 26.3**. It also runs on Paper, with a warning in the log.

1. Put `stonksmc-*.jar` in `plugins/` and start the server.
2. Optional: edit `plugins/StonksMC/config.yml` and `mobs.yml`, then run `/stonks reload`.

[LevelledMobs](https://modrinth.com/plugin/levelledmobs) is optional. See [LevelledMobs](levelledmobs.md).

## Files

| File | Holds |
|---|---|
| `config.yml` | Plugin settings and the [stacking defaults](stacking-settings.md) |
| `mobs.yml` | [Per-mob overrides](per-mob-settings.md) |

Set `require-purpur: true` in `config.yml` to disable the plugin on servers that aren't Purpur.

## Namespace

`stonksmc`, for the data stored on mobs (`stonksmc:stack_size`).
