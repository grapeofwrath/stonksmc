package dev.grapeofwrath.stonksmc.stacking;

import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/// Stacking settings from config.yml (`stacking`) and mobs.yml, resolved per entity type at load.
public record StackConfig(
        boolean enabled,
        boolean worldWhitelist,
        Set<String> worlds,
        int mergeInterval,
        int maxChecksPerRun,
        boolean capCountsMobs,
        String levelledMobsSupport,
        Map<EntityType, MobSettings> mobs) {

    public boolean worldEnabled(World world) {
        return worldWhitelist == worlds.contains(world.getName());
    }

    /// Settings for a type, or null if it isn't a mob that can stack.
    public MobSettings of(EntityType type) {
        MobSettings s = mobs.get(type);
        return s != null && s.enabled() ? s : null;
    }

    public static StackConfig load(ConfigurationSection root, ConfigurationSection mobsFile, Logger log) {
        ConfigurationSection st = root.getConfigurationSection("stacking");
        if (st == null) st = new MemoryConfiguration();
        ConfigurationSection defaults = st.getConfigurationSection("defaults");
        if (defaults == null) defaults = new MemoryConfiguration();

        boolean typeWhitelist = st.getString("entity-types.mode", "blacklist").equalsIgnoreCase("whitelist");
        Set<EntityType> listed = new HashSet<>();
        for (String name : st.getStringList("entity-types.list")) {
            EntityType t = type(name);
            if (t == null) log.warning("config.yml stacking.entity-types: unknown entity type " + name);
            else listed.add(t);
        }

        Set<String> known = new HashSet<>(defaults.getKeys(false));
        known.add("enabled");
        for (String key : mobsFile.getKeys(false)) {
            EntityType t = type(key);
            if (t == null || t.getEntityClass() == null || !Mob.class.isAssignableFrom(t.getEntityClass())) {
                log.warning("mobs.yml: " + key + " is not a mob type, skipped");
                continue;
            }
            ConfigurationSection sec = mobsFile.getConfigurationSection(key);
            if (sec == null) {
                log.warning("mobs.yml " + key + ": expected a section of settings");
                continue;
            }
            for (String k : sec.getKeys(false)) {
                if (!known.contains(k)) log.warning("mobs.yml " + key + ": unknown setting " + k);
            }
        }

        Map<EntityType, MobSettings> mobs = new EnumMap<>(EntityType.class);
        MobSettings base = null;
        for (EntityType t : EntityType.values()) {
            Class<?> cls = t.getEntityClass();
            if (cls == null || !Mob.class.isAssignableFrom(cls)) continue;
            boolean enabled = typeWhitelist == listed.contains(t);
            ConfigurationSection own = section(mobsFile, t);
            if (own == null) {
                if (base == null) {
                    base = MobSettings.parse(defaults, true, msg -> log.warning("config.yml stacking.defaults." + msg));
                }
                mobs.put(t, withEnabled(base, enabled));
            } else {
                if (own.isSet("enabled")) enabled = own.getBoolean("enabled");
                var merged = new MemoryConfiguration();
                deepMerge(merged, defaults);
                deepMerge(merged, own);
                String where = "mobs.yml " + t.name() + ": ";
                mobs.put(t, MobSettings.parse(merged, enabled, msg -> log.warning(where + msg)));
            }
        }

        return new StackConfig(
                st.getBoolean("enabled", true),
                st.getString("worlds.mode", "blacklist").equalsIgnoreCase("whitelist"),
                Set.copyOf(st.getStringList("worlds.list")),
                Math.max(1, st.getInt("merge-interval", 40)),
                Math.max(1, st.getInt("max-checks-per-run", 400)),
                st.getString("chunk-cap-count", "stacks").equalsIgnoreCase("mobs"),
                st.getString("levelledmobs-support", "auto").toLowerCase(Locale.ROOT),
                mobs);
    }

    private static MobSettings withEnabled(MobSettings s, boolean enabled) {
        return new MobSettings(enabled, s.spawnReasons(), s.mergeRadius(), s.maxSize(), s.minToStack(), s.chunkCap(), s.layWholeStack(), s.match(),
                s.display(), s.kills(), s.drops(), s.ai(), s.levelled(), s.interactions());
    }

    private static ConfigurationSection section(ConfigurationSection mobsFile, EntityType t) {
        for (String key : mobsFile.getKeys(false)) {
            if (key.equalsIgnoreCase(t.name())) return mobsFile.getConfigurationSection(key);
        }
        return null;
    }

    private static EntityType type(String name) {
        try {
            return EntityType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    /// Copies src into dst: sections are merged key by key, other values replace.
    private static void deepMerge(ConfigurationSection dst, ConfigurationSection src) {
        for (String key : src.getKeys(false)) {
            if (src.isConfigurationSection(key)) {
                ConfigurationSection into = dst.isConfigurationSection(key)
                        ? dst.getConfigurationSection(key) : dst.createSection(key);
                deepMerge(into, src.getConfigurationSection(key));
            } else {
                dst.set(key, src.get(key));
            }
        }
    }
}
