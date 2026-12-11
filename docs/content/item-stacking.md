---
title: "Item stacking"
---
Dropped items of the same kind merge into one, past their usual stack size: up to **128** by default, labelled like **x96 Cobblestone**. Items that normally don't stack, like swords and potions, stack on the ground too. Every dropped item with more than one in it shows its number, including ordinary stacks of 64 or less.

## Picking up

Walking over a stack picks up as much of it as fits in your inventory. The rest stays on the ground with its label updated.

Hoppers, hopper minecarts and mobs take a normal stack at a time (up to 64), and the rest refills from the stack until it's gone.

## What merges

Items merge when they're within 2 blocks of each other and the same in every way: the same item, enchantments, name and so on. Items a player throws merge once they land near others. Named display items and items that can't be picked up are left alone.

## Settings

In `config.yml` under `item-stacking`. Apply with `/stonks reload`.

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Item stacking on or off |
| `max-size` | `128` | Most items one dropped item holds, whatever the item's own stack size |
| `merge-radius` | `2.0` | Blocks within which items merge |
| `merge-interval` | `20` | Ticks between checks for items to merge |
| `max-checks-per-run` | `400` | Most items checked per run |
| `blacklist` | `[]` | [Items](https://jd.papermc.io/paper/org/bukkit/Material.html) that only stack as in vanilla, e.g. `[SHULKER_BOX]` |
| `display.format` | `<yellow>x<size></yellow> <white><item></white>` | [MiniMessage](https://docs.advntr.dev/minimessage/format.html). Placeholders: `<size>`, `<max>`, `<item>` |
| `display.hide-at-size-1` | `true` | No label on a single item |

Items past the stack size are kept in the dropped item's data. If StonksMC is removed, a dropped stack keeps only its normal stack.
