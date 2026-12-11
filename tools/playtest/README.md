# Playtest tools

A loopback-only Purpur test server driven by RCON. No client is needed.

```
tools/playtest/server                          # build, start, wait until ready
tools/playtest/rcon 'summon zombie 24 -60 8'    # any server commands
python3 tools/playtest/tests/stacking.py       # the stacking tests
tools/playtest/stop
```

- The server is Purpur (`purpurBuild` in `build.gradle.kts`; the jar is downloaded to `build/purpur/` and
  checked by md5). It runs in `run-test/` (git-ignored; it holds a random RCON password), offline, on
  127.0.0.1:25567 with RCON on 25577, so it can run beside ArdanBorn's playtest server.
- Natural mob spawning is off, so the tests control every mob. Delete `run-test/` for a fresh world.
- After changing the default `config.yml` or `mobs.yml`, delete `run-test/plugins/StonksMC/` so the new
  defaults are written.

## Tests

| Script | Covers |
|---|---|
| `stacking.py` | Merging on spawn and by the merge task, labels, deaths one at a time and whole, drops, traits, max size, `min-to-stack`, chunk cap, split, `mobs.yml` overrides, AI off, text-display labels (about 1 minute) |
| `stacking.py --levelledmobs` | With LevelledMobs: no merging until levelled, one stack per level, level tolerance, survivors keep their level, text-display labels beside LevelledMobs' nametag, multiplied drops |

- `stacking.py` edits `run-test/plugins/StonksMC/config.yml` and `mobs.yml` (adding `COMMAND` to the spawn
  reasons so `/summon` mobs stack) and puts them back at the end.
- The two modes need different servers. LevelledMobs gives mobs gear and health, so the core checks refuse to run
  while its jar is in `run-test/plugins/`: move it out and restart for those, put it back and restart for
  `--levelledmobs`. Tested with LevelledMobs 4.5.3.2 b159.
- Enchantment kills need a player, so they are covered by the unit tests (`KillCountTest`).
