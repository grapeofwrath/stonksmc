package dev.grapeofwrath.stonksmc;

import dev.grapeofwrath.stonksmc.stacking.ItemStacking;
import dev.grapeofwrath.stonksmc.stacking.MobStacking;
import dev.grapeofwrath.stonksmc.stacking.SpawnerStacking;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/// StonksMC: server features for a Purpur server: mob, item and spawner stacking.
public final class StonksMC extends JavaPlugin {
    private static StonksMC instance;
    private MobStacking stacking;
    private ItemStacking items;
    private SpawnerStacking spawners;

    public static StonksMC instance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        if (!new File(getDataFolder(), "mobs.yml").exists()) saveResource("mobs.yml", false);
        if (!Bukkit.getName().equalsIgnoreCase("Purpur")) {
            if (getConfig().getBoolean("require-purpur", false)) {
                getLogger().severe("This server is " + Bukkit.getName() + ", not Purpur, and require-purpur is on: disabling");
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
            getLogger().warning("This server is " + Bukkit.getName() + ", not Purpur; StonksMC is built and tested for Purpur");
        }
        stacking = new MobStacking(this);
        stacking.enable(getConfig(), mobsFile());
        items = new ItemStacking(this);
        items.enable(getConfig());
        spawners = new SpawnerStacking(this, stacking);
        spawners.enable(getConfig());
    }

    @Override
    public void onDisable() {
        if (spawners != null) spawners.disable();
        if (items != null) items.disable();
        if (stacking != null) stacking.disable();
        instance = null;
    }

    /// Re-reads config.yml and mobs.yml and applies them.
    public void reload() {
        reloadConfig();
        if (stacking != null) stacking.reload(getConfig(), mobsFile());
        if (items != null) items.reload(getConfig());
        if (spawners != null) spawners.reload(getConfig());
    }

    public MobStacking stacking() {
        return stacking;
    }

    private YamlConfiguration mobsFile() {
        return YamlConfiguration.loadConfiguration(new File(getDataFolder(), "mobs.yml"));
    }
}
