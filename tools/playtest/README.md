# Playtest tools

A loopback-only Purpur test server driven by RCON, and a real Minecraft client on a hidden display for the
tests that need a player. The client needs Prism Launcher with a 26.3 instance (named `26.3`, or set
`PRISM_BASE`) and a logged-in account that owns the game.

In the playtest shell, `run` does everything below in one go: it starts the server (and the client for
`player.py`), puts the LevelledMobs jar in or out as each test needs and restarts the server when that changes,
and ends with one report:

```
nix develop .#playtest -c tools/playtest/run all     # stacking, player, levelledmobs (about 6 minutes)
tools/playtest/run stacking                          # or player, levelledmobs; --keep leaves the server up
```

It parks the LevelledMobs jar in `run-test/.playtest/parked/` while it's out. By hand, step by step:

```
nix develop .#playtest                         # Xvfb, xdotool and ImageMagick for the client
tools/playtest/server                          # build, start, wait until ready
tools/playtest/rcon 'summon zombie 24 -60 8'    # any server commands
python3 tools/playtest/tests/stacking.py       # the stacking tests (no client needed)
tools/playtest/client                          # join as ClaudeTester
python3 tools/playtest/tests/player.py         # the tests with a player
tools/playtest/input key e                     # any xdotool arguments
tools/playtest/shot /tmp/shot.png
tools/playtest/stop                            # client, display and server
```

- The server is Purpur (`purpurBuild` in `build.gradle.kts`; the jar is downloaded to `build/purpur/` and
  checked by md5). It runs in `run-test/` (git-ignored; it holds a random RCON password), offline, on
  127.0.0.1:25567 with RCON on 25577, so it can run beside ArdanBorn's playtest server.
- The client is a separate Prism instance, `stonks-test`, on display `:98` (ArdanBorn's uses `:99`). The
  screen is 854x480, so screenshot pixels are mouse coordinates.
- Natural mob spawning is off, so the tests control every mob. Delete `run-test/` for a fresh world.
- After changing the default `config.yml` or `mobs.yml`, delete `run-test/plugins/StonksMC/` so the new
  defaults are written.

## Tests

| Script | Covers |
|---|---|
| `stacking.py` | Merging on spawn and by the merge task, labels, deaths one at a time and whole, drops, traits, max size, `min-to-stack`, chunk cap, split, `mobs.yml` overrides, AI off, text-display labels; item stacking past the stack size, its merge task and hoppers; spawner stack labels (about 2 minutes) |
| `stacking.py --levelledmobs` | With LevelledMobs: no merging until levelled, one stack per level, level tolerance, survivors keep their level, text-display labels beside LevelledMobs' nametag, multiplied drops |
| `player.py` | With the client: sword kills, Sharpness kills, `/stonks stack info` on the looked-at mob, shearing and feeding whole stacks (and one at a time with that off), a name tag and a lead splitting one mob off, middle-clicking with a hoe, stacking spawners (vanilla and Purpur silk-touch items), stacked spawner spawns and breaking, picking up item stacks (about 1.5 minutes) |

- Each script starts with `from playtest import *` (`tests/playtest.py`: RCON, the client and the checks).
- `stacking.py` edits `run-test/plugins/StonksMC/config.yml` and `mobs.yml` (adding `COMMAND` to the spawn
  reasons so `/summon` mobs stack) and puts them back at the end. It puts online players in spectator, since
  mobs far from a player despawn.
- The two `stacking.py` modes need different servers. LevelledMobs gives mobs gear and health, so the core
  checks refuse to run while its jar is in `run-test/plugins/`: move it out and restart for those, put it back
  and restart for `--levelledmobs`. Tested with LevelledMobs 4.5.3.2 b159.
- `player.py` respawns the tester first if it was saved dead (the death screen's Respawn button needs a click).
- `player.py` turns LevelledMobs support and the equipment trait off for its run, so it works either way. It
  clears the tester's inventory and moves the mouse: leave the client alone meanwhile.
