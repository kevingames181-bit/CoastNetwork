package com.coastmc.core.npc;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.bridge.BridgeClient;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive NPCs implemented as armoured stands wearing a textured player
 * head (skin supplied as a base64 textures value in YAML), labelled by a
 * floating TextDisplay. Actions: OPEN_MENU, SERVER, GROUP, QUEUE, COMMAND, MESSAGE.
 * Configured fully in data/npcs.yml — no code changes needed to add NPCs.
 */
public final class NpcManager implements Listener {
    public static final class NpcDef {
        public String id;
        public Location location;
        public String name = "NPC";
        public String skinTexture = "";
        public List<String> label = new ArrayList<>();
        public List<String> actions = new ArrayList<>();
        public NpcDef(String id, Location location) { this.id = id; this.location = location; }
    }

    private final CoastCorePlugin plugin;
    private final NamespacedKey key;
    private final Map<String, NpcDef> npcs = new ConcurrentHashMap<>();
    private final Map<String, ArmorStand> stands = new ConcurrentHashMap<>();
    private final Map<String, TextDisplay> labels = new ConcurrentHashMap<>();

    public NpcManager(CoastCorePlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "npc");
    }

    public synchronized void load() {
        clearEntities();
        npcs.clear();
        Map<String, Object> data = CoastAPI.storage().loadSync("npcs");
        for (Map.Entry<String, Object> e : data.entrySet()) {
            if (!(e.getValue() instanceof Map<?, ?>)) continue;
            @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) e.getValue();
            World world = Bukkit.getWorld(YamlMaps.getString(m, "world", "world"));
            if (world == null) continue;
            Location loc = new Location(world, YamlMaps.getDouble(m, "x", 0), YamlMaps.getDouble(m, "y", 0), YamlMaps.getDouble(m, "z", 0),
                    (float) YamlMaps.getDouble(m, "yaw", 0), (float) YamlMaps.getDouble(m, "pitch", 0));
            NpcDef def = new NpcDef(e.getKey(), loc);
            def.name = YamlMaps.getString(m, "name", e.getKey());
            def.skinTexture = YamlMaps.getString(m, "skin-texture", "");
            def.label = YamlMaps.getStringList(m, "label");
            if (def.label.isEmpty()) def.label.add("<white>" + def.name + "</white>");
            def.actions = YamlMaps.getStringList(m, "actions");
            npcs.put(def.id, def);
            spawn(def);
        }
    }

    public synchronized void save() {
        Map<String, Object> data = new LinkedHashMap<>();
        for (NpcDef def : npcs.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", def.location.getWorld() == null ? "" : def.location.getWorld().getName());
            m.put("x", def.location.getX()); m.put("y", def.location.getY()); m.put("z", def.location.getZ());
            m.put("yaw", def.location.getYaw()); m.put("pitch", def.location.getPitch());
            m.put("name", def.name);
            m.put("skin-texture", def.skinTexture);
            m.put("label", new ArrayList<>(def.label));
            m.put("actions", new ArrayList<>(def.actions));
            data.put(def.id, m);
        }
        CoastAPI.storage().save("npcs", data);
    }

    public synchronized NpcDef create(String id, Location location, String name, List<String> label, List<String> actions, String skinTexture) {
        NpcDef def = new NpcDef(id, location.clone());
        def.name = name == null || name.isBlank() ? id : name;
        def.label = label == null || label.isEmpty() ? List.of("<white>" + def.name + "</white>") : new ArrayList<>(label);
        def.actions = actions == null ? new ArrayList<>() : new ArrayList<>(actions);
        def.skinTexture = skinTexture == null ? "" : skinTexture;
        npcs.put(id, def);
        spawn(def);
        save();
        return def;
    }

    public synchronized boolean remove(String id) {
        boolean existed = npcs.remove(id) != null;
        ArmorStand stand = stands.remove(id);
        if (stand != null && stand.isValid()) stand.remove();
        TextDisplay label = labels.remove(id);
        if (label != null && label.isValid()) label.remove();
        save();
        return existed;
    }

    public Optional<NpcDef> get(String id) { return Optional.ofNullable(npcs.get(id)); }
    public Collection<NpcDef> all() { return List.copyOf(npcs.values()); }

    private void spawn(NpcDef def) {
        if (def.location.getWorld() == null) return;
        ArmorStand old = stands.get(def.id);
        if (old != null && old.isValid()) old.remove();
        ArmorStand stand = def.location.getWorld().spawn(def.location, ArmorStand.class, a -> {
            a.setInvisible(false);
            a.setBasePlate(false);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setAI(false);
            a.setCollidable(false);
            a.setCustomNameVisible(false);
            a.setPersistent(false);
            a.getPersistentDataContainer().set(key, PersistentDataType.STRING, def.id);
            if (!def.skinTexture.isBlank()) {
                ItemStack head = skullWithTexture(def.skinTexture);
                if (head != null && a.getEquipment() != null) a.getEquipment().setHelmet(head);
            }
            a.setRotation(def.location.getYaw(), def.location.getPitch());
        });
        stands.put(def.id, stand);

        TextDisplay oldLabel = labels.get(def.id);
        if (oldLabel != null && oldLabel.isValid()) oldLabel.remove();
        Location labelLoc = def.location.clone();
        labelLoc.setY(def.location.getY() + 2.4);
        TextDisplay label = def.location.getWorld().spawn(labelLoc, TextDisplay.class, t -> {
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setSeeThrough(true);
            t.setPersistent(false);
            t.getPersistentDataContainer().set(key, PersistentDataType.STRING, def.id);
        });
        label.text(renderLabel(def));
        labels.put(def.id, label);
    }

    private ItemStack skullWithTexture(String base64) {
        try {
            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            ItemMetaAccessor.setSkullTexture(skull, base64);
            return skull;
        } catch (Exception ex) {
            plugin.getLogger().warning("Invalid NPC skin texture: " + ex.getMessage());
            return null;
        }
    }

    // Small indirection so texture failures never break NPC loading.
    private static final class ItemMetaAccessor {
        static void setSkullTexture(ItemStack item, String base64) {
            if (!(item.getItemMeta() instanceof SkullMeta meta)) return;
            com.destroystokyo.paper.profile.PlayerProfile profile = Bukkit.createProfile(java.util.UUID.randomUUID());
            profile.setProperty(new com.destroystokyo.paper.profile.ProfileProperty("textures", base64));
            meta.setOwnerProfile(profile);
            item.setItemMeta(meta);
        }
    }

    private Component renderLabel(NpcDef def) {
        Component out = Component.empty();
        for (int i = 0; i < def.label.size(); i++) {
            if (i > 0) out = out.append(Component.newline());
            out = out.append(ChatUtil.parse(def.label.get(i)));
        }
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractAtEntityEvent event) {
        if (!(event.getRightClicked() instanceof ArmorStand stand)) return;
        String id = stand.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (id == null) return;
        event.setCancelled(true);
        NpcDef def = npcs.get(id);
        if (def == null || def.actions.isEmpty()) return;
        Player player = event.getPlayer();
        for (String action : def.actions) executeAction(player, action);
    }

    public void executeAction(Player player, String action) {
        if (action == null || action.isBlank()) return;
        int split = action.indexOf(':');
        String type = (split > 0 ? action.substring(0, split) : action).trim().toUpperCase(Locale.ROOT);
        String value = split > 0 ? action.substring(split + 1).trim() : "";
        BridgeClient bridge = plugin.bridgeClient();
        switch (type) {
            case "OPEN_MENU", "MENU" -> {
                if (!player.performCommand("menu " + value))
                    player.sendMessage(ChatUtil.message("<gray>Menu unavailable: <#C084FC>" + value + "</#C084FC>"));
            }
            case "SERVER" -> { if (bridge != null) bridge.transfer(player, value, false); }
            case "GROUP" -> { if (bridge != null) bridge.transfer(player, value, true); }
            case "QUEUE" -> { if (bridge != null) bridge.queueJoin(player, value); }
            case "COMMAND" -> player.performCommand(value.startsWith("/") ? value.substring(1) : value);
            case "MESSAGE" -> player.sendMessage(ChatUtil.parse(value, Map.of("player_name", player.getName())));
            case "SOUND" -> {
                try { player.playSound(player.getLocation(), Sound.valueOf(value.trim().toUpperCase(Locale.ROOT)), 1.0f, 1.0f); }
                catch (Exception ignored) {}
            }
            default -> plugin.getLogger().warning("Unknown NPC action type: " + type);
        }
    }

    public synchronized void clearEntities() {
        stands.values().stream().filter(a -> a.isValid()).forEach(a -> a.remove());
        stands.clear();
        labels.values().stream().filter(t -> t.isValid()).forEach(t -> t.remove());
        labels.clear();
    }

    public synchronized void shutdown() {
        save();
        clearEntities();
    }
}
