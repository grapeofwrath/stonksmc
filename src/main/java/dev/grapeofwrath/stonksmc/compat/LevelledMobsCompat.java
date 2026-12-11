package dev.grapeofwrath.stonksmc.compat;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

/// LevelledMobs support with no code dependency: LevelledMobs keeps a mob's level in its persistent data
/// as `levelledmobs:level` (as ArdanBorn's Morgul wound reads it).
public final class LevelledMobsCompat {
    private static final NamespacedKey LEVEL = new NamespacedKey("levelledmobs", "level");

    private LevelledMobsCompat() {}

    public static boolean installed() {
        return Bukkit.getPluginManager().isPluginEnabled("LevelledMobs");
    }

    /// The mob's LevelledMobs level, or null if it has none.
    public static Integer level(Entity entity) {
        return entity.getPersistentDataContainer().get(LEVEL, PersistentDataType.INTEGER);
    }
}
