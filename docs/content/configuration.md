---
title: "Configuration"
---
StonksMC writes two files to `plugins/StonksMC/` on first start. Edit them, then run `/stonks reload` to apply.

| File | Holds | Explained in |
|---|---|---|
| `config.yml` | Plugin settings, mob stacking and its defaults, item stacking, spawner stacking | [Stacking settings](stacking-settings.md), [Item stacking](item-stacking.md#settings), [Spawner stacking](spawner-stacking.md#settings) |
| `mobs.yml` | Overrides of the mob stacking defaults for one mob type | [Per-mob settings](per-mob-settings.md) |

Set `require-purpur: true` in `config.yml` to disable the plugin on servers that aren't Purpur.

## Default config.yml

The file as StonksMC first writes it.

{{< config "config.yml" >}}

## Default mobs.yml

{{< config "mobs.yml" >}}
