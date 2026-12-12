---
title: "Per-mob settings"
---
`mobs.yml` overrides the [defaults](stacking-settings.md#defaults) for one mob type. Keys are [entity type](https://jd.papermc.io/paper/org/bukkit/entity/EntityType.html) names. Anything not set comes from `config.yml`, and maps are merged key by key.

`enabled` turns stacking on or off for the type, over `entity-types` in `config.yml`.

```yaml
ZOMBIE:
  max-size: 100
  min-to-stack: 5
  match-traits: { equipment: false }
  death-causes: { FALL: one }
  ai: { disable: true, min-size: 5 }

SLIME:
  max-size: 10

WARDEN:
  enabled: false
```

The [default `mobs.yml`](configuration.md#default-mobsyml) caps slimes and magma cubes at 10, and turns stacking off for the ender dragon, wither, elder guardian and warden.
