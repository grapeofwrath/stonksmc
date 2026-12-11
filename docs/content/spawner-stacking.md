---
title: "Spawner stacking"
---
Spawners of the same mob stack into one block, up to **64** by default, with a label above it like **x4 Zombie Spawner**.

## Stacking

Right-click a spawner with a spawner item of the same mob to add it to the stack. Sneak to place the spawner beside it instead. When the stack is full, the spawner is placed beside it as usual.

Spawners dropped by Purpur's silk touch (`gameplay-mechanics.silk-touch` in `purpur.yml`) stack the same way.

A spawn egg can't change the mob of a stacked spawner.

## Spawning

A stack of 4 spawns 4 times the mobs: each mob it spawns comes as a [mob stack](mob-stacking.md) of 4. This needs the mob to stack with the `SPAWNER` spawn reason, which is on by default. For mobs that don't stack, a stacked spawner spawns like a single spawner.

## Breaking

Breaking a stack breaks one spawner, with its usual drops and XP; the rest stay in place. An explosion also takes one spawner off the stack.

## Settings

In `config.yml` under `spawner-stacking`. Apply with `/stonks reload`.

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Spawner stacking on or off |
| `max-size` | `64` | Most spawners in one stack |
| `display.format` | `<yellow>x<size></yellow> <white><type> Spawner</white>` | [MiniMessage](https://docs.advntr.dev/minimessage/format.html). Placeholders: `<size>`, `<max>`, `<type>` |
| `display.offset` | `1.2` | Height of the label above the bottom of the spawner, in blocks |
