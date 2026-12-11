package dev.grapeofwrath.stonksmc.stacking;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/// Stacking settings for one entity type: `stacking.defaults` in config.yml with that type's mobs.yml entry
/// merged over it.
public record MobSettings(
        boolean enabled,
        Set<SpawnReason> spawnReasons,
        double mergeRadius,
        int maxSize,
        int minToStack,
        int chunkCap,
        boolean layWholeStack,
        Match match,
        Display display,
        KillCount.Rules kills,
        Drops drops,
        Ai ai,
        Levelled levelled,
        Interactions interactions) {

    public record Match(boolean age, boolean sheepColor, boolean sheared, boolean villager, boolean slimeSize,
                        boolean variant, boolean equipment, boolean spawnReason, boolean level) {}

    public enum DisplayMode { AUTO, NAME, TEXT_DISPLAY }

    public record Display(String format, DisplayMode mode, boolean alwaysVisible, boolean hideAtOne,
                          double offset, String aiTag) {
        boolean usesHealth() {
            return format.contains("<health>") || format.contains("<max_health>");
        }
    }

    public enum DropsMode { LOOT_TABLE, MULTIPLY }

    public record Drops(DropsMode mode, int maxRolls) {}

    public record Ai(boolean disable, int minSize, Set<SpawnReason> spawnReasons) {}

    public record Levelled(int tolerance, int waitTicks, DropsMode dropsMode) {}

    /// @param shearWholeStack shears shear every mob of a stack, as far as their durability goes
    /// @param feedWholeStack breeding food feeds every mob of a stack, as far as the food in hand goes
    public record Interactions(boolean shearWholeStack, boolean feedWholeStack) {}

    /// @param s the merged section
    /// @param enabled whether the type stacks
    /// @param warn receives a message for each value that can't be read
    static MobSettings parse(ConfigurationSection s, boolean enabled, Consumer<String> warn) {
        var match = new Match(
                s.getBoolean("match-traits.age", true),
                s.getBoolean("match-traits.sheep-color", true),
                s.getBoolean("match-traits.sheared", true),
                s.getBoolean("match-traits.villager-profession", true),
                s.getBoolean("match-traits.slime-size", true),
                s.getBoolean("match-traits.variant", true),
                s.getBoolean("match-traits.equipment", true),
                s.getBoolean("match-traits.spawn-reason", true),
                s.getBoolean("match-traits.level", true));

        var display = new Display(
                s.getString("display.format", "<yellow>x<size></yellow> <white><type></white><ai>"),
                parseEnum(DisplayMode.class, s.getString("display.mode", "auto"), DisplayMode.AUTO, "display.mode", warn),
                s.getBoolean("display.always-visible", true),
                s.getBoolean("display.hide-at-size-1", true),
                s.getDouble("display.text-display-offset", 0.55),
                s.getString("display.ai-tag", ""));

        Map<String, KillCount.Rule> causes = new HashMap<>();
        KillCount.Rule defaultRule = new KillCount.One();
        ConfigurationSection dc = s.getConfigurationSection("death-causes");
        if (dc != null) {
            for (String key : dc.getKeys(false)) {
                KillCount.Rule rule = KillCount.Rule.parse(dc.get(key));
                if (rule == null) {
                    warn.accept("death-causes." + key + ": expected one, all or a number, got " + dc.get(key));
                    continue;
                }
                if (key.equalsIgnoreCase("default")) {
                    defaultRule = rule;
                } else if (isEnum(DamageCause.class, key)) {
                    causes.put(key.toUpperCase(Locale.ROOT), rule);
                } else {
                    warn.accept("death-causes: unknown damage cause " + key);
                }
            }
        }

        Map<String, KillCount.EnchantRule> enchants = new HashMap<>();
        ConfigurationSection es = s.getConfigurationSection("enchantments");
        if (es != null) {
            for (String key : es.getKeys(false)) {
                ConfigurationSection e = es.getConfigurationSection(key);
                if (e == null) {
                    warn.accept("enchantments." + key + ": expected per-level and causes");
                    continue;
                }
                Set<String> on = new HashSet<>();
                for (String c : e.getStringList("causes")) {
                    if (isEnum(DamageCause.class, c)) on.add(c.toUpperCase(Locale.ROOT));
                    else warn.accept("enchantments." + key + ".causes: unknown damage cause " + c);
                }
                String id = key.contains(":") ? key.toLowerCase(Locale.ROOT) : "minecraft:" + key.toLowerCase(Locale.ROOT);
                enchants.put(id, new KillCount.EnchantRule(e.getInt("per-level", 1), Set.copyOf(on)));
            }
        }
        var kills = new KillCount.Rules(defaultRule, Map.copyOf(causes), Map.copyOf(enchants),
                Math.max(0, s.getInt("max-kills-per-hit", 0)), s.getBoolean("enchantments-player-only", true));

        var drops = new Drops(
                parseEnum(DropsMode.class, s.getString("drops.mode", "loot-table"), DropsMode.LOOT_TABLE, "drops.mode", warn),
                Math.max(0, s.getInt("drops.max-rolls", 64)));

        var ai = new Ai(s.getBoolean("ai.disable", false), Math.max(1, s.getInt("ai.min-size", 2)),
                reasons(s, "ai.spawn-reasons", warn));

        var levelled = new Levelled(
                Math.max(0, s.getInt("levelledmobs.level-tolerance", 0)),
                Math.max(0, s.getInt("levelledmobs.wait-ticks", 20)),
                parseEnum(DropsMode.class, s.getString("levelledmobs.drops-mode", "multiply"), DropsMode.MULTIPLY,
                        "levelledmobs.drops-mode", warn));

        var interactions = new Interactions(
                s.getBoolean("interactions.shear-whole-stack", true),
                s.getBoolean("interactions.feed-whole-stack", true));

        return new MobSettings(enabled, reasons(s, "spawn-reasons", warn), Math.max(0, s.getDouble("merge-radius", 6)),
                Math.max(1, s.getInt("max-size", 50)), Math.max(2, s.getInt("min-to-stack", 2)),
                Math.max(0, s.getInt("chunk-cap", 0)), s.getBoolean("lay-whole-stack", true),
                match, display, kills, drops, ai, levelled, interactions);
    }

    private static Set<SpawnReason> reasons(ConfigurationSection s, String path, Consumer<String> warn) {
        Set<SpawnReason> out = EnumSet.noneOf(SpawnReason.class);
        for (String name : s.getStringList(path)) {
            try {
                out.add(SpawnReason.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException _) {
                warn.accept(path + ": unknown spawn reason " + name);
            }
        }
        return out;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, E fallback, String path, Consumer<String> warn) {
        try {
            return Enum.valueOf(type, raw.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException | NullPointerException _) {
            warn.accept(path + ": unknown value " + raw + ", using " + fallback.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            return fallback;
        }
    }

    private static <E extends Enum<E>> boolean isEnum(Class<E> type, String name) {
        try {
            Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
            return true;
        } catch (IllegalArgumentException _) {
            return false;
        }
    }
}
