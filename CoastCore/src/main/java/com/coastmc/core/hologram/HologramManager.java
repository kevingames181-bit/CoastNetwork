package com.coastmc.core.hologram;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TextDisplay holograms persisted in data/holograms.yml.
 * Shared displays render one text for everyone; holograms containing
 * player-specific placeholders (%player_%) automatically switch to
 * per-viewer displays so values stay personalised.
 */
public final class HologramManager {
    public static final class HologramDef {
        public String id;
        public Location location;
        public List<String> lines = new ArrayList<>();
        public HologramDef(String id, Location location, List<String> lines) {
            this.id = id; this.location = location; this.lines = new ArrayList<>(lines);
        }
    }

    private final CoastCorePlugin plugin;
    private final NamespacedKey key;
    private final Map<String, HologramDef> holograms = new ConcurrentHashMap<>();
    private final Map<String, TextDisplay> shared = new ConcurrentHashMap<>();
    private final Map<String, Map<UUID, TextDisplay>> perPlayer = new ConcurrentHashMap<>();

    public HologramManager(CoastCorePlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "hologram");
    }

    public synchronized void load() {
        clearEntities();
        holograms.clear();
        Map<String, Object> data = CoastAPI.storage().loadSync("holograms");
        for (Map.Entry<String, Object> e : data.entrySet()) {
            if (!(e.getValue() instanceof Map<?, ?>)) continue;
            @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) e.getValue();
            Location loc = parseLocation(m);
            if (loc == null) continue;
            holograms.put(e.getKey(), new HologramDef(e.getKey(), loc, YamlMaps.getStringList(m, "lines")));
        }
        for (HologramDef def : holograms.values()) spawnShared(def);
    }

    public synchronized void save() {
        Map<String, Object> data = new LinkedHashMap<>();
        for (HologramDef def : holograms.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", def.location.getWorld() == null ? "" : def.location.getWorld().getName());
            m.put("x", def.location.getX()); m.put("y", def.location.getY()); m.put("z", def.location.getZ());
            m.put("yaw", def.location.getYaw()); m.put("pitch", def.location.getPitch());
            m.put("lines", new ArrayList<>(def.lines));
            data.put(def.id, m);
        }
        CoastAPI.storage().save("holograms", data);
    }

    private Location parseLocation(Map<String, Object> m) {
        World world = Bukkit.getWorld(YamlMaps.getString(m, "world", "world"));
        if (world == null) return null;
        return new Location(world, YamlMaps.getDouble(m, "x", 0), YamlMaps.getDouble(m, "y", 0), YamlMaps.getDouble(m, "z", 0),
                (float) YamlMaps.getDouble(m, "yaw", 0), (float) YamlMaps.getDouble(m, "pitch", 0));
    }

    public synchronized TextDisplay create(String id, Location location, List<String> lines) {
        HologramDef def = new HologramDef(id, location.clone(), lines);
        holograms.put(id, def);
        TextDisplay display = spawnShared(def);
        save();
        return display;
    }

    public synchronized boolean remove(String id) {
        boolean existed = holograms.remove(id) != null;
        TextDisplay sharedDisplay = shared.remove(id);
        if (sharedDisplay != null && sharedDisplay.isValid()) sharedDisplay.remove();
        Map<UUID, TextDisplay> per = perPlayer.remove(id);
        if (per != null) per.values().stream().filter(TextDisplay::isValid).forEach(TextDisplay::remove);
        save();
        return existed;
    }

    public synchronized boolean setLines(String id, List<String> lines) {
        HologramDef def = holograms.get(id);
        if (def == null) return false;
        def.lines = new ArrayList<>(lines);
        refresh(def);
        save();
        return true;
    }

    public synchronized boolean move(String id, Location location) {
        HologramDef def = holograms.get(id);
        if (def == null) return false;
        def.location = location.clone();
        TextDisplay display = shared.get(id);
        if (display != null && display.isValid()) display.teleport(location);
        save();
        return true;
    }

    public Optional<HologramDef> get(String id) { return Optional.ofNullable(holograms.get(id)); }
    public Collection<HologramDef> all() { return List.copyOf(holograms.values()); }

    private TextDisplay spawnShared(HologramDef def) {
        if (def.location.getWorld() == null) return null;
        TextDisplay display = def.location.getWorld().spawn(def.location, TextDisplay.class, entity -> {
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setAlignment(TextDisplay.TextAlignment.CENTER);
            entity.setSeeThrough(true);
            entity.setShadowed(true);
            entity.setDefaultBackground(false);
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(key, PersistentDataType.STRING, def.id);
        });
        shared.put(def.id, display);
        return display;
    }

    private boolean isPlayerSpecific(HologramDef def) {
        for (String line : def.lines) if (line.contains("%player_")) return true;
        return false;
    }

    public synchronized void refreshAll() {
        for (HologramDef def : holograms.values()) refresh(def);
    }

    private void refresh(HologramDef def) {
        boolean perPlayerMode = isPlayerSpecific(def);
        TextDisplay sharedDisplay = shared.get(def.id);
        if (sharedDisplay == null || !sharedDisplay.isValid()) sharedDisplay = spawnShared(def);
        if (sharedDisplay == null) return;
        if (perPlayerMode) {
            sharedDisplay.setVisibleByDefault(false);
            Map<UUID, TextDisplay> viewers = perPlayer.computeIfAbsent(def.id, k -> new ConcurrentHashMap<>());
            for (Player player : Bukkit.getOnlinePlayers()) {
                TextDisplay display = viewers.get(player.getUniqueId());
                if (display == null || !display.isValid()) {
                    display = player.getWorld() == def.location.getWorld()
                            ? def.location.getWorld().spawn(def.location, TextDisplay.class, e -> {
                                e.setBillboard(Display.Billboard.CENTER);
                                e.setAlignment(TextDisplay.TextAlignment.CENTER);
                                e.setSeeThrough(true);
                                e.setPersistent(false);
                            }) : null;
                    if (display != null) viewers.put(player.getUniqueId(), display);
                }
                if (display == null || !display.isValid()) continue;
                display.text(render(def.lines, player));
                showIfNear(player, def, display);
            }
        } else {
            Map<UUID, TextDisplay> viewers = perPlayer.remove(def.id);
            if (viewers != null) viewers.values().stream().filter(TextDisplay::isValid).forEach(TextDisplay::remove);
            sharedDisplay.setVisibleByDefault(true);
            Player context = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
            sharedDisplay.text(render(def.lines, context));
        }
    }

    public synchronized void refreshVisibility() {
        int viewBlocks = Math.max(8, plugin.getConfig().getInt("holograms.view-distance", 32));
        for (HologramDef def : holograms.values()) {
            if (isPlayerSpecific(def)) continue;
            TextDisplay display = shared.get(def.id);
            if (display == null) continue;
            if (!display.isValid()) { spawnShared(def); continue; }
            display.setVisibleByDefault(false);
            for (Player player : Bukkit.getOnlinePlayers())
                if (near(player, def.location, viewBlocks)) player.showEntity(plugin, display);
                else player.hideEntity(plugin, display);
        }
    }

    private void showIfNear(Player player, HologramDef def, TextDisplay display) {
        int viewBlocks = Math.max(8, plugin.getConfig().getInt("holograms.view-distance", 32));
        display.setVisibleByDefault(false);
        if (near(player, def.location, viewBlocks)) player.showEntity(plugin, display);
        else player.hideEntity(plugin, display);
    }

    private boolean near(Player player, Location loc, int blocks) {
        return loc.getWorld() != null && player.getWorld().equals(loc.getWorld())
                && player.getLocation().distanceSquared(loc) <= (double) blocks * blocks;
    }

    private Component render(List<String> lines, Player context) {
        Component out = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out = out.append(Component.newline());
            out = out.append(ChatUtil.parse(plugin.resolve(lines.get(i), context), plugin.placeholderValues(context, Map.of())));
        }
        return out;
    }

    public synchronized void clearEntities() {
        shared.values().stream().filter(TextDisplay::isValid).forEach(TextDisplay::remove);
        shared.clear();
        for (Map<UUID, TextDisplay> viewers : perPlayer.values())
            viewers.values().stream().filter(TextDisplay::isValid).forEach(TextDisplay::remove);
        perPlayer.clear();
    }

    public synchronized void shutdown() {
        save();
        clearEntities();
    }
}
