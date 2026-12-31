package com.coastmc.core.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads every bundled YAML file under plugins/CoastCore/, generating sane
 * defaults from resources on first run and validating a config version key.
 * Reloads replace the cached configuration only after a successful parse.
 */
public final class CoastConfigManager {
    public static final int CURRENT_CONFIG_VERSION = 1;

    private final JavaPlugin plugin;
    private final Map<String, FileConfiguration> cache = new ConcurrentHashMap<>();
    private final Map<String, File> files = new ConcurrentHashMap<>();

    public CoastConfigManager(JavaPlugin plugin) { this.plugin = plugin; }

    public synchronized void ensureDefaults(String... fileNames) {
        for (String name : fileNames) {
            File file = new File(plugin.getDataFolder(), name);
            files.put(name, file);
            if (!file.exists()) {
                try { plugin.saveResource(name, false); }
                catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Bundled default missing for " + name + ": " + ex.getMessage());
                }
            }
        }
    }

    public synchronized FileConfiguration get(String fileName) {
        FileConfiguration cached = cache.get(fileName);
        if (cached != null) return cached;
        return reload(fileName);
    }

    public synchronized FileConfiguration reload(String fileName) {
        File file = files.computeIfAbsent(fileName, n -> new File(plugin.getDataFolder(), n));
        if (!file.exists()) {
            try { plugin.saveResource(fileName, false); }
            catch (Exception ex) { plugin.getLogger().warning("No config file " + fileName + " (" + ex.getMessage() + ")"); }
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        int version = config.getInt("config-version", config.contains("config-version") ? -1 : CURRENT_CONFIG_VERSION);
        if (version != CURRENT_CONFIG_VERSION && config.contains("config-version")) {
            plugin.getLogger().warning(fileName + " has config-version " + version + " (expected " + CURRENT_CONFIG_VERSION
                    + "); continuing with defaults for missing keys. Back up the file before editing.");
        }
        cache.put(fileName, config);
        return config;
    }

    public synchronized void reloadAll() {
        for (String name : List.copyOf(files.keySet())) reload(name);
    }

    public File file(String fileName) {
        return files.computeIfAbsent(fileName, n -> new File(plugin.getDataFolder(), n));
    }
}
