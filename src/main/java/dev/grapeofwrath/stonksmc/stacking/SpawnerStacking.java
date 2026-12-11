package dev.grapeofwrath.stonksmc.stacking;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Spawners of the same mob stack into one block: right-clicking a spawner with an alike spawner item adds it
/// (sneak to place it beside instead). The size is kept in the spawner's persistent data
/// (`stonksmc:spawner_stack`). A stack of n spawns n times the mobs: each mob it spawns comes as a mob stack of
/// n, where that mob stacks. Breaking or blowing up a stack takes one spawner off it.
public final class SpawnerStacking implements Listener {
    static final NamespacedKey SIZE = new NamespacedKey("stonksmc", "spawner_stack");
    /// On text displays that are spawner stack labels.
    static final NamespacedKey LABEL = new NamespacedKey("stonksmc", "spawner_label");
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern PURPUR_TYPE = Pattern.compile(
            "\"?Purpur\\.SpawnData\"?:\\{\"?SpawnData\"?:\\{\"?entity\"?:\\{[^{}]*?\"?id\"?:\"([^\"]+)\"");

    public record Settings(boolean enabled, int maxSize, String format, double offset) {
        static Settings load(ConfigurationSection root) {
            ConfigurationSection s = root.getConfigurationSection("spawner-stacking");
            if (s == null) s = new MemoryConfiguration();
            return new Settings(
                    s.getBoolean("enabled", true),
                    Math.max(1, s.getInt("max-size", 64)),
                    s.getString("display.format", "<yellow>x<size></yellow> <white><type> Spawner</white>"),
                    s.getDouble("display.offset", 1.2));
        }
    }

    private final JavaPlugin plugin;
    private final MobStacking mobs;
    private Settings cfg;
    private boolean registered;
    private BukkitTask sweep;

    public SpawnerStacking(JavaPlugin plugin, MobStacking mobs) {
        this.plugin = plugin;
        this.mobs = mobs;
    }

    public void enable(ConfigurationSection config) {
        cfg = Settings.load(config);
        if (!cfg.enabled()) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        registered = true;
        for (World w : Bukkit.getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) labelChunk(c);
        }
        sweep = Bukkit.getScheduler().runTaskTimer(plugin, this::removeStrayLabels, 100, 100);
    }

    /// Stops stacking and removes the labels; sizes stay in the spawners' data.
    public void disable() {
        if (registered) HandlerList.unregisterAll(this);
        registered = false;
        if (sweep != null) sweep.cancel();
        sweep = null;
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay t : w.getEntitiesByClass(TextDisplay.class)) {
                if (t.getPersistentDataContainer().has(LABEL)) t.remove();
            }
        }
    }

    public void reload(ConfigurationSection config) {
        disable();
        enable(config);
    }

    public static int size(CreatureSpawner spawner) {
        Integer n = spawner.getPersistentDataContainer().get(SIZE, PersistentDataType.INTEGER);
        return n == null || n < 1 ? 1 : n;
    }

    private void setSize(CreatureSpawner spawner, int size) {
        if (size <= 1) spawner.getPersistentDataContainer().remove(SIZE);
        else spawner.getPersistentDataContainer().set(SIZE, PersistentDataType.INTEGER, size);
        spawner.update(true, false);
        label(spawner.getBlock());
    }

    // ------------------------------------------------------------------ labels

    /// Puts the right label above a spawner, or takes it away from a single one (or a block that's no spawner).
    private void label(Block block) {
        TextDisplay label = findLabel(block);
        int size = block.getState(false) instanceof CreatureSpawner s ? size(s) : 1;
        if (size <= 1) {
            if (label != null) label.remove();
            return;
        }
        if (label == null) {
            label = block.getWorld().spawn(labelAt(block), TextDisplay.class, t -> {
                t.setPersistent(false);
                t.setBillboard(Display.Billboard.CENTER);
                t.setBackgroundColor(Color.fromARGB(64, 0, 0, 0));
                t.setShadowed(true);
                t.getPersistentDataContainer().set(LABEL, PersistentDataType.BOOLEAN, true);
            });
        }
        EntityType type = ((CreatureSpawner) block.getState(false)).getSpawnedType();
        label.text(MM.deserialize(cfg.format(),
                Placeholder.unparsed("size", Integer.toString(size)),
                Placeholder.unparsed("max", Integer.toString(cfg.maxSize())),
                Placeholder.component("type", type == null ? Component.text("Empty") : Component.translatable(type))));
    }

    private Location labelAt(Block block) {
        return block.getLocation().add(0.5, cfg.offset(), 0.5);
    }

    private TextDisplay findLabel(Block block) {
        for (TextDisplay t : block.getWorld().getNearbyEntitiesByType(TextDisplay.class, labelAt(block), 0.25)) {
            if (t.getPersistentDataContainer().has(LABEL)) return t;
        }
        return null;
    }

    /// Removes labels whose spawner is gone or no longer a stack (removed by a command or another plugin).
    private void removeStrayLabels() {
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay t : w.getEntitiesByClass(TextDisplay.class)) {
                if (!t.getPersistentDataContainer().has(LABEL)) continue;
                Block block = t.getLocation().subtract(0, cfg.offset(), 0).getBlock();
                if (!(block.getState(false) instanceof CreatureSpawner s) || size(s) <= 1) t.remove();
            }
        }
    }

    private void labelChunk(Chunk chunk) {
        for (BlockState state : chunk.getTileEntities(b -> b.getType() == Material.SPAWNER, false)) {
            if (state instanceof CreatureSpawner s && size(s) > 1) label(s.getBlock());
        }
    }

    /// Labels aren't saved with the world, so loaded stacks get theirs back.
    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        labelChunk(event.getChunk());
    }

    // ------------------------------------------------------------------ stacking and breaking

    /// Right-clicking a spawner with an alike spawner adds it to the stack, unless sneaking or the stack is full.
    /// A spawn egg can't change the mob of a stack.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || block.getType() != Material.SPAWNER) return;
        if (!(block.getState(false) instanceof CreatureSpawner spawner)) return;
        ItemStack item = event.getItem();
        if (item == null) return;
        if (item.getType().name().endsWith("_SPAWN_EGG")) {
            if (size(spawner) > 1) event.setCancelled(true);
            return;
        }
        Player player = event.getPlayer();
        if (item.getType() != Material.SPAWNER || player.isSneaking()) return;
        if (!Objects.equals(spawnedType(item), spawner.getSpawnedType()) || size(spawner) >= cfg.maxSize()) return;
        event.setCancelled(true);
        setSize(spawner, size(spawner) + 1);
        if (player.getGameMode() != GameMode.CREATIVE) item.subtract();
        player.swingHand(event.getHand());
        block.getWorld().playSound(block.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
    }

    /// The mob a spawner item places: from vanilla's `SpawnData`, or `Purpur.SpawnData` on spawners dropped by
    /// Purpur's silk touch, which Bukkit's item meta doesn't read (so it's found in the item's block entity data).
    @SuppressWarnings("deprecation") // Bukkit.getUnsafe
    private static EntityType spawnedType(ItemStack item) {
        if (item.getItemMeta() instanceof BlockStateMeta meta && meta.hasBlockState()
                && meta.getBlockState() instanceof CreatureSpawner s && s.getSpawnedType() != null) {
            return s.getSpawnedType();
        }
        JsonObject json = Bukkit.getUnsafe().serializeItemAsJson(item);
        if (!(json.get("components") instanceof JsonObject components)) return null;
        JsonElement data = components.get("minecraft:block_entity_data");
        if (data == null) return null;
        // SNBT in a string, or JSON: either way the id follows Purpur.SpawnData -> SpawnData -> entity.
        Matcher m = PURPUR_TYPE.matcher(data.isJsonPrimitive() ? data.getAsString() : data.toString());
        if (!m.find()) return null;
        NamespacedKey key = NamespacedKey.fromString(m.group(1));
        return key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENTITY_TYPE).get(key);
    }

    /// Breaking a stack breaks one spawner (with its usual drops): the rest are put back the next tick.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        takeOne(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().forEach(this::takeOne);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        event.blockList().forEach(this::takeOne);
    }

    private void takeOne(Block block) {
        if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner snapshot)) return;
        int size = size(snapshot);
        if (size <= 1) {
            TextDisplay label = findLabel(block);
            if (label != null) label.remove();
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getType().isAir()) {
                if (size - 1 > 1) snapshot.getPersistentDataContainer().set(SIZE, PersistentDataType.INTEGER, size - 1);
                else snapshot.getPersistentDataContainer().remove(SIZE);
                snapshot.update(true, false);
            }
            label(block);
        });
    }

    // ------------------------------------------------------------------ spawning

    /// A stack of n spawns each mob as a mob stack of n (up to the mob's max size), where the mob stacks.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawnerSpawn(SpawnerSpawnEvent event) {
        CreatureSpawner spawner = event.getSpawner();
        if (spawner == null || !(event.getEntity() instanceof Mob mob)) return;
        int size = size(spawner);
        if (size <= 1) return;
        MobSettings s = mobs.settings(mob);
        if (s == null || !s.spawnReasons().contains(SpawnReason.SPAWNER)) return;
        mob.getPersistentDataContainer().set(MobStacking.SIZE, PersistentDataType.INTEGER, Math.min(size, s.maxSize()));
    }
}
