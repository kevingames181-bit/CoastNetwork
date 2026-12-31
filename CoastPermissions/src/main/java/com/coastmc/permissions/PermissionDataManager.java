package com.coastmc.permissions;

import com.coastmc.api.model.PermissionGroup;
import com.coastmc.api.permission.PermissionResolver;
import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.api.RankInfoProvider;
import com.coastmc.core.config.CoastConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Owns group definitions (groups.yml) and per-player assignments
 * (data/permissions/&lt;uuid&gt;.yml), resolving effective permissions through
 * the pure CoastAPI PermissionResolver and applying them as attachments.
 */
public final class PermissionDataManager implements RankInfoProvider, Listener {
    public static final class Assignment {
        public String username = "";
        public List<String> groups = new ArrayList<>();
        public Map<String, Long> groupExpiries = new HashMap<>();
        public List<String> direct = new ArrayList<>();
        public Map<String, Long> directExpiries = new HashMap<>();
    }

    private final JavaPlugin plugin;
    private final CoastCorePlugin core;
    private final CoastConfigManager configs;
    private final StorageProvider storage;
    private final Map<String, PermissionGroup> groups = new ConcurrentHashMap<>();
    private final Map<UUID, Assignment> assignments = new ConcurrentHashMap<>();
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> effectiveCache = new ConcurrentHashMap<>();

    public PermissionDataManager(JavaPlugin plugin, CoastCorePlugin core, CoastConfigManager configs, StorageProvider storage) {
        this.plugin = plugin; this.core = core; this.configs = configs; this.storage = storage;
    }

    public synchronized void loadGroups() {
        groups.clear();
        var config = configs.get("groups.yml");
        var section = config.getConfigurationSection("groups");
        if (section == null) return;
        for (String name : section.getKeys(false)) {
            Map<String, Object> map = new LinkedHashMap<>();
            var sec = section.getConfigurationSection(name);
            if (sec == null) continue;
            for (String key : sec.getKeys(false)) map.put(key, sec.get(key));
            groups.put(name.toLowerCase(Locale.ROOT), PermissionGroup.fromMap(name, map));
        }
        plugin.getLogger().info("Loaded " + groups.size() + " permission groups.");
    }

    public Collection<PermissionGroup> groups() { return List.copyOf(groups.values()); }
    public Optional<PermissionGroup> group(String name) {
        return name == null ? Optional.empty() : Optional.ofNullable(groups.get(name.toLowerCase(Locale.ROOT)));
    }
    public Set<String> groupNames() {
        Set<String> out = new TreeSet<>();
        for (PermissionGroup g : groups.values()) out.add(g.getName());
        return out;
    }

    private String section(UUID uuid) { return "permissions/" + uuid; }

    public Assignment loadSync(UUID uuid) {
        Assignment cached = assignments.get(uuid);
        if (cached != null) return cached;
        Assignment a = new Assignment();
        try {
            Map<String, Object> data = storage.loadSync(section(uuid));
            if (!data.isEmpty()) {
                a.username = YamlMaps.getString(data, "username", "");
                a.groups.addAll(YamlMaps.getStringList(data, "groups"));
                for (Map.Entry<String, Object> e : YamlMaps.getMap(data, "group-expiries").entrySet())
                    a.groupExpiries.put(e.getKey(), YamlMaps.getLong(Map.of(e.getKey(), e.getValue()), e.getKey(), 0));
                a.direct.addAll(YamlMaps.getStringList(data, "direct"));
                for (Map.Entry<String, Object> e : YamlMaps.getMap(data, "direct-expiries").entrySet())
                    a.directExpiries.put(e.getKey(), YamlMaps.getLong(Map.of(e.getKey(), e.getValue()), e.getKey(), 0));
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to load permissions for " + uuid + ": " + ex.getMessage());
        }
        assignments.put(uuid, a);
        return a;
    }

    public void saveSync(UUID uuid) {
        Assignment a = assignments.get(uuid);
        if (a == null) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uuid", uuid.toString());
        data.put("username", a.username);
        data.put("groups", new ArrayList<>(a.groups));
        data.put("group-expiries", new LinkedHashMap<>(a.groupExpiries));
        data.put("direct", new ArrayList<>(a.direct));
        data.put("direct-expiries", new LinkedHashMap<>(a.directExpiries));
        storage.saveSync(section(uuid), data);
    }

    public void saveAsync(UUID uuid) { storage.save(section(uuid), toMap(uuid)).exceptionally(ex -> null); }
    private Map<String, Object> toMap(UUID uuid) {
        Assignment a = assignments.get(uuid);
        Map<String, Object> data = new LinkedHashMap<>();
        if (a == null) return data;
        data.put("uuid", uuid.toString()); data.put("username", a.username);
        data.put("groups", new ArrayList<>(a.groups)); data.put("group-expiries", new LinkedHashMap<>(a.groupExpiries));
        data.put("direct", new ArrayList<>(a.direct)); data.put("direct-expiries", new LinkedHashMap<>(a.directExpiries));
        return data;
    }

    public Set<String> effective(UUID uuid) {
        Set<String> cached = effectiveCache.get(uuid);
        if (cached != null) return cached;
        Assignment a = loadSync(uuid);
        Set<String> eff = PermissionResolver.resolve(groups.values(), a.groups, a.groupExpiries, a.direct, a.directExpiries, System.currentTimeMillis());
        effectiveCache.put(uuid, eff);
        return eff;
    }

    public boolean has(UUID uuid, String node) { return PermissionResolver.hasPermission(effective(uuid), node); }

    private void applyIfOnline(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) apply(p);
    }

    public void apply(Player player) {
        Set<String> eff = effective(player.getUniqueId());
        PermissionAttachment old = attachments.remove(player.getUniqueId());
        if (old != null) old.remove();
        PermissionAttachment att = player.addAttachment(plugin);
        for (String node : expand(eff)) att.setPermission(node, true);
        attachments.put(player.getUniqueId(), att);
        effectiveCache.put(player.getUniqueId(), eff);
    }

    /** Expands wildcards against the known node registry; exact nodes always pass through. */
    static Set<String> expand(Set<String> effective) {
        Set<String> out = new LinkedHashSet<>();
        for (String node : effective) {
            if (node.equals("*")) { out.addAll(List.of(PermissionsPlugin.KNOWN_NODES)); continue; }
            if (node.endsWith(".*")) {
                String prefix = node.substring(0, node.length() - 1);
                for (String known : PermissionsPlugin.KNOWN_NODES) if (known.startsWith(prefix)) out.add(known);
                continue;
            }
            out.add(node);
        }
        return out;
    }

    public void reapplyAll() {
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    public void pruneExpired() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Assignment> e : assignments.entrySet()) {
            Assignment a = e.getValue();
            boolean changed = false;
            // Temporary groups: drop memberships whose expiry has passed.
            var expiredGroups = new ArrayList<String>();
            for (Map.Entry<String, Long> en : a.groupExpiries.entrySet()) if (en.getValue() <= now) expiredGroups.add(en.getKey());
            for (String g : expiredGroups) {
                a.groupExpiries.remove(g);
                a.groups.removeIf(x -> x.equalsIgnoreCase(g));
                changed = true;
            }
            // Temporary direct grants: drop nodes whose expiry has passed.
            var expiredDirect = new ArrayList<String>();
            for (Map.Entry<String, Long> en : a.directExpiries.entrySet()) if (en.getValue() <= now) expiredDirect.add(en.getKey());
            for (String d : expiredDirect) {
                a.directExpiries.remove(d);
                a.direct.removeIf(x -> x.equalsIgnoreCase(d) || x.equalsIgnoreCase("-" + d));
                changed = true;
            }
            if (changed) { saveAsync(e.getKey()); effectiveCache.remove(e.getKey()); }
        }
        for (Player p : Bukkit.getOnlinePlayers()) apply(p);
    }

    private Map<String, Long> activeGroupExpiries(Assignment a, long now) { return a.groupExpiries; }

    // ---- mutations ----
    public synchronized void setGroups(UUID uuid, List<String> newGroups) {
        Assignment a = loadSync(uuid);
        a.groups.clear(); a.groups.addAll(newGroups);
        a.groupExpiries.keySet().retainAll(new HashSet<>(newGroups));
        effectiveCache.remove(uuid); saveAsync(uuid);
        applyIfOnline(uuid);
    }
    public synchronized void addGroup(UUID uuid, String group, Long expiresAt) {
        Assignment a = loadSync(uuid);
        if (!a.groups.contains(group)) a.groups.add(group);
        if (expiresAt != null) a.groupExpiries.put(group, expiresAt); else a.groupExpiries.remove(group);
        effectiveCache.remove(uuid); saveAsync(uuid);
        applyIfOnline(uuid);
    }
    public synchronized void removeGroup(UUID uuid, String group) {
        Assignment a = loadSync(uuid);
        a.groups.removeIf(g -> g.equalsIgnoreCase(group));
        a.groupExpiries.remove(group);
        effectiveCache.remove(uuid); saveAsync(uuid);
        applyIfOnline(uuid);
    }
    public synchronized void grant(UUID uuid, String node, Long expiresAt) {
        Assignment a = loadSync(uuid);
        String clean = node.toLowerCase(Locale.ROOT);
        if (!a.direct.contains(clean)) a.direct.add(clean);
        if (expiresAt != null) a.directExpiries.put(clean, expiresAt); else a.directExpiries.remove(clean);
        effectiveCache.remove(uuid); saveAsync(uuid);
        applyIfOnline(uuid);
    }
    public synchronized void revoke(UUID uuid, String node) {
        Assignment a = loadSync(uuid);
        String clean = node.toLowerCase(Locale.ROOT);
        a.direct.removeIf(d -> d.equalsIgnoreCase(clean));
        a.directExpiries.remove(clean);
        effectiveCache.remove(uuid); saveAsync(uuid);
        applyIfOnline(uuid);
    }

    // ---- RankInfoProvider ----
    @Override public String primaryGroup(Player player) { return primaryGroupName(player.getUniqueId()); }
    @Override public String prefix(Player player) { return prefixOf(player.getUniqueId()); }
    @Override public String suffix(Player player) { return suffixOf(player.getUniqueId()); }
    @Override public int sortWeight(Player player) {
        return group(primaryGroupName(player.getUniqueId())).map(PermissionGroup::getPriority).orElse(0);
    }

    public String primaryGroupName(UUID uuid) {
        Assignment a = loadSync(uuid);
        // Resolver-based primary needs cached expiries; loadSync is cheap after first load.
        return PermissionResolver.primaryGroup(groups.values(), a.groups, a.groupExpiries, System.currentTimeMillis());
    }
    public String prefixOf(UUID uuid) {
        return group(primaryGroupName(uuid)).map(PermissionGroup::getPrefix).orElse("");
    }
    public String suffixOf(UUID uuid) {
        return group(primaryGroupName(uuid)).map(PermissionGroup::getSuffix).orElse("");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        long delay = Math.max(0, plugin.getConfig().getLong("apply-on-join-delay-ticks", 5));
        storage.load(section(player.getUniqueId())).thenAccept(map -> Bukkit.getScheduler().runTask(plugin, () -> {
            Assignment a = loadSync(player.getUniqueId());
            a.username = player.getName();
            assignments.put(player.getUniqueId(), a);
            apply(player);
            if (core != null) core.tab().refreshAll();
        }));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        saveSync(uuid);
        PermissionAttachment att = attachments.remove(uuid);
        if (att != null) att.remove();
        effectiveCache.remove(uuid);
        assignments.remove(uuid);
    }

    public void shutdown() {
        for (UUID uuid : List.copyOf(assignments.keySet())) saveSync(uuid);
        storage.shutdown();
    }
}
