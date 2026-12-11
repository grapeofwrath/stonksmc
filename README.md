# StonksMC

Paper-API plugin for a Purpur 26.3 server: **mob, item and spawner stacking**.

Docs: https://grapeofwrath.github.io/stonksmc/

## Mob stacking

Mobs of one kind standing near each other merge into one mob that stands for many, labelled above its
head (`x12 Zombie`). The stack size is kept in the mob's persistent data, so stacks survive restarts.

- **What stacks**: entity-type and world allow/deny lists, and spawn reasons (`config.yml`).
- **When**: once `min-to-stack` alike mobs are within `merge-radius` (2 by default), up to `max-size`, only between mobs with matching traits (age, sheep
  colour and shearing, villager profession, slime size, variants, equipment, spawn reason, LevelledMobs level).
- **Chunk cap**: at most `chunk-cap` stacks (or mobs) of a type per chunk; further spawns are cancelled.
- **Deaths**: by damage cause, a death takes `one`, `all` or a number of the stack (falls, lava, the void
  take all by default). Enchantments add more: Sweeping Edge kills one more per level by default.
  Drops and XP scale with the kills (loot-table rolls, or multiplied).
- **AI**: optionally off for stacks (e.g. spawner mobs), so farms cost less.
- **Per mob**: `mobs.yml` overrides any of `stacking.defaults` for one entity type.
- **Shearing and feeding**: shears shear the whole stack (one durability per mob), and breeding food feeds it
  (one item per mob: adults breed in pairs, babies grow). Both can be turned off per mob.
- **Other interactions** that change one mob (name tag, dye, lead, bucket, saddle) split it off the stack first.
- **LevelledMobs** (optional, no code dependency): only same-level mobs stack, new mobs wait to be levelled,
  the label becomes a text display above LevelledMobs' nametag, and levelled drops are multiplied.

- **Checking a stack**: middle-click a mob holding any hoe for the same line as `/stonks stack info`.

## Item stacking

Dropped items of one kind merge into one item entity holding up to `item-stacking.max-size` (128), past the
item's own stack size (swords stack too), labelled `x96 Cobblestone`. The entity's item holds a normal stack and
the rest is kept in its persistent data, refilling it as hoppers and mobs take from it. Players pick up as much
as fits in one go.

## Spawner stacking

Right-clicking a spawner with an alike spawner item (vanilla or Purpur silk-touch) adds it to the stack, up to
`spawner-stacking.max-size` (64); sneak to place it beside instead. A stack of n spawns each mob as a mob stack
of n. Breaking or blowing up a stack takes one spawner off it.

### Commands

| Command | Permission |
|---|---|
| `/stonks reload` | `stonksmc.reload` |
| `/stonks stack info` (the mob you look at) | `stonksmc.stack.info` |
| `/stonks stack merge [radius]`, `/stonks stack split [radius]` | `stonksmc.stack.admin` |
| Middle-click a mob holding a hoe | `stonksmc.stack.inspect` |

`stonksmc.stack.inspect` defaults to everyone, the rest to op.

## Development

Requires Nix with flakes and direnv (`direnv allow`), or JDK 25.

```
./gradlew build      # build/libs/stonksmc-<version>.jar, and unit tests
./gradlew runServer  # local Purpur server in ./run
```

Playtests run on a loopback-only Purpur server over RCON; see [`tools/playtest`](tools/playtest/README.md).
