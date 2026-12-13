package dev.grapeofwrath.stonksmc.stacking;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.entity.Shearable;
import io.papermc.paper.event.player.PlayerPickEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Axolotl;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Frog;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Nautilus;
import org.bukkit.entity.Ocelot;
import org.bukkit.entity.Panda;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sniffer;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Turtle;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockShearEntityEvent;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/// Spawns (merge into a nearby stack, chunk cap), deaths (how many die, drops, the survivors), and the
/// interactions and transformations that must not apply to a whole stack.
final class Listeners implements Listener {
    private final MobStacking stacking;

    Listeners(MobStacking stacking) {
        this.stacking = stacking;
    }

    // ------------------------------------------------------------------ spawning

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (stacking.spawningInternally() || !(event.getEntity() instanceof Mob mob)) return;
        MobSettings s = stacking.settings(mob);
        if (s == null || !s.spawnReasons().contains(event.getSpawnReason())) return;
        // A mob from a stacked spawner already stands for several.
        int size = MobStacking.size(mob);
        // With LevelledMobs the new mob has no level yet, so it spawns and the merge task stacks it later.
        if (!stacking.levelledSupport()) {
            Mob target = stacking.findTarget(mob, s, event.getSpawnReason());
            if (target != null) {
                int moved = Math.min(size, s.maxSize() - MobStacking.size(target));
                stacking.setSize(target, MobStacking.size(target) + moved);
                if (moved == size) {
                    event.setCancelled(true);
                    return;
                }
                size -= moved;
                mob.getPersistentDataContainer().set(MobStacking.SIZE, PersistentDataType.INTEGER, size);
            }
        }
        // Bred babies skip the cap: vanilla has already put the parents on cooldown and taken the food.
        if (s.chunkCap() > 0 && event.getSpawnReason() != SpawnReason.BREEDING
                && stacking.countInChunk(mob.getLocation().getChunk(), mob) >= s.chunkCap()) {
            event.setCancelled(true);
            return;
        }
        if (size > 1) {
            Bukkit.getScheduler().runTask(stacking.plugin(), () -> {
                if (mob.isValid()) stacking.refresh(mob);
            });
        }
    }

    /// Middle-clicking a mob with a hoe shows its stack, as `/stonks stack info` does.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPick(PlayerPickEntityEvent event) {
        Player player = event.getPlayer();
        if (!(event.getEntity() instanceof Mob mob) || !Tag.ITEMS_HOES.isTagged(player.getInventory().getItemInMainHand().getType())
                || !player.hasPermission("stonksmc.stack.inspect")) {
            return;
        }
        event.setCancelled(true);
        player.sendMessage(stacking.describe(mob));
    }

    // ------------------------------------------------------------------ deaths

    /// HIGHEST, so drops and XP have already been changed by other plugins (LevelledMobs) when they're scaled.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        int size = MobStacking.size(mob);
        if (size <= 1) return;
        MobSettings s = stacking.config().mobs().get(mob.getType());

        int kills = 1;
        if (s != null) {
            var last = mob.getLastDamageCause();
            String cause = last == null ? "CUSTOM" : last.getCause().name();
            Entity causing = event.getDamageSource().getCausingEntity();
            kills = KillCount.resolve(s.kills(), size, cause, enchantLevels(causing), causing instanceof Player);
            if (kills > 1) scaleDrops(event, mob, s, kills);
        }

        stacking.display().clear(mob);
        int rest = size - kills;
        if (rest > 0) stacking.spawnCopy(mob, rest);
        mob.getPersistentDataContainer().remove(MobStacking.SIZE);
    }

    private static Map<String, Integer> enchantLevels(Entity causing) {
        if (!(causing instanceof LivingEntity attacker) || attacker.getEquipment() == null) return Map.of();
        ItemStack hand = attacker.getEquipment().getItemInMainHand();
        if (hand.isEmpty()) return Map.of();
        Map<String, Integer> out = new HashMap<>();
        hand.getEnchantments().forEach((ench, level) -> out.put(ench.key().asString(), level));
        return out;
    }

    private void scaleDrops(EntityDeathEvent event, Mob mob, MobSettings s, int kills) {
        int extra = kills - 1;
        long xp = (long) event.getDroppedExp() * kills;
        event.setDroppedExp((int) Math.min(Integer.MAX_VALUE, xp));

        var mode = s.drops().mode();
        if (stacking.levelledSupport() && dev.grapeofwrath.stonksmc.compat.LevelledMobsCompat.level(mob) != null) {
            mode = s.levelled().dropsMode();
        }
        List<ItemStack> base = event.getDrops().stream().map(ItemStack::clone).toList();
        int multiplied = extra;
        if (mode == MobSettings.DropsMode.LOOT_TABLE && mob.getLootTable() != null) {
            int rolls = Math.min(extra, s.drops().maxRolls());
            HumanEntity killer = mob.getKiller();
            var ctx = new LootContext.Builder(mob.getLocation()).lootedEntity(mob).killer(killer).build();
            for (int i = 0; i < rolls; i++) {
                for (ItemStack item : mob.getLootTable().populateLoot(ThreadLocalRandom.current(), ctx)) {
                    if (item != null && !item.isEmpty()) event.getDrops().add(item);
                }
            }
            multiplied = extra - rolls;
        }
        if (multiplied > 0) event.getDrops().addAll(multiply(base, multiplied));
    }

    /// Each item `times` over, in stacks no bigger than the item allows.
    private static List<ItemStack> multiply(List<ItemStack> items, int times) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.isEmpty()) continue;
            long total = (long) item.getAmount() * times;
            int max = Math.max(1, item.getMaxStackSize());
            while (total > 0) {
                int n = (int) Math.min(max, total);
                out.add(item.asQuantity(n));
                total -= n;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ interactions and changes

    /// Interactions that change one mob (name tag, dye, lead, bucket, saddle, curing a zombie villager) split it
    /// off the stack first, so they don't change the whole stack. Shears and breeding food work on the whole
    /// stack, as far as the shears' durability or the food in hand goes, unless `interactions` turns that off.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Mob mob) || MobStacking.size(mob) <= 1) return;
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItem(event.getHand());
        if (item == null || item.isEmpty()) return;
        MobSettings s = stacking.settings(mob);
        var whole = s == null ? new MobSettings.Interactions(false, false) : s.interactions();

        if (item.getType() == Material.SHEARS && mob instanceof Shearable) {
            if (whole.shearWholeStack()) {
                // The rest of the shearing is in onShear, once the shears' durability is known to cover the stack.
                stacking.keep(mob, Math.min(MobStacking.size(mob), usesLeft(player, item)));
            } else {
                stacking.splitOne(mob);
            }
            return;
        }
        if (mob instanceof Animals animal && animal.isBreedItem(item) && feedsAsStack(animal)) {
            if (whole.feedWholeStack() && feed(event, animal, item)) return;
            stacking.splitOne(mob);
            return;
        }
        if (!changesOne(mob, item)) return;
        stacking.splitOne(mob);
        if (item.getType() == Material.NAME_TAG) stacking.display().clear(mob);
    }

    private static boolean changesOne(Mob mob, ItemStack item) {
        Material m = item.getType();
        String name = m.name();
        return m == Material.NAME_TAG || m == Material.LEAD || m == Material.SADDLE
                || name.endsWith("_DYE") || name.endsWith("BUCKET")
                || (mob instanceof Animals a && a.isBreedItem(item))
                || (mob instanceof ZombieVillager && m == Material.GOLDEN_APPLE);
    }

    /// Animals whose feeding is plain breeding or growing up. Taming, trust, eggs, buckets and the like stay
    /// one mob at a time.
    private static boolean feedsAsStack(Animals a) {
        return !(a instanceof Tameable || a instanceof AbstractHorse || a instanceof Ocelot || a instanceof Turtle
                || a instanceof Sniffer || a instanceof Frog || a instanceof Axolotl || a instanceof Panda
                || a instanceof HappyGhast || a instanceof Nautilus);
    }

    /// How many more uses the shears in hand have (unlimited in creative or when unbreakable).
    private static int usesLeft(Player player, ItemStack item) {
        if (player.getGameMode() == GameMode.CREATIVE || item.hasData(DataComponentTypes.UNBREAKABLE)) return Integer.MAX_VALUE;
        Integer max = item.getData(DataComponentTypes.MAX_DAMAGE);
        if (max == null) return Integer.MAX_VALUE;
        Integer damage = item.getData(DataComponentTypes.DAMAGE);
        return Math.max(1, max - (damage == null ? 0 : damage));
    }

    /// Feeds as much of the stack as the food in hand allows: adults breed in pairs, babies grow up.
    /// @return whether the stack was fed (otherwise vanilla feeds one mob)
    private boolean feed(PlayerInteractEntityEvent event, Animals animal, ItemStack item) {
        Player player = event.getPlayer();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        int size = MobStacking.size(animal);
        int food = creative ? size : item.getAmount();
        int fed;
        if (animal.isAdult()) {
            if (!animal.canBreed() || animal.isLoveMode()) return false;
            fed = Math.min(size, food) / 2 * 2;
            if (fed < 2) return false;
            stacking.keep(animal, fed);
            Mob babies = stacking.spawnCopy(animal, fed / 2);
            if (babies instanceof Ageable baby) baby.setBaby();
            animal.setLoveModeTicks(0);
            animal.setAge(6000); // vanilla's breeding cooldown
            int xp = 0;
            for (int i = 0; i < fed / 2; i++) xp += ThreadLocalRandom.current().nextInt(1, 8);
            if (animal.getWorld().getGameRuleValue(GameRules.MOB_DROPS) != Boolean.FALSE) {
                int total = xp;
                animal.getWorld().spawn(animal.getLocation(), ExperienceOrb.class, orb -> orb.setExperience(total));
            }
            animal.getWorld().spawnParticle(Particle.HEART, animal.getLocation().add(0, animal.getHeight(), 0), 7, .4, .3, .4);
        } else {
            if (animal.getAgeLock()) return false;
            fed = Math.min(size, food);
            stacking.keep(animal, fed);
            int age = animal.getAge();
            animal.setAge(Math.min(0, age + (int) (-age / 20 * 0.1f) * 20)); // vanilla's growth per feeding
            animal.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, animal.getLocation().add(0, animal.getHeight(), 0), 7, .4, .3, .4);
        }
        event.setCancelled(true);
        if (!creative) item.subtract(fed);
        player.swingHand(event.getHand());
        return true;
    }

    /// Shearing a stack shears all of it (onInteract has already split off what the shears can't cover):
    /// drops for each mob, and the shears worn once per mob.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        int size = MobStacking.size(mob);
        if (size <= 1) return;
        event.setDrops(multiply(event.getDrops(), size));
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            // Vanilla wears the shears once after this event.
            event.getPlayer().damageItemStack(event.getHand(), size - 1);
        }
    }

    /// A stacked chicken lays for the stack: one egg per chicken, but no more than half the stack (rounded up).
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLay(EntityDropItemEvent event) {
        if (!(event.getEntity() instanceof Chicken chicken)) return;
        int size = MobStacking.size(chicken);
        if (size <= 1) return;
        MobSettings s = stacking.settings(chicken);
        if (s == null || !s.layWholeStack()) return;
        ItemStack egg = event.getItemDrop().getItemStack();
        if (!Tag.ITEMS_EGGS.isTagged(egg.getType())) return;
        int eggs = (size + 1) / 2;
        List<ItemStack> stacks = multiply(List.of(egg), eggs);
        event.getItemDrop().setItemStack(stacks.getFirst());
        for (ItemStack rest : stacks.subList(1, stacks.size())) {
            chicken.getWorld().dropItemNaturally(event.getItemDrop().getLocation(), rest);
        }
    }

    /// Dispensers shear one mob at a time.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDispenserShear(BlockShearEntityEvent event) {
        if (event.getEntity() instanceof Mob mob && MobStacking.size(mob) > 1) stacking.splitOne(mob);
    }

    /// A stack that turns into another mob (zombie to drowned, pig to piglin...) stays a stack.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (event.getTransformReason() == EntityTransformEvent.TransformReason.SPLIT) return;
        int size = MobStacking.size(event.getEntity());
        if (size <= 1 || !(event.getTransformedEntity() instanceof Mob into)) return;
        into.getPersistentDataContainer().set(MobStacking.SIZE, PersistentDataType.INTEGER, size);
        into.getPersistentDataContainer().remove(StackDisplay.NAMED);
        Bukkit.getScheduler().runTask(stacking.plugin(), () -> {
            if (into.isValid()) stacking.refresh(into);
        });
    }

    /// Labels never ride on their own: one that leaves its mob (death, removal) goes too.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDismount(EntityDismountEvent event) {
        if (StackDisplay.isLabel(event.getEntity())) {
            Entity label = event.getEntity();
            Bukkit.getScheduler().runTask(stacking.plugin(), () -> {
                if (label.isValid() && !label.isInsideVehicle()) label.remove();
            });
        }
    }

    /// Text-display labels aren't saved with the world, so loaded stacks get theirs back.
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (e instanceof Mob mob && MobStacking.size(mob) > 1) stacking.refresh(mob);
            else if (StackDisplay.isLabel(e) && !e.isInsideVehicle()) e.remove();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        refreshHealth(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        refreshHealth(event.getEntity());
    }

    /// Labels showing health are refreshed the tick after it changes.
    private void refreshHealth(Entity e) {
        if (!(e instanceof Mob mob) || MobStacking.size(mob) <= 1) return;
        MobSettings s = stacking.settings(mob);
        if (s == null || !(s.display().usesHealth() || stacking.display().showsHealth(mob, s))) return;
        Bukkit.getScheduler().runTask(stacking.plugin(), () -> {
            if (mob.isValid() && !mob.isDead()) stacking.refresh(mob);
        });
    }
}
