package dev.grapeofwrath.stonksmc.stacking;

import dev.grapeofwrath.stonksmc.compat.LevelledMobsCompat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.List;

/// The mob stacking module: a stack is one living mob that stands for `size` mobs of its kind, with the size
/// kept in its persistent data (`stonksmc:stack_size`) so it survives chunk unloads and restarts.
public final class MobStacking {
    static final NamespacedKey SIZE = new NamespacedKey("stonksmc", "stack_size");

    private final JavaPlugin plugin;
    private final StackDisplay display;
    private StackConfig cfg;
    private boolean levelled;
    private BukkitTask mergeTask;
    private Listeners listeners;
    /// Above 0 while this module spawns a mob itself, so the spawn listener leaves it alone.
    private int internalSpawns;

    public MobStacking(JavaPlugin plugin) {
        this.plugin = plugin;
        this.display = new StackDisplay(this);
    }

    public void enable(ConfigurationSection config, ConfigurationSection mobsFile) {
        cfg = StackConfig.load(config, mobsFile, plugin.getLogger());
        levelled = switch (cfg.levelledMobsSupport()) {
            case "true" -> true;
            case "false" -> false;
            default -> LevelledMobsCompat.installed();
        };
        if (levelled) plugin.getLogger().info("Mob stacking: LevelledMobs support on");
        if (!cfg.enabled()) return;
        listeners = new Listeners(this);
        Bukkit.getPluginManager().registerEvents(listeners, plugin);
        var merger = new MergeTask(this);
        mergeTask = Bukkit.getScheduler().runTaskTimer(plugin, merger, cfg.mergeInterval(), cfg.mergeInterval());
        refreshAll();
    }

    /// Stops stacking and takes the labels off loaded stacks; sizes stay in the mobs' data.
    public void disable() {
        if (mergeTask != null) mergeTask.cancel();
        mergeTask = null;
        if (listeners != null) HandlerList.unregisterAll(listeners);
        listeners = null;
        for (World w : Bukkit.getWorlds()) {
            for (Mob mob : w.getEntitiesByClass(Mob.class)) display.clear(mob);
        }
        display.removeOrphanLabels();
    }

    public void reload(ConfigurationSection config, ConfigurationSection mobsFile) {
        disable();
        enable(config, mobsFile);
    }

    JavaPlugin plugin() { return plugin; }
    StackConfig config() { return cfg; }
    StackDisplay display() { return display; }
    boolean levelledSupport() { return levelled; }
    boolean spawningInternally() { return internalSpawns > 0; }

    /// The settings that apply to this mob where it is, or null if it doesn't stack.
    public MobSettings settings(Entity e) {
        if (cfg == null || !cfg.enabled() || !(e instanceof Mob) || !cfg.worldEnabled(e.getWorld())) return null;
        return cfg.of(e.getType());
    }

    public static int size(Entity e) {
        Integer n = e.getPersistentDataContainer().get(SIZE, PersistentDataType.INTEGER);
        return n == null || n < 1 ? 1 : n;
    }

    /// Sets the size and refreshes the label and AI.
    public void setSize(Mob mob, int size) {
        if (size <= 1) mob.getPersistentDataContainer().remove(SIZE);
        else mob.getPersistentDataContainer().set(SIZE, PersistentDataType.INTEGER, size);
        refresh(mob);
    }

    /// Re-applies the label and AI rule to a mob from its size and settings.
    public void refresh(Mob mob) {
        MobSettings s = settings(mob);
        if (s == null) {
            display.clear(mob);
            return;
        }
        int size = size(mob);
        var ai = s.ai();
        boolean idle = ai.disable() && size >= ai.minSize() && ai.spawnReasons().contains(mob.getEntitySpawnReason());
        boolean wasIdle = mob.getPersistentDataContainer().has(StackDisplay.IDLE);
        if (idle) {
            mob.setAware(false);
            mob.getPersistentDataContainer().set(StackDisplay.IDLE, PersistentDataType.BOOLEAN, true);
        } else if (wasIdle) {
            mob.setAware(true);
            mob.getPersistentDataContainer().remove(StackDisplay.IDLE);
        }
        display.update(mob, s, size, idle);
    }

    void refreshAll() {
        for (World w : Bukkit.getWorlds()) {
            for (Mob mob : w.getEntitiesByClass(Mob.class)) {
                if (size(mob) > 1 || settings(mob) != null) refresh(mob);
            }
        }
    }

    /// A line on a mob's stack: size, max, spawn reason, AI and any breeding cooldown (for `/stonks stack info`
    /// and middle-clicking with a hoe).
    public Component describe(Mob mob) {
        MobSettings s = settings(mob);
        return Component.text()
                .append(Component.translatable(mob.getType(), NamedTextColor.YELLOW))
                .append(Component.text(" x" + size(mob), NamedTextColor.WHITE))
                .append(Component.text(s == null ? " (doesn't stack here)" : " / max " + s.maxSize(), NamedTextColor.GRAY))
                .append(Component.text(" | spawn " + mob.getEntitySpawnReason()
                        + " | AI " + (mob.isAware() ? "on" : "off") + breeding(mob), NamedTextColor.GRAY))
                .build();
    }

    /// Breeding state, which keeps animals out of other stacks: the cooldown left after breeding, or love mode.
    private static String breeding(Mob mob) {
        if (!(mob instanceof Animals a) || !a.isAdult()) return "";
        if (a.isLoveMode()) return " | in love";
        int seconds = (a.getAge() + 19) / 20;
        if (seconds <= 0) return "";
        return " | breeding cooldown " + (seconds >= 60 ? seconds / 60 + "m " : "") + seconds % 60 + "s";
    }

    /// Whether a mob may be in a stack right now (not tamed, named by a player, ridden, leashed...).
    boolean stackable(Mob mob) {
        if (!mob.isValid() || mob.isDead()) return false;
        if (mob instanceof org.bukkit.entity.Tameable t && t.isTamed()) return false;
        if (mob.isLeashed() || mob.isInsideVehicle()) return false;
        for (Entity p : mob.getPassengers()) {
            if (!StackDisplay.isLabel(p)) return false;
        }
        return mob.customName() == null || display.namedByUs(mob);
    }

    /// Whether a new mob is ready to merge: with LevelledMobs, it has its level or has waited long enough.
    boolean settled(Mob mob, MobSettings s) {
        return !levelled || LevelledMobsCompat.level(mob) != null || mob.getTicksLived() >= s.levelled().waitTicks();
    }

    boolean canMerge(Mob a, Mob b, MobSettings s) {
        return a != b && a.getType() == b.getType() && stackable(a) && stackable(b)
                && Traits.match(a, b, s.match(), b.getEntitySpawnReason(), levelled, s.levelled().tolerance());
    }

    /// The nearest stack within the merge radius that `mob` could join and that has room. `mob` may not be in
    /// the world yet (at its spawn event), so its spawn reason is given.
    ///
    /// Where neither `mob` nor any mob near it is a stack yet, a new stack only starts once at least
    /// `min-to-stack` alike mobs are within the radius (counting `mob`).
    Mob findTarget(Mob mob, MobSettings s, SpawnReason reason) {
        double r = s.mergeRadius();
        if (r <= 0) return null;
        var at = mob.getLocation();
        Mob best = null;
        int alike = size(mob);
        for (Entity e : at.getWorld().getNearbyEntities(at, r, r, r, e -> e.getType() == mob.getType() && e != mob)) {
            Mob m = (Mob) e;
            int size = size(m);
            if (!stackable(m)) continue;
            if (size <= 1 && !s.spawnReasons().contains(m.getEntitySpawnReason())) continue;
            if (!settled(m, s) || !Traits.match(m, mob, s.match(), reason, levelled, s.levelled().tolerance())) continue;
            alike += size;
            if (size >= s.maxSize()) continue;
            if (best == null || size > size(best) || (size == size(best)
                    && m.getLocation().distanceSquared(at) < best.getLocation().distanceSquared(at))) {
                best = m;
            }
        }
        boolean startsStack = best != null && size(best) <= 1 && size(mob) <= 1;
        if (startsStack && alike < s.minToStack()) return null;
        return best;
    }

    /// Moves as many of `from` into `into` as fit. Removes `from` if all of it moved.
    /// @return how many moved
    int merge(Mob into, Mob from, MobSettings s) {
        int room = s.maxSize() - size(into);
        int have = size(from);
        int moved = Math.min(room, have);
        if (moved <= 0) return 0;
        setSize(into, size(into) + moved);
        if (moved == have) {
            display.clear(from);
            from.remove();
        } else {
            setSize(from, have - moved);
        }
        return moved;
    }

    /// Spawns a fresh copy of `src` (same data, full health) standing for `size` mobs.
    Mob spawnCopy(Mob src, int size) {
        if (!(src.copy() instanceof Mob copy)) return null;
        display.stripLabelData(copy);
        var max = copy.getAttribute(Attribute.MAX_HEALTH);
        copy.setHealth(max != null ? max.getValue() : 20);
        copy.setFireTicks(0);
        copy.setFallDistance(0);
        copy.setVelocity(new Vector());
        for (PotionEffect effect : List.copyOf(copy.getActivePotionEffects())) copy.removePotionEffect(effect.getType());
        SpawnReason reason = src.getEntitySpawnReason();
        internalSpawns++;
        try {
            if (!copy.spawnAt(src.getLocation(), reason == null ? SpawnReason.CUSTOM : reason)) return null;
        } finally {
            internalSpawns--;
        }
        setSize(copy, size);
        return copy;
    }

    /// Splits one mob off a stack: `mob` becomes a single mob and the rest go to a new stack beside it.
    /// @return the new stack, or null if `mob` was single or the copy couldn't spawn
    Mob splitOne(Mob mob) {
        return keep(mob, 1);
    }

    /// Leaves `n` mobs in `mob`'s stack and spawns the rest beside it as a stack of their own.
    /// @return the rest, or null if there was nothing to split off (or it couldn't spawn)
    Mob keep(Mob mob, int n) {
        int size = size(mob);
        if (n < 1 || n >= size) return null;
        Mob rest = spawnCopy(mob, size - n);
        if (rest == null) return null;
        setSize(mob, n);
        return rest;
    }

    /// Spawns every mob of a stack as a single mob.
    /// @return how many mobs were split off
    public int splitAll(Mob mob, int limit) {
        int split = 0;
        while (size(mob) > 1 && split < limit) {
            int size = size(mob);
            if (spawnCopy(mob, 1) == null) break;
            setSize(mob, size - 1);
            split++;
        }
        return split;
    }

    /// Merges every stack around `mob` into it, as far as max size allows.
    /// @return how many mobs merged in
    public int mergeAround(Mob mob, double radius) {
        MobSettings s = settings(mob);
        if (s == null || !stackable(mob)) return 0;
        int total = 0;
        for (Entity e : mob.getNearbyEntities(radius, radius, radius)) {
            if (e instanceof Mob other && canMerge(mob, other, s)) total += merge(mob, other, s);
        }
        return total;
    }

    /// Stacks (or mobs, by `chunk-cap-count`) of this type in the chunk, counting `self` only if given.
    int countInChunk(Chunk chunk, Mob self) {
        int n = 0;
        for (Entity e : chunk.getEntities()) {
            if (e.getType() != self.getType() || e == self || !e.isValid()) continue;
            n += cfg.capCountsMobs() ? size(e) : 1;
        }
        return n;
    }
}
