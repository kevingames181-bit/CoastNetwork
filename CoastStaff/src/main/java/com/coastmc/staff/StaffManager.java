package com.coastmc.staff;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.game.PlayerStateSnapshot;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Staff state: vanish, freeze, staff mode (with inventory snapshot persistence
 * across disconnects via Base64-serialised ItemStacks) and the staff log.
 */
public final class StaffManager {
    private final StaffPlugin plugin;
    private final CoastCorePlugin core;
    private final StorageProvider storage;
    public final NamespacedKey itemKey;

    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> staffChatOn = ConcurrentHashMap.newKeySet();
    private final Map<UUID, PlayerStateSnapshot> staffModeSnapshots = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerStateSnapshot> pendingRestore = new ConcurrentHashMap<>();
    private final NamespacedKey staffChatCookie;
    private final ExecutorService logWriter = Executors.newSingleThreadExecutor();
    private final NetworkSync network;
    private final ChatKeys chatKeys;

    public StaffManager(StaffPlugin plugin, CoastCorePlugin core, StorageProvider storage) {
        this.plugin = plugin; this.core = core; this.storage = storage;
        this.itemKey = new NamespacedKey(plugin, "staff_item");
        this.staffChatCookie = new NamespacedKey(plugin, "staffchat");
        this.network = Bukkit.getPluginManager().isPluginEnabled("LuckPerms") ? new NetworkSync(plugin, this::onStoredFreeze, this::onBannedElsewhere) : null;
        this.chatKeys = new ChatKeys(plugin);
        loadPending();
    }

    // ---------- vanish ----------
    public boolean isVanished(UUID uuid) { return vanished.contains(uuid); }
    public boolean isFrozen(UUID uuid) { return frozen.contains(uuid); }
    public Set<UUID> vanished() { return Set.copyOf(vanished); }

    public boolean toggleVanish(Player target) {
        boolean now = !vanished.contains(target.getUniqueId());
        if (now) vanished.add(target.getUniqueId()); else vanished.remove(target.getUniqueId());
        markVanished(target, now);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer.equals(target)) continue;
            boolean canSee = viewer.hasPermission("coast.staff.see-vanished");
            if (now && !canSee) viewer.hidePlayer(plugin, target); else viewer.showPlayer(plugin, target);
        }
        if (core != null) core.profiles().refreshVisibility();
        if (!now) chatKeys.resend(target);
        return now;
    }

    private void markVanished(Player target, boolean on) {
        if (on) target.setMetadata("vanished", new FixedMetadataValue(plugin, true));
        else target.removeMetadata("vanished", plugin);
    }

    public void applyVanishForJoiner(Player joiner) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!joiner.isOnline()) return;
            for (UUID id : vanished) {
                Player target = Bukkit.getPlayer(id);
                if (target != null && !target.equals(joiner) && !joiner.hasPermission("coast.staff.see-vanished"))
                    joiner.hidePlayer(plugin, target);
            }
        }, 20L);
    }

    // ---------- freeze ----------
    public boolean toggleFreeze(Player target) {
        boolean now = !frozen.contains(target.getUniqueId());
        if (now) frozen.add(target.getUniqueId()); else frozen.remove(target.getUniqueId());
        storeFreeze(target.getUniqueId(), now);
        return now;
    }

    private CompletableFuture<Boolean> storeFreeze(UUID uuid, boolean on) {
        if (network == null) return CompletableFuture.completedFuture(false);
        return network.set(uuid, on).exceptionally(ex -> {
            plugin.getLogger().warning("Could not store the freeze of " + uuid + ": " + ex.getMessage());
            return false;
        });
    }

    public CompletableFuture<Boolean> unfreezeElsewhere(String name) {
        if (network == null) return CompletableFuture.completedFuture(false);
        return network.uuidOf(name).thenCompose(uuid ->
                uuid == null ? CompletableFuture.completedFuture(false) : storeFreeze(uuid, false));
    }

    public void onBanned(UUID uuid) {
        frozen.remove(uuid);
        storeFreeze(uuid, false);
    }

    public void announceBan(UUID uuid) { if (network != null) network.announceBan(uuid); }

    private void onBannedElsewhere(UUID uuid) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.kick(ChatUtil.parse("<red>You are banned from CoastMC.</red>"));
        });
    }

    public void restoreFreeze(Player player) {
        if (network == null || !network.isFrozen(player.getUniqueId())) return;
        frozen.add(player.getUniqueId());
        player.sendMessage(ChatUtil.message("<red>You are still frozen by staff.</red>"));
    }

    private void onStoredFreeze(UUID uuid, boolean on) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !(on ? frozen.add(uuid) : frozen.remove(uuid))) return;
        player.sendMessage(ChatUtil.message(on ? "<red>You have been frozen by staff.</red>" : "<green>You have been unfrozen.</green>"));
    }

    // ---------- staff mode ----------
    public boolean inStaffMode(UUID uuid) { return staffModeSnapshots.containsKey(uuid); }

    public boolean enterStaffMode(Player player) {
        if (inStaffMode(player.getUniqueId())) return false;
        PlayerStateSnapshot before = PlayerStateSnapshot.capture(player);
        staffModeSnapshots.put(player.getUniqueId(), before);
        savePending(player.getUniqueId(), before);
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        giveStaffItem(player, "teleport");
        giveStaffItem(player, "vanish");
        giveStaffItem(player, "exit");
        String gmName = plugin.getConfig().getString("staffmode.gamemode", "ADVENTURE");
        try { player.setGameMode(GameMode.valueOf(gmName.toUpperCase(Locale.ROOT))); } catch (Exception ex) { player.setGameMode(GameMode.ADVENTURE); }
        player.setAllowFlight(true);
        player.updateInventory();
        return true;
    }

    private void giveStaffItem(Player player, String kind) {
        String path = "staffmode.items." + kind;
        int slot = plugin.getConfig().getInt(path + ".slot", 0);
        Material material = ItemBuilder.material(plugin.getConfig().getString(path + ".material", "PAPER"), Material.PAPER);
        String name = plugin.getConfig().getString(path + ".name", kind);
        ItemStack item = new ItemBuilder(material).name(name).build();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, kind);
            item.setItemMeta(meta);
        }
        player.getInventory().setItem(slot, item);
    }

    public String staffItemKind(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }

    public boolean exitStaffMode(Player player) {
        PlayerStateSnapshot snapshot = staffModeSnapshots.remove(player.getUniqueId());
        if (snapshot == null) snapshot = pendingRestore.remove(player.getUniqueId());
        if (snapshot == null) return false;
        restoreAndForget(player, snapshot);
        return true;
    }

    private void restoreAndForget(Player player, PlayerStateSnapshot snapshot) {
        snapshot.restore(player);
        player.saveData();
        clearPending(player.getUniqueId());
    }

    /** Called on quit: persist the pre-staffmode inventory so the next join can restore it. */
    public void onQuit(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerStateSnapshot snapshot = staffModeSnapshots.remove(uuid);
        if (snapshot != null) {
            savePending(uuid, snapshot);
            pendingRestore.put(uuid, snapshot);
        }
        vanished.remove(uuid);
        markVanished(player, false);
        frozen.remove(uuid);
        staffChatOn.remove(uuid);
    }

    public void checkPendingRestore(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerStateSnapshot pending = pendingRestore.remove(uuid);
        if (pending == null) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) { pendingRestore.putIfAbsent(uuid, pending); return; }
            restoreAndForget(player, pending);
            player.sendMessage(ChatUtil.message("<gray>Your staff-mode inventory from your last session has been restored.</gray>"));
            log("staffmode-restore", player.getName(), player.getName(), "Restored inventory after disconnect during staff mode");
        }, 20L);
    }

    private void savePending(UUID uuid, PlayerStateSnapshot s) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("contents-b64", serializeContents(s.contents()));
            data.put("held-slot", s.heldSlot());
            data.put("gamemode", s.gameMode().name());
            data.put("level", s.level());
            data.put("exp", (double) s.exp());
            data.put("health", s.health());
            data.put("food", s.foodLevel());
            data.put("saturation", (double) s.saturation());
            Location loc = s.location();
            data.put("location", loc == null ? "" : String.join(",", loc.getWorld().getName(),
                    String.valueOf(loc.getX()), String.valueOf(loc.getY()), String.valueOf(loc.getZ()),
                    String.valueOf(loc.getYaw()), String.valueOf(loc.getPitch())));
            data.put("allow-flight", s.allowFlight());
            List<Object> effects = new ArrayList<>();
            for (PotionEffect e : s.effects()) {
                Map<String, Object> em = new LinkedHashMap<>();
                em.put("type", e.getType().getName());
                em.put("duration", e.getDuration());
                em.put("amplifier", e.getAmplifier());
                em.put("ambient", e.isAmbient());
                em.put("particles", e.hasParticles());
                em.put("icon", e.hasIcon());
                effects.add(em);
            }
            data.put("effects", effects);
            storage.saveSync("staffmode-pending/" + uuid, data);
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to persist staff-mode snapshot for " + uuid + ": " + ex.getMessage());
        }
    }

    private void clearPending(UUID uuid) {
        try { storage.delete("staffmode-pending/" + uuid).join(); } catch (Exception ignored) {}
    }

    private void loadPending() {
        for (String id : storage.listSections("staffmode-pending")) {
            try {
                UUID uuid = UUID.fromString(id);
                decodePending(uuid).ifPresent(s -> pendingRestore.put(uuid, s));
            } catch (Exception ex) {
                plugin.getLogger().warning("Unreadable staff-mode pending data " + id + ": " + ex.getMessage());
            }
        }
    }

    private Optional<PlayerStateSnapshot> decodePending(UUID uuid) {
        try {
            Map<String, Object> data = storage.loadSync("staffmode-pending/" + uuid);
            if (data.isEmpty()) return Optional.empty();
            ItemStack[] contents = deserializeContents(YamlMaps.getString(data, "contents-b64", ""));
            GameMode gamemode = GameMode.SURVIVAL;
            try { gamemode = GameMode.valueOf(YamlMaps.getString(data, "gamemode", "SURVIVAL")); } catch (Exception ignored) {}
            Location loc = null;
            String locText = YamlMaps.getString(data, "location", "");
            if (!locText.isBlank()) {
                String[] p = locText.split(",");
                World world = Bukkit.getWorld(p[0]);
                if (world != null && p.length >= 6)
                    loc = new Location(world, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                            Float.parseFloat(p[4]), Float.parseFloat(p[5]));
            }
            List<PotionEffect> effects = new ArrayList<>();
            Object effObj = data.get("effects");
            if (effObj instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> raw)) continue;
                    @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) raw;
                    String typeName = YamlMaps.getString(m, "type", "");
                    @SuppressWarnings("deprecation") PotionEffectType type = PotionEffectType.getByName(typeName);
                    if (type != null) effects.add(new PotionEffect(type,
                            YamlMaps.getInt(m, "duration", 0), YamlMaps.getInt(m, "amplifier", 0),
                            YamlMaps.getBoolean(m, "ambient", true), YamlMaps.getBoolean(m, "particles", true),
                            YamlMaps.getBoolean(m, "icon", true)));
                }
            }
            return Optional.of(PlayerStateSnapshot.fromData(contents,
                    YamlMaps.getInt(data, "held-slot", 0), gamemode,
                    YamlMaps.getInt(data, "level", 0), (float) YamlMaps.getDouble(data, "exp", 0),
                    YamlMaps.getDouble(data, "health", 20), YamlMaps.getInt(data, "food", 20),
                    (float) YamlMaps.getDouble(data, "saturation", 5), loc,
                    YamlMaps.getBoolean(data, "allow-flight", false), effects));
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to decode staff-mode pending data: " + ex.getMessage());
            return Optional.empty();
        }
    }

    private String serializeContents(ItemStack[] contents) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(baos)) { out.writeObject(contents); }
        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }
    private ItemStack[] deserializeContents(String b64) throws Exception {
        if (b64 == null || b64.isBlank()) return new ItemStack[0];
        byte[] bytes = Base64.getDecoder().decode(b64);
        try (BukkitObjectInputStream in = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            Object obj = in.readObject();
            return obj instanceof ItemStack[] arr ? arr : new ItemStack[0];
        }
    }

    // ---------- staff chat ----------
    public boolean inStaffChat(UUID uuid) { return staffChatOn.contains(uuid); }

    public boolean toggleStaffChat(Player player) {
        boolean now = !staffChatOn.contains(player.getUniqueId());
        setStaffChat(player, now);
        return now;
    }

    public void setStaffChat(Player player, boolean on) {
        if (on) staffChatOn.add(player.getUniqueId()); else staffChatOn.remove(player.getUniqueId());
        player.storeCookie(staffChatCookie, new byte[]{(byte) (on ? 1 : 0)});
    }

    public void restoreStaffChat(Player player) {
        if (!player.hasPermission("coast.staffchat")) return;
        player.retrieveCookie(staffChatCookie).thenAccept(data -> {
            if (data == null || data.length != 1 || data[0] != 1) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || !staffChatOn.add(player.getUniqueId())) return;
                player.sendMessage(ChatUtil.message("<gray>Staff chat is still <green>ON</green>.</gray>"));
            });
        });
    }

    public void staffChat(Player sender, String message) {
        Component line = ChatUtil.parse("<gray>[Staff]</gray> <#C084FC>" + escape(sender.getName()) + "</#C084FC><gray>: </gray>")
                .append(Component.text(message));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.equals(sender) || core.bridgeClient().receivesStaffChat(p)) p.sendMessage(line);
        }
        log("staffchat", sender.getName(), "", message);
        core.bridgeClient().staffChat(sender, message);
    }

    public void alert(Player sender, String message) {
        Component line = ChatUtil.prefix()
                .append(Component.text("[ALERT] " + message, net.kyori.adventure.text.format.NamedTextColor.YELLOW));
        for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(line);
        core.bridgeClient().send(sender, BridgeMessage.of(BridgeMessageType.ALERT, message, "other-servers"));
        log("alert", sender.getName(), "", message);
    }

    // ---------- log ----------
    public void log(String action, String actor, String target, String detail) {
        long time = System.currentTimeMillis();
        logWriter.execute(() -> {
            try {
                Map<String, Object> data = storage.loadSync("staff-log");
                List<Object> entries = new ArrayList<>();
                if (data.get("entries") instanceof List<?> list) entries.addAll(list);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("action", action);
                entry.put("actor", actor == null ? "Console" : actor);
                entry.put("target", target == null ? "" : target);
                entry.put("detail", detail == null ? "" : detail);
                entry.put("time", time);
                entry.put("server", core.profiles().serverName());
                entries.add(entry);
                while (entries.size() > 1000) entries.remove(0);
                data.put("entries", entries);
                storage.saveSync("staff-log", data);
            } catch (Exception ex) {
                plugin.getLogger().warning("Staff log failed: " + ex.getMessage());
            }
        });
    }

    public List<Map<String, Object>> historyFor(String name) {
        return CompletableFuture.supplyAsync(() -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try {
                Map<String, Object> data = storage.loadSync("staff-log");
                if (data.get("entries") instanceof List<?> list) {
                    for (Object o : list) {
                        if (!(o instanceof Map<?, ?> raw)) continue;
                        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) raw;
                        String target = YamlMaps.getString(m, "target", "");
                        String actor = YamlMaps.getString(m, "actor", "");
                        if (target.equalsIgnoreCase(name) || actor.equalsIgnoreCase(name)) out.add(m);
                    }
                }
            } catch (Exception ignored) {}
            Collections.reverse(out);
            return out;
        }, logWriter).join();
    }

    public void shutdown() {
        for (Map.Entry<UUID, PlayerStateSnapshot> e : staffModeSnapshots.entrySet()) savePending(e.getKey(), e.getValue());
        logWriter.shutdown();
        try { logWriter.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        storage.shutdown();
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }
}
