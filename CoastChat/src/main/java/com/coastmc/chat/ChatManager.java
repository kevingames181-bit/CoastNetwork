package com.coastmc.chat;

import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ignore lists (persisted), reply targets, cooldowns, word filter and
 * repeating-message anti-spam. Chat rendering lives in ChatListener.
 */
public final class ChatManager {
    private final ChatPlugin plugin;
    private final CoastCorePlugin core;
    private final StorageProvider storage;
    private final Map<UUID, Set<UUID>> ignores = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> replyTargets = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMessageAt = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastMessageText = new ConcurrentHashMap<>();
    private final Object lock = new Object();

    public ChatManager(ChatPlugin plugin, CoastCorePlugin core, StorageProvider storage) {
        this.plugin = plugin; this.core = core; this.storage = storage;
        loadIgnores();
    }

    private void loadIgnores() {
        try {
            Map<String, Object> data = storage.loadSync("ignores");
            for (Map.Entry<String, Object> e : data.entrySet()) {
                Set<UUID> set = ConcurrentHashMap.newKeySet();
                for (String id : YamlMaps.getStringList(data, e.getKey())) {
                    try { set.add(UUID.fromString(id)); } catch (Exception ignored) {}
                }
                ignores.put(UUID.fromString(e.getKey()), set);
            }
        } catch (Exception ex) { plugin.getLogger().warning("Ignore load failed: " + ex.getMessage()); }
    }

    private void saveIgnores() {
        synchronized (lock) {
            Map<String, Object> data = new LinkedHashMap<>();
            for (Map.Entry<UUID, Set<UUID>> e : ignores.entrySet()) {
                List<String> ids = new ArrayList<>();
                for (UUID id : e.getValue()) ids.add(id.toString());
                data.put(e.getKey().toString(), ids);
            }
            storage.save("ignores", data);
        }
    }

    public boolean ignores(UUID viewer, UUID target) {
        return ignores.getOrDefault(viewer, Set.of()).contains(target);
    }

    public boolean toggleIgnore(UUID viewer, UUID target) {
        Set<UUID> set = ignores.computeIfAbsent(viewer, k -> ConcurrentHashMap.newKeySet());
        boolean now;
        if (set.contains(target)) { set.remove(target); now = false; } else { set.add(target); now = true; }
        saveIgnores();
        return now;
    }

    public void setReply(UUID from, UUID to) { replyTargets.put(from, to); }
    public Optional<UUID> replyTarget(UUID from) { return Optional.ofNullable(replyTargets.get(from)); }

    public boolean filtered(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        for (String word : plugin.getConfig().getStringList("word-filter"))
            if (!word.isBlank() && lower.contains(word.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    /** @return true when allowed; records the attempt on success. Staff bypass permission skips checks. */
    public boolean allowMessage(Player player, String message) {
        if (player.hasPermission("coast.chat.bypass-cooldown")) return true;
        long now = System.currentTimeMillis();
        long cooldownMs = Math.max(0, plugin.getConfig().getLong("cooldown-seconds", 1)) * 1000L;
        Long last = lastMessageAt.get(player.getUniqueId());
        if (last != null && now - last < cooldownMs) return false;
        if (plugin.getConfig().getBoolean("anti-spam.enabled", true)) {
            String prev = lastMessageText.get(player.getUniqueId());
            long windowMs = Math.max(1, plugin.getConfig().getLong("anti-spam.repeat-window-seconds", 10)) * 1000L;
            if (prev != null && prev.equalsIgnoreCase(message) && last != null && now - last < windowMs) return false;
        }
        lastMessageAt.put(player.getUniqueId(), now);
        lastMessageText.put(player.getUniqueId(), message);
        return true;
    }

    public boolean isGlobalChannel(Player player) {
        return core.profiles().cached(player.getUniqueId())
                .map(p -> p.getPreferences().isGlobalChat()).orElse(true);
    }

    public Component formatMessage(Player sender, String rawMessage, boolean local) {
        String template = plugin.getConfig().getString(local ? "local-format" : "format",
                "<gray>%player_prefix%%player_name%</gray><gray>: </gray>");
        Map<String, String> vals = core.placeholderValues(sender, Map.of(
                "player_name", sender.getName(),
                "player_prefix", prefixOf(sender)));
        Component head = ChatUtil.parse(core.resolve(template, sender), vals);
        return head.append(Component.text(rawMessage));
    }

    private String prefixOf(Player player) {
        var ranks = core.tab().rankProvider();
        if (ranks == null) return "";
        try { String p = ranks.prefix(player); return p == null ? "" : p; } catch (Exception ex) { return ""; }
    }

    public void sendPrivate(Player sender, Player target, String message) {
        setReply(sender.getUniqueId(), target.getUniqueId());
        setReply(target.getUniqueId(), sender.getUniqueId());
        Component toTarget = ChatUtil.parse("<gray>[PM]</gray> <#C084FC>" + escape(sender.getName()) + "</#C084FC><gray> » </gray>")
                .append(Component.text(message));
        Component toSender = ChatUtil.parse("<gray>[PM to</gray> <#C084FC>" + escape(target.getName()) + "</#C084FC><gray>]</gray> ")
                .append(Component.text(message));
        target.sendMessage(toTarget);
        sender.sendMessage(toSender);
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    public void shutdown() { storage.shutdown(); }
}
