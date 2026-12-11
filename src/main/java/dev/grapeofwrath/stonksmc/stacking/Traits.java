package dev.grapeofwrath.stonksmc.stacking;

import dev.grapeofwrath.stonksmc.compat.LevelledMobsCompat;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/// Whether two mobs of one type are alike enough to share a stack.
final class Traits {
    /// Getters that tell a mob's look apart (cat type, horse colour and style, frog variant...). Looked up per
    /// class once, so new mobs with a `getVariant` are covered without changes here.
    private static final List<String> VARIANT_GETTERS = List.of(
            "getVariant", "getCatType", "getFoxType", "getRabbitType", "getColor", "getStyle",
            "getBodyColor", "getPattern", "getPatternColor", "getCollarColor");
    private static final Map<Class<?>, List<Method>> VARIANTS = new ConcurrentHashMap<>();
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Traits() {}

    /// @param bReason b's spawn reason (b may not be spawned yet)
    static boolean match(Mob a, Mob b, MobSettings.Match m, SpawnReason bReason, boolean levelled, int tolerance) {
        if (m.age() && a instanceof Ageable x && b instanceof Ageable y && x.isAdult() != y.isAdult()) return false;
        // Bred animals wait out their cooldown apart, so the rest of a stack can still be fed. Animals in love
        // never merge, not even with each other: they'd become one mob with no partner to breed with.
        if (m.age() && a instanceof Animals x && b instanceof Animals y
                && ((x.getAge() > 0) != (y.getAge() > 0) || x.isLoveMode() || y.isLoveMode())) {
            return false;
        }
        if (a instanceof Sheep x && b instanceof Sheep y) {
            if (m.sheepColor() && x.getColor() != y.getColor()) return false;
            if (m.sheared() && x.isSheared() != y.isSheared()) return false;
        }
        if (m.villager()) {
            if (a instanceof Villager x && b instanceof Villager y && (!x.getProfession().equals(y.getProfession())
                    || !x.getVillagerType().equals(y.getVillagerType()) || x.getVillagerLevel() != y.getVillagerLevel())) {
                return false;
            }
            if (a instanceof ZombieVillager x && b instanceof ZombieVillager y && (!Objects.equals(x.getVillagerProfession(), y.getVillagerProfession())
                    || !Objects.equals(x.getVillagerType(), y.getVillagerType()))) {
                return false;
            }
        }
        if (m.slimeSize() && a instanceof Slime x && b instanceof Slime y && x.getSize() != y.getSize()) return false;
        if (m.variant() && !sameVariant(a, b)) return false;
        if (m.equipment() && !sameEquipment(a.getEquipment(), b.getEquipment())) return false;
        if (m.spawnReason() && fromSpawner(a.getEntitySpawnReason()) != fromSpawner(bReason)) return false;
        if (levelled && m.level()) {
            Integer x = LevelledMobsCompat.level(a);
            Integer y = LevelledMobsCompat.level(b);
            if ((x == null) != (y == null)) return false;
            if (x != null && Math.abs(x - y) > tolerance) return false;
        }
        return true;
    }

    /// Spawner and trial-spawner mobs are kept apart from the rest; other spawn reasons all mix.
    static boolean fromSpawner(SpawnReason reason) {
        return reason == SpawnReason.SPAWNER || reason == SpawnReason.TRIAL_SPAWNER;
    }

    private static boolean sameVariant(Mob a, Mob b) {
        for (Method getter : VARIANTS.computeIfAbsent(a.getClass(), Traits::variantGetters)) {
            try {
                if (!Objects.equals(getter.invoke(a), getter.invoke(b))) return false;
            } catch (ReflectiveOperationException | RuntimeException _) {
                // A getter that can't be read doesn't tell mobs apart.
            }
        }
        return true;
    }

    private static List<Method> variantGetters(Class<?> cls) {
        List<Method> out = new ArrayList<>();
        for (Class<?> api : cls.getInterfaces()) collect(api, out);
        return List.copyOf(out);
    }

    /// Finds the getters on the API interfaces (not the server class, whose methods may not be accessible).
    private static void collect(Class<?> api, List<Method> out) {
        for (String name : VARIANT_GETTERS) {
            try {
                Method m = api.getMethod(name);
                if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() == void.class) continue;
                if (out.stream().noneMatch(o -> o.getName().equals(name))) out.add(m);
            } catch (NoSuchMethodException _) {
                // not on this type
            }
        }
    }

    private static boolean sameEquipment(EntityEquipment a, EntityEquipment b) {
        if (a == null || b == null) return a == b;
        for (EquipmentSlot slot : SLOTS) {
            var x = a.getItem(slot);
            var y = b.getItem(slot);
            boolean xe = x.isEmpty();
            boolean ye = y.isEmpty();
            if (xe != ye || (!xe && !x.isSimilar(y))) return false;
        }
        return true;
    }
}
