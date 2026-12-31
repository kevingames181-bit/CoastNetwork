package com.coastmc.npc;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Central NPC registry backed by ArmorStand entities (no Citizens dependency).
 * Persisted in npcs.yml; each NPC carries its id, name, skin username, and a
 * list of click actions (COMMAND:/SERVER:/GROUP:/QUEUE:/MENU:/MESSAGE:).
 * Look-at-player head rotation is handled by the core NPC visuals helper.
 */
public final class NpcManager {
    public record NpcDefinition(String id, String name, String skin, Location location, List<String> actions) {}

    private final NpcPlugin plugin;
    private final CoastCorePlugin core;
    private final File file;
    private final Map<String, NpcDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, org.bukkit.entity.ArmorStand> spawned = new HashMap<>();

    public NpcManager(NpcPlugin plugin, CoastCorePlugin core) {
        this.plugin = plugin; this.core = core;
        this.file = new File(plugin.getDataFolder(), "npcs.yml");
        load();
    }

    public synchronized void load() {
        definitions.clear();
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        var section = yaml.getConfigurationSection("npcs");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            var sec = section.getConfigurationSection(id);
            if (sec == null) continue;
            World world = Bukkit.getWorld(sec.getString("world", "world"));
            if (world == null) { plugin.getLogger().warning("NPC " + id + ": world missing, skipped"); continue; }
            Location loc = new Location(world, sec.getDouble("x"), sec.getDouble("y"), sec.getDouble("z"),
                    (float) sec.getDouble("yaw"), (float) sec.getDouble("pitch"));
            definitions.put(id, new NpcDefinition(id, sec.getString("name", id),
                    sec.getString("skin", ""), loc, sec.getStringList("actions")));
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("config-version", 1);
        for (NpcDefinition def : definitions.values()) {
            String path = "npcs." + def.id();
            yaml.set(path + ".name", def.name());
            yaml.set(path + ".skin", def.skin());
            yaml.set(path + ".world", def.location().getWorld() == null ? "world" : def.location().getWorld().getName());
            yaml.set(path + ".x", def.location().getX());
            yaml.set(path + ".y", def.location().getY());
            yaml.set(path + ".z", def.location().getZ());
            yaml.set(path + ".yaw", (double) def.location().getYaw());
            yaml.set(path + ".pitch", (double) def.location().getPitch());
            yaml.set(path + ".actions", def.actions());
        }
        try { yaml.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("Failed to save npcs.yml: " + ex.getMessage()); }
    }

    public synchronized Collection<NpcDefinition> all() { return List.copyOf(definitions.values()); }
    public synchronized Optional<NpcDefinition> get(String id) { return Optional.ofNullable(definitions.get(id)); }

    public synchronized boolean create(String id, String name, String skin, Location location, List<String> actions) {
        if (!id.matches("[A-Za-z0-9_-]{1,32}")) return false;
        definitions.put(id, new NpcDefinition(id, name, skin, location.clone(), List.copyOf(actions)));
        save();
        respawn(id);
        return true;
    }

    public synchronized boolean remove(String id) {
        boolean existed = definitions.remove(id) != null;
        if (existed) { save(); despawn(id); }
        return existed;
    }

    public void spawnAll() { definitions.keySet().forEach(this::respawn); }

    private void respawn(String id) {
        despawn(id);
        NpcDefinition def = definitions.get(id);
        if (def == null) return;
        if (def.location().getWorld() == null) return;
        var stand = def.location().getWorld().spawn(def.location(), org.bukkit.entity.ArmorStand.class, s -> {
            s.setCustomNameVisible(true);
            s.customName(ChatUtil.parse(def.name(), Map.of()));
            s.setMarker(false);
            s.setGravity(false);
            s.setVisible(false);
            s.setBasePlate(false);
            s.setInvulnerable(true);
            s.getPersistentDataContainer().set(npcKey(), org.bukkit.persistence.PersistentDataType.STRING, id);
        });
        spawned.put(id, stand);
        // Register the visual with the core NPC service (textured head + label).
        if (core.npcs() != null) {
            try {
                core.npcs().create(def.id(), def.location(), def.name(), List.of(def.name()), def.actions(), def.skin());
            } catch (Exception ignored) {}
        }
    }

    private void despawn(String id) {
        var stand = spawned.remove(id);
        if (stand != null && stand.isValid()) stand.remove();
        // Keep the core NPC entry: it carries the textured head visual.
    }

    public String npcIdOf(org.bukkit.entity.Entity entity) {
        if (entity == null) return null;
        return entity.getPersistentDataContainer().get(npcKey(), org.bukkit.persistence.PersistentDataType.STRING);
    }

    private org.bukkit.NamespacedKey npcKey() { return new NamespacedKey(plugin, "coast_npc"); }

    public void execute(Player player, NpcDefinition def) {
        for (String raw : def.actions()) {
            int split = raw.indexOf(':');
            String type = (split > 0 ? raw.substring(0, split) : raw).toUpperCase(Locale.ROOT);
            String value = split > 0 ? raw.substring(split + 1).trim() : "";
            switch (type) {
                case "COMMAND" -> player.performCommand(value.startsWith("/") ? value.substring(1) : value);
                case "SERVER" -> core.bridgeClient().transfer(player, value, false);
                case "GROUP" -> core.bridgeClient().transfer(player, value, true);
                case "QUEUE" -> core.bridgeClient().queueJoin(player, value);
                case "MENU" -> player.performCommand("menu " + value);
                case "MESSAGE" -> player.sendMessage(ChatUtil.parse(value, Map.of("player_name", player.getName())));
                default -> plugin.getLogger().warning("Unknown NPC action '" + type + "' for " + def.id());
            }
        }
    }

    public void shutdown() { new ArrayList<>(spawned.keySet()).forEach(this::despawn); }
}
