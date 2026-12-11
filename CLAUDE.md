# StonksMC

Paper-API plugin (compiled against `purpur-api`) for a Purpur 26.3 server; Java 25, Gradle via the Nix dev shell.

- Code: `src/main/java/dev/grapeofwrath/stonksmc/`. `StonksMC` (main), `StonksMCBootstrap` (`/stonks` commands),
  `stacking/` (mob stacking module), `compat/` (optional plugin support, read through PDC, no code dependencies).
- Stacking settings: `config.yml` (`stacking.defaults`) layered under per-type `mobs.yml`, resolved once at load
  into `MobSettings` per `EntityType` (`StackConfig`). New per-mob settings go in `MobSettings.parse` and `stacking.defaults`.
- Build and unit tests: `./gradlew build`. Playtests: `tools/playtest/server`, then
  `python3 tools/playtest/tests/stacking.py`; for tests with a player, `tools/playtest/client` (in
  `nix develop .#playtest`), then `tests/player.py` (see `tools/playtest/README.md`). Stop with `tools/playtest/stop`.
- Docs site: Hugo + Pagefind in `docs/` (pages in `docs/content/`, sidebar order in `docs/data/nav.toml`), deployed to
  GitHub Pages by `.github/workflows/docs.yml`. Build with `hugo -s docs`. Update the pages when settings or commands change.
