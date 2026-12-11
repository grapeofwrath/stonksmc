package dev.grapeofwrath.stonksmc.stacking;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

/// Dropped items of the same kind merge into one item entity holding up to `max-size` items, beyond the item's
/// own stack size. The entity's item holds as many as it can (its stack size); the rest are kept in its
/// persistent data (`stonksmc:item_extra`) and refill it as it's picked up.
public final class ItemStacking implements Listener, Runnable {
    static final NamespacedKey EXTRA = new NamespacedKey("stonksmc", "item_extra");
    /// Items with this pickup delay are never picked up (display items and the like), so they're left alone.
    private static final int NEVER = Short.MAX_VALUE;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public record Settings(boolean enabled, int maxSize, double mergeRadius, int mergeInterval, int maxChecksPerRun,
                           Set<Material> blacklist, String format, boolean hideAtOne) {
        static Settings load(ConfigurationSection root, Logger log) {
            ConfigurationSection s = root.getConfigurationSection("item-stacking");
            if (s == null) s = new MemoryConfiguration();
            Set<Material> blacklist = EnumSet.noneOf(Material.class);
            for (String name : s.getStringList("blacklist")) {
                Material m = Material.matchMaterial(name);
                if (m == null) log.warning("config.yml item-stacking.blacklist: unknown item " + name);
                else blacklist.add(m);
            }
            return new Settings(
                    s.getBoolean("enabled", true),
                    Math.max(1, s.getInt("max-size", 128)),
                    Math.max(0, s.getDouble("merge-radius", 2.0)),
                    Math.max(1, s.getInt("merge-interval", 20)),
                    Math.max(1, s.getInt("max-checks-per-run", 400)),
                    blacklist,
                    s.getString("display.format", "<yellow>x<size></yellow> <white><item></white>"),
                    s.getBoolean("display.hide-at-size-1", true));
        }
    }

    private final JavaPlugin plugin;
    private Settings cfg;
    private BukkitTask task;
    private boolean registered;
    /// Items with a refill already scheduled for the next tick.
    private final Set<UUID> pending = new HashSet<>();
    /// Above 0 while this module spawns an item itself, so the spawn listener leaves it alone.
    private int internalSpawns;
    private int cursor;

    public ItemStacking(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable(ConfigurationSection config) {
        cfg = Settings.load(config, plugin.getLogger());
        if (!cfg.enabled()) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        registered = true;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, cfg.mergeInterval(), cfg.mergeInterval());
        for (World w : Bukkit.getWorlds()) {
            for (Item item : w.getEntitiesByClass(Item.class)) {
                if (eligible(item) || extra(item) > 0) label(item);
            }
        }
    }

    /// Stops merging and takes the labels off; the extra items stay in the entities' data.
    public void disable() {
        if (task != null) task.cancel();
        task = null;
        if (registered) HandlerList.unregisterAll(this);
        registered = false;
        for (World w : Bukkit.getWorlds()) {
            for (Item item : w.getEntitiesByClass(Item.class)) clearLabel(item);
        }
    }

    public void reload(ConfigurationSection config) {
        disable();
        enable(config);
    }

    // ------------------------------------------------------------------ counts

    static int extra(Item item) {
        Integer n = item.getPersistentDataContainer().get(EXTRA, PersistentDataType.INTEGER);
        return n == null || n < 0 ? 0 : n;
    }

    /// Every item the entity stands for.
    public static int total(Item item) {
        return item.getItemStack().getAmount() + extra(item);
    }

    /// Spreads `total` items over the entity's item and its extra, and updates the label.
    private void setTotal(Item item, int total) {
        ItemStack stack = item.getItemStack();
        int shown = Math.min(total, Math.max(1, stack.getMaxStackSize()));
        if (stack.getAmount() != shown) item.setItemStack(stack.asQuantity(shown));
        if (total > shown) item.getPersistentDataContainer().set(EXTRA, PersistentDataType.INTEGER, total - shown);
        else item.getPersistentDataContainer().remove(EXTRA);
        label(item);
    }

    private void label(Item item) {
        if (item.customName() != null && !item.getPersistentDataContainer().has(StackDisplay.NAMED)) return;
        int total = total(item);
        if (total <= 1 && cfg.hideAtOne()) {
            clearLabel(item);
            return;
        }
        ItemStack stack = item.getItemStack();
        item.customName(MM.deserialize(cfg.format(),
                Placeholder.unparsed("size", Integer.toString(total)),
                Placeholder.unparsed("max", Integer.toString(cfg.maxSize())),
                Placeholder.component("item", stack.effectiveName())));
        item.setCustomNameVisible(true);
        item.getPersistentDataContainer().set(StackDisplay.NAMED, PersistentDataType.BOOLEAN, true);
    }

    private static void clearLabel(Item item) {
        if (!item.getPersistentDataContainer().has(StackDisplay.NAMED)) return;
        item.customName(null);
        item.setCustomNameVisible(false);
        item.getPersistentDataContainer().remove(StackDisplay.NAMED);
    }

    // ------------------------------------------------------------------ merging

    /// Whether an item may merge: not blacklisted, not a display item or one named by a player or plugin.
    private boolean eligible(Item item) {
        if (item.isDead() || item.getPickupDelay() >= NEVER || item.isInsideVehicle() || !item.getPassengers().isEmpty()) {
            return false;
        }
        if (item.customName() != null && !item.getPersistentDataContainer().has(StackDisplay.NAMED)) return false;
        ItemStack stack = item.getItemStack();
        return !stack.isEmpty() && !cfg.blacklist().contains(stack.getType());
    }

    private boolean alike(Item a, Item b) {
        return a != b && Objects.equals(a.getOwner(), b.getOwner()) && a.getItemStack().isSimilar(b.getItemStack());
    }

    /// Moves as much of `from` into `into` as fits. Removes `from` if all of it moved.
    /// @return how many moved
    private int merge(Item into, Item from) {
        int have = total(from);
        int moved = Math.min(cfg.maxSize() - total(into), have);
        if (moved <= 0) return 0;
        setTotal(into, total(into) + moved);
        into.setPickupDelay(Math.max(into.getPickupDelay(), from.getPickupDelay()));
        into.setTicksLived(Math.max(1, Math.min(into.getTicksLived(), from.getTicksLived())));
        if (moved == have) {
            // Cleared first, so a refill scheduled for `from` doesn't spawn its extra again.
            from.getPersistentDataContainer().remove(EXTRA);
            from.remove();
        } else {
            setTotal(from, have - moved);
        }
        return moved;
    }

    /// The fullest alike item within the merge radius that has room, or null.
    private Item findTarget(Item item, Location at) {
        double r = cfg.mergeRadius();
        if (r <= 0) return null;
        Item best = null;
        for (Item other : at.getWorld().getNearbyEntitiesByType(Item.class, at, r)) {
            if (other == item || !other.isValid() || !eligible(other) || !alike(other, item)) continue;
            int t = total(other);
            if (t >= cfg.maxSize()) continue;
            if (best == null || t > total(best)) best = other;
        }
        return best;
    }

    /// Every `merge-interval` ticks, merges items that have come near each other.
    @Override
    public void run() {
        int budget = cfg.maxChecksPerRun();
        for (World w : Bukkit.getWorlds()) {
            List<Item> items = List.copyOf(w.getEntitiesByClass(Item.class));
            if (items.isEmpty()) continue;
            int start = cursor % items.size();
            for (int i = 0; i < items.size() && budget > 0; i++, budget--) {
                Item item = items.get((start + i) % items.size());
                if (!item.isValid() || !eligible(item) || total(item) >= cfg.maxSize()) continue;
                Item target = findTarget(item, item.getLocation());
                if (target == null) continue;
                if (total(target) >= total(item)) merge(target, item);
                else merge(item, target);
            }
            cursor = start + Math.min(items.size(), cfg.maxChecksPerRun());
        }
    }

    /// A new item joins an alike one nearby. Items a player throws are left to land first.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(ItemSpawnEvent event) {
        if (internalSpawns > 0) return;
        Item item = event.getEntity();
        if (!eligible(item)) return;
        if (item.getThrower() == null) {
            Item target = findTarget(item, event.getLocation());
            if (target != null) {
                int have = total(item);
                int moved = Math.min(cfg.maxSize() - total(target), have);
                setTotal(target, total(target) + moved);
                if (moved == have) {
                    event.setCancelled(true);
                    return;
                }
                setTotal(item, have - moved);
                return;
            }
        }
        label(item);
    }

    /// Vanilla merges only up to the item's stack size, and doesn't know about the extra, so this plugin merges
    /// instead.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMerge(ItemMergeEvent event) {
        Item from = event.getEntity(), into = event.getTarget();
        boolean ours = eligible(from) && eligible(into);
        if (!ours && extra(from) == 0 && extra(into) == 0) {
            refillLater(into);
            return;
        }
        event.setCancelled(true);
        if (ours && alike(into, from)) merge(into, from);
    }

    // ------------------------------------------------------------------ picking up

    /// Players pick up the whole stack at once, as much as fits in their inventory.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerPickup(PlayerAttemptPickupItemEvent event) {
        Item item = event.getItem();
        int extra = extra(item);
        if (extra == 0) return;
        Player player = event.getPlayer();
        if (!player.getCanPickupItems() || (item.getOwner() != null && !item.getOwner().equals(player.getUniqueId()))) {
            return;
        }
        event.setCancelled(true);
        ItemStack proto = item.getItemStack();
        int max = Math.max(1, proto.getMaxStackSize());
        int total = proto.getAmount() + extra;
        int given = 0;
        while (given < total) {
            int n = Math.min(max, total - given);
            int left = player.getInventory().addItem(proto.asQuantity(n)).values().stream().mapToInt(ItemStack::getAmount).sum();
            given += n - left;
            if (left > 0) break;
        }
        if (given == 0) return;
        player.incrementStatistic(Statistic.PICKUP, proto.getType(), given);
        player.playPickupItemAnimation(item, Math.min(given, max));
        if (given == total) {
            item.getPersistentDataContainer().remove(EXTRA);
            item.remove();
        } else {
            setTotal(item, total - given);
        }
    }

    /// Mobs and players (without extra) take from the entity's item the vanilla way; the extra refills it.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        refillLater(event.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHopperPickup(InventoryPickupItemEvent event) {
        refillLater(event.getItem());
    }

    /// Next tick, refills the item from its extra and relabels it, or, if it was all taken, drops its extra as a
    /// new item where it was.
    private void refillLater(Item item) {
        if (!pending.add(item.getUniqueId())) return;
        // Taken now, as an item picked up whole is left empty.
        ItemStack proto = item.getItemStack().clone();
        Bukkit.getScheduler().runTask(plugin, () -> {
            pending.remove(item.getUniqueId());
            int extra = extra(item);
            if (item.isValid()) {
                setTotal(item, item.getItemStack().getAmount() + extra);
            } else if (extra > 0) {
                item.getPersistentDataContainer().remove(EXTRA);
                spawn(item.getLocation(), proto, extra);
            }
        });
    }

    private void spawn(Location at, ItemStack proto, int total) {
        internalSpawns++;
        try {
            at.getWorld().dropItem(at, proto.asOne(), i -> {
                i.setVelocity(new Vector());
                i.setPickupDelay(0);
                setTotal(i, total);
            });
        } finally {
            internalSpawns--;
        }
    }
}
