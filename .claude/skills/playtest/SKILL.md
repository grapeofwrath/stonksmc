---
name: playtest
description: Run, write and debug StonksMC's playtests (tools/playtest: stacking.py by RCON, player.py with the client, the LevelledMobs mode). Use with the global minecraft-playtest skill, which covers the harness and Minecraft testing pitfalls in general.
---

# StonksMC playtests

Load the global **minecraft-playtest** skill first. This adds StonksMC's own. `tools/playtest/README.md` has what
each script covers.

```
nix develop .#playtest -c tools/playtest/run all            # stacking, player, levelledmobs (about 6 minutes)
nix develop .#playtest -c tools/playtest/run stacking       # or player, levelledmobs; --keep leaves it up
```

- Ports 25567 / RCON 25577, display `:98`, Prism instance `stonks-test`, `PACK_WAIT=0` (no resource pack). It runs
  beside ArdanBorn's harness.
- Two server setups: the core `stacking.py` refuses to run with LevelledMobs installed (it gives mobs gear and
  health), and `--levelledmobs` needs it. `run` moves the jar between `run-test/plugins/` and
  `run-test/.playtest/parked/` and restarts the server when that changes. Order `all` so it restarts once.
- Only `player.py` needs the client; it calls `respawn()` first. It turns LevelledMobs support and the equipment
  trait off for its run.
- Both scripts edit `run-test/plugins/StonksMC/config.yml` (and `mobs.yml`) so `/summon`ed mobs stack
  (`COMMAND` spawn reason), and put them back at the end. After changing the defaults, delete
  `run-test/plugins/StonksMC/` so new ones are written.
- Stack sizes are in `BukkitValues."stonksmc:stack_size"` (1 when absent); items past their stack size keep the
  rest in `stonksmc:item_extra`. Count mobs and items by those, never by entities.
- `stacking.py` puts online players in spectator (mobs far from a player despawn), and gives each check its own
  spot, chunks apart (`SPOT`).
- The console smoke test of the whole live plugin suite is in `~/Projects/papermc/purpur-testing`.
