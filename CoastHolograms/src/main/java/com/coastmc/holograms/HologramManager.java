package com.coastmc.holograms;

import com.coastmc.core.CoastCorePlugin;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Persistent hologram registry (holograms.yml) on top of the core TextDisplay
 * service. Lines support placeholders (resolved by the core placeholder service)
 * and refresh periodically.
 */
public final class HologramManager {
    public record HologramDefinition(String id, Location location, List<String> lines) {}

    private final JavaPlugin plugin;
    private final CoastCorePlugin core;
    private final File file;
    private final Map<String, HologramDefinition> definitions = new LinkedHashMap<>();

    public HologramManager(JavaPlugin plugin, CoastCorePlugin core) {
        this.plugin = plugin; this.core = core;
        this.file = new File(plugin.getDataFolder(), "holograms.yml");
        load();
    }

    com.coastmc.core.hologram.HologramManager displays() { return core.holograms(); }

    public synchronized void load() {
        definitions.clear();
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        var section = yaml.getConfigurationSection("holograms");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            var sec = section.getConfigurationSection(id);
            if (sec == null) continue;
            org.bukkit.World world = Bukkit.getWorld(sec.getString("world", "world"));
            if (world == null) { plugin.getLogger().warning("Hologram " + id + ": world missing, skipped"); continue; }
            Location loc = new Location(world, sec.getDouble("x"), sec.getDouble("y"), sec.getDouble("z"));
            definitions.put(id, new HologramDefinition(id, loc, sec.getStringList("lines")));
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("config-version", 1);
        for (HologramDefinition def : definitions.values()) {
            String path = "holograms." + def.id();
            yaml.set(path + ".world", def.location().getWorld() == null ? "world" : def.location().getWorld().getName());
            yaml.set(path + ".x", def.location().getX());
            yaml.set(path + ".y", def.location().getY());
            yaml.set(path + ".z", def.location().getZ());
            yaml.set(path + ".lines", def.lines());
        }
        try { yaml.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("Failed to save holograms.yml: " + ex.getMessage()); }
    }

    public synchronized Collection<HologramDefinition> all() { return List.copyOf(definitions.values()); }
    public synchronized Optional<HologramDefinition> get(String id) { return Optional.ofNullable(definitions.get(id)); }

    public synchronized boolean create(String id, Location location, List<String> lines) {
        if (!id.matches("[A-Za-z0-9_-]{1,32}")) return false;
        int max = 30;
        List<String> safe = lines.size() > max ? new ArrayList<>(lines.subList(0, max)) : List.copyOf(lines);
        definitions.put(id, new HologramDefinition(id, location.clone(), safe));
        save();
        displays().create(id, location, safe);
        return true;
    }

    public synchronized boolean remove(String id) {
        boolean existed = definitions.remove(id) != null;
        if (existed) { save(); displays().remove(id); }
        return existed;
    }

    public void spawnAll() {
        for (HologramDefinition def : all()) displays().create(def.id(), def.location(), def.lines());
    }

    public void refreshAll() { displays().refreshAll(); }
}
