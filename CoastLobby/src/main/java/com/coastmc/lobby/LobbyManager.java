package com.coastmc.lobby;

import com.coastmc.api.storage.StorageProvider;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * Lobby spawn + join items. Spawn is persisted in this module's data store;
 * items are defined in items section of config.yml and given on join (when
 * clear-inventory-on-join is enabled) with a persistent action tag in their meta.
 */
public final class LobbyManager {
    private final LobbyPlugin plugin;
    private final CoastCorePlugin core;
    private final StorageProvider storage;
    public final NamespacedKey itemKey;
    private volatile Location spawn;

    public LobbyManager(LobbyPlugin plugin, CoastCorePlugin core, StorageProvider storage) {
        this.plugin = plugin; this.core = core; this.storage = storage;
        this.itemKey = new NamespacedKey(plugin, "lobby_item");
        loadSpawn();
    }

    private void loadSpawn() {
        try {
            Map<String, Object> data = storage.loadSync("spawn");
            if (data.isEmpty()) return;
            World world = Bukkit.getWorld(String.valueOf(data.getOrDefault("world", "world")));
            if (world == null) return;
            spawn = new Location(world,
                    num(data.get("x"), 0), num(data.get("y"), 80), num(data.get("z"), 0),
                    (float) num(data.get("yaw"), 0), (float) num(data.get("pitch"), 0));
        } catch (Exception ex) { plugin.getLogger().warning("Lobby spawn load failed: " + ex.getMessage()); }
    }

    private double num(Object o, double def) { return o instanceof Number n ? n.doubleValue() : def; }

    public Optional<Location> spawn() { return Optional.ofNullable(spawn); }

    public void setSpawn(Location location) {
        spawn = location.clone();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("world", location.getWorld() == null ? "world" : location.getWorld().getName());
        data.put("x", location.getX()); data.put("y", location.getY()); data.put("z", location.getZ());
        data.put("yaw", (double) location.getYaw()); data.put("pitch", (double) location.getPitch());
        storage.save("spawn", data);
    }

    public void onJoin(Player player) {
        if (plugin.getConfig().getBoolean("teleport-on-join", true) && spawn != null
                && !player.hasPermission("coast.lobby.admin")) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (player.isOnline()) player.teleport(spawn); }, 5L);
        }
        if (plugin.getConfig().getBoolean("clear-inventory-on-join", true)) {
            player.getInventory().clear();
        }
        giveJoinItems(player);
    }

    public void giveJoinItems(Player player) {
        for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("items")) {
            String id = String.valueOf(raw.getOrDefault("id", "item"));
            int slot = raw.get("slot") instanceof Number n ? n.intValue() : 0;
            Material material = ItemBuilder.material(String.valueOf(raw.getOrDefault("material", "PAPER")), Material.PAPER);
            String name = String.valueOf(raw.getOrDefault("name", id));
            @SuppressWarnings("unchecked") List<String> lore = raw.get("lore") instanceof List<?> l
                    ? l.stream().map(String::valueOf).toList() : List.of();
            ItemStack item = new ItemBuilder(material).name(name).lore(lore).build();
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, id);
                item.setItemMeta(meta);
            }
            if (slot >= 0 && slot < 36) player.getInventory().setItem(slot, item);
        }
        player.updateInventory();
    }

    public String lobbyItemId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }

    public String actionFor(String id) {
        for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("items"))
            if (id.equals(String.valueOf(raw.getOrDefault("id", "")))) return String.valueOf(raw.getOrDefault("action", "CLOSE"));
        return "CLOSE";
    }

    public void executeAction(Player player, String action) {
        if (action == null || action.isBlank() || action.equals("CLOSE")) return;
        int split = action.indexOf(':');
        String type = split > 0 ? action.substring(0, split).toUpperCase(Locale.ROOT) : action.toUpperCase(Locale.ROOT);
        String value = split > 0 ? action.substring(split + 1).trim() : "";
        switch (type) {
            case "OPEN_MENU", "MENU" -> {
                if (!player.performCommand("menu " + value))
                    player.sendMessage(com.coastmc.core.util.ChatUtil.message("<gray>Menu unavailable here (install CoastMenus).</gray>"));
            }
            case "COMMAND" -> player.performCommand(value.startsWith("/") ? value.substring(1) : value);
            case "SERVER" -> core.bridgeClient().transfer(player, value, false);
            case "GROUP" -> core.bridgeClient().transfer(player, value, true);
            case "QUEUE" -> core.bridgeClient().queueJoin(player, value);
            case "MESSAGE" -> player.sendMessage(com.coastmc.core.util.ChatUtil.parse(value, Map.of("player_name", player.getName())));
            default -> plugin.getLogger().warning("Unknown lobby item action: " + type);
        }
    }

    public void shutdown() { storage.shutdown(); }
}
