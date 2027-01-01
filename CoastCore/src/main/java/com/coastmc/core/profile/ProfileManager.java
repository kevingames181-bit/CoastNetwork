package com.coastmc.core.profile;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.model.PlayerProfile;
import com.coastmc.api.profile.ProfileService;
import com.coastmc.api.storage.YamlMaps;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;

/**
 * UUID-keyed player profiles backed by the CoastAPI YAML storage provider:
 * plugins/CoastCore/data/players/&lt;uuid&gt;.yml plus a names index for offline lookups.
 */
public final class ProfileManager implements ProfileService {
    private final JavaPlugin plugin;
    private final Map<UUID, PlayerProfile> cache = new ConcurrentHashMap<>();
    private final List<BiPredicate<Player, Player>> hideRules = new java.util.concurrent.CopyOnWriteArrayList<>();

    public ProfileManager(JavaPlugin plugin) { this.plugin = plugin; }

    /** Extra modules (e.g. staff vanish) register rules: true means the viewer should not see the target. */
    public void registerHideRule(BiPredicate<Player, Player> rule) { hideRules.add(rule); }

    public boolean hiddenFrom(CommandSender viewer, Player target) {
        if (!(viewer instanceof Player player) || player.equals(target)) return false;
        for (BiPredicate<Player, Player> rule : hideRules) {
            try { if (rule.test(player, target)) return true; }
            catch (Exception ignored) {}
        }
        return false;
    }

    public Player visiblePlayer(CommandSender viewer, String name) {
        Player player = Bukkit.getPlayerExact(name);
        return player == null || hiddenFrom(viewer, player) ? null : player;
    }

    public List<String> completeNames(CommandSender sender, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getName().toLowerCase(Locale.ROOT).startsWith(lower) && !hiddenFrom(sender, player)) out.add(player.getName());
        return out;
    }

    public String serverName() {
        String configured = plugin.getConfig().getString("server.name", "");
        return configured == null || configured.isBlank() ? Bukkit.getServer().getName() : configured;
    }
    public String serverType() {
        String configured = plugin.getConfig().getString("server.type", "LOBBY");
        return configured == null || configured.isBlank() ? "LOBBY" : configured.toUpperCase(Locale.ROOT);
    }

    @Override
    public Optional<PlayerProfile> cached(UUID uuid) { return Optional.ofNullable(cache.get(uuid)); }

    @Override
    public CompletableFuture<Optional<PlayerProfile>> get(UUID uuid) {
        PlayerProfile hit = cache.get(uuid);
        if (hit != null) return CompletableFuture.completedFuture(Optional.of(hit));
        return CoastAPI.storage().load("players/" + uuid).thenApply(map -> {
            if (map == null || map.isEmpty()) return Optional.empty();
            PlayerProfile profile = PlayerProfile.fromMap(map);
            cache.put(uuid, profile);
            return Optional.of(profile);
        });
    }

    @Override
    public CompletableFuture<PlayerProfile> getOrCreate(UUID uuid, String username) {
        return get(uuid).thenApply(found -> {
            PlayerProfile profile = found.orElseGet(() -> new PlayerProfile(uuid, username));
            profile.setUsername(username);
            profile.setLastLogin(System.currentTimeMillis());
            profile.setLastSeen(System.currentTimeMillis());
            profile.setCurrentServer(serverName());
            cache.put(uuid, profile);
            updateNameIndex(profile);
            return profile;
        });
    }

    private synchronized void updateNameIndex(PlayerProfile profile) {
        try {
            Map<String, Object> names = CoastAPI.storage().loadSync("names");
            String uuid = profile.getUuid().toString();
            if (uuid.equals(names.put(profile.getUsername().toLowerCase(Locale.ROOT), uuid))) return;
            CoastAPI.storage().saveSync("names", names);
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to update name index: " + ex.getMessage());
        }
    }

    @Override
    public CompletableFuture<Void> save(PlayerProfile profile) {
        cache.put(profile.getUuid(), profile);
        return CoastAPI.storage().save("players/" + profile.getUuid(), profile.toMap());
    }

    public void saveSync(PlayerProfile profile) {
        try { CoastAPI.storage().saveSync("players/" + profile.getUuid(), profile.toMap()); }
        catch (Exception ex) { plugin.getLogger().warning("Failed to save profile " + profile.getUuid() + ": " + ex.getMessage()); }
    }

    @Override
    public CompletableFuture<Optional<UUID>> uuidByName(String username) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> names = CoastAPI.storage().loadSync("names");
                String id = YamlMaps.getString(names, username.toLowerCase(Locale.ROOT), "");
                if (!id.isBlank()) return Optional.of(UUID.fromString(id));
            } catch (Exception ignored) {}
            // Fallback: scan player files (handles pre-index data).
            for (String section : CoastAPI.storage().listSections("players")) {
                try {
                    Map<String, Object> data = CoastAPI.storage().loadSync("players/" + section);
                    if (username.equalsIgnoreCase(YamlMaps.getString(data, "username", "")))
                        return Optional.of(UUID.fromString(section));
                } catch (Exception ignored) {}
            }
            return Optional.empty();
        });
    }

    @Override
    public CompletableFuture<Optional<PlayerProfile>> byName(String username) {
        return uuidByName(username).thenCompose(uuid -> uuid.isEmpty()
                ? CompletableFuture.completedFuture(Optional.empty()) : get(uuid.get()));
    }

    @Override public void invalidate(UUID uuid) { cache.remove(uuid); }

    public void onJoin(Player player) {
        getOrCreate(player.getUniqueId(), player.getName()).whenComplete((profile, err) -> {
            if (err != null) {
                plugin.getLogger().warning("Profile load failed for " + player.getName() + ": " + err.getMessage());
                return;
            }
            save(profile);
            Bukkit.getScheduler().runTask(plugin, () -> refreshVisibility());
        });
    }

    public void onQuit(Player player) {
        cached(player.getUniqueId()).ifPresent(profile -> {
            profile.setLastSeen(System.currentTimeMillis());
            profile.setCurrentServer("");
            saveSync(profile);
        });
    }

    /** One minute of playtime for every online profile; persisted every fifth tick. */
    public void tickPlaytime(int tickCount) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            cached(player.getUniqueId()).ifPresent(p -> p.addPlaytimeSeconds(60));
            if (tickCount % 5 == 0) cached(player.getUniqueId()).ifPresent(this::saveSync);
        }
    }

    public void refreshVisibility() {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player viewer : online) {
            boolean viewerHidesAll = cached(viewer.getUniqueId())
                    .map(p -> !p.getPreferences().isPlayerVisibility()).orElse(false);
            for (Player target : online) {
                if (viewer.equals(target)) continue;
                if (viewerHidesAll || hiddenFrom(viewer, target)) viewer.hidePlayer(plugin, target);
                else viewer.showPlayer(plugin, target);
            }
        }
    }

    public void saveAllSync() {
        for (PlayerProfile profile : cache.values()) saveSync(profile);
    }
}
