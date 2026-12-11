package dev.grapeofwrath.stonksmc.stacking;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Mob;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/// Every `merge-interval` ticks, merges nearby stacks. Checks at most `max-checks-per-run` mobs per run,
/// carrying on from where the last run stopped.
final class MergeTask implements Runnable {
    private final MobStacking stacking;
    private final Map<UUID, Integer> cursor = new HashMap<>();
    private int firstWorld;

    MergeTask(MobStacking stacking) {
        this.stacking = stacking;
    }

    @Override
    public void run() {
        int budget = stacking.config().maxChecksPerRun();
        // Each run starts at the next world, so a busy world can't use up every run's budget.
        List<World> worlds = Bukkit.getWorlds();
        if (worlds.isEmpty()) return;
        firstWorld = (firstWorld + 1) % worlds.size();
        for (int w = 0; w < worlds.size() && budget > 0; w++) {
            World world = worlds.get((firstWorld + w) % worlds.size());
            if (!stacking.config().worldEnabled(world)) continue;
            List<Mob> mobs = List.copyOf(world.getEntitiesByClass(Mob.class));
            if (mobs.isEmpty()) continue;
            int start = cursor.getOrDefault(world.getUID(), 0);
            if (start >= mobs.size()) start = 0;
            int checked = 0;
            int i = start;
            while (checked < mobs.size() && budget > 0) {
                check(mobs.get(i));
                checked++;
                budget--;
                i = (i + 1) % mobs.size();
            }
            cursor.put(world.getUID(), i);
        }
    }

    private void check(Mob mob) {
        if (!mob.isValid()) return;
        MobSettings s = stacking.settings(mob);
        if (s == null || !stacking.stackable(mob) || !stacking.settled(mob, s)) return;
        if (!s.spawnReasons().contains(mob.getEntitySpawnReason()) && MobStacking.size(mob) <= 1) return;
        if (MobStacking.size(mob) > 1 && stacking.display().missing(mob, s)) stacking.refresh(mob);
        if (MobStacking.size(mob) >= s.maxSize()) return;
        Mob target = stacking.findTarget(mob, s, mob.getEntitySpawnReason());
        if (target == null || !stacking.settled(target, s)) return;
        // The bigger stack takes the smaller.
        if (MobStacking.size(target) >= MobStacking.size(mob)) stacking.merge(target, mob, s);
        else stacking.merge(mob, target, s);
    }
}
