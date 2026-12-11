package dev.grapeofwrath.stonksmc.stacking;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/// How many mobs of a stack one death takes. Pure logic (no server types) so it can be unit tested.
///
/// The damage cause of the killing hit picks a base rule (`one`, `all` or a number); enchantments on the
/// killer's main-hand item add `level × per-level` more, then `max-kills-per-hit` caps the total.
public final class KillCount {
    private KillCount() {}

    public sealed interface Rule permits One, All, Count {
        int base(int size);

        /// Parses `one`, `all` or a positive number; null if it is none of these.
        static Rule parse(Object raw) {
            if (raw instanceof Number n) return n.intValue() >= 1 ? new Count(n.intValue()) : null;
            if (raw == null) return null;
            String s = raw.toString().trim().toLowerCase(Locale.ROOT);
            return switch (s) {
                case "one" -> new One();
                case "all" -> new All();
                default -> {
                    try {
                        int n = Integer.parseInt(s);
                        yield n >= 1 ? new Count(n) : null;
                    } catch (NumberFormatException _) {
                        yield null;
                    }
                }
            };
        }
    }

    public record One() implements Rule {
        @Override public int base(int size) { return 1; }
    }

    public record All() implements Rule {
        @Override public int base(int size) { return size; }
    }

    public record Count(int n) implements Rule {
        @Override public int base(int size) { return n; }
    }

    /// Extra kills per enchantment level, counted only for the listed damage causes (all causes if empty).
    public record EnchantRule(int perLevel, Set<String> causes) {
        boolean appliesTo(String cause) {
            return causes.isEmpty() || causes.contains(cause);
        }
    }

    /// @param causes keyed by damage cause name, upper case
    /// @param enchants keyed by enchantment key, e.g. `minecraft:sweeping_edge`
    /// @param maxPerHit cap on the total; 0 for none
    /// @param enchantsPlayerOnly enchantment bonuses only count when a player made the kill
    public record Rules(Rule defaultRule, Map<String, Rule> causes, Map<String, EnchantRule> enchants,
                        int maxPerHit, boolean enchantsPlayerOnly) {
        public Rule ruleFor(String cause) {
            return causes.getOrDefault(cause, defaultRule);
        }
    }

    /// @param size the stack size, at least 1
    /// @param cause the damage cause name of the killing hit
    /// @param enchantLevels the killer's main-hand enchantments, by key; empty if none or no killer
    /// @param killerIsPlayer whether a player made the kill
    /// @return the number of mobs killed, from 1 to size
    public static int resolve(Rules rules, int size, String cause, Map<String, Integer> enchantLevels,
                              boolean killerIsPlayer) {
        if (size <= 1) return 1;
        long kills = rules.ruleFor(cause).base(size);
        if (killerIsPlayer || !rules.enchantsPlayerOnly()) {
            for (var e : enchantLevels.entrySet()) {
                EnchantRule rule = rules.enchants().get(e.getKey());
                if (rule != null && rule.appliesTo(cause)) kills += (long) e.getValue() * rule.perLevel();
            }
        }
        if (rules.maxPerHit() > 0) kills = Math.min(kills, rules.maxPerHit());
        return (int) Math.clamp(kills, 1, size);
    }
}
