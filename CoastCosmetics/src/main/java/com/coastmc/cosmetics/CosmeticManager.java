package com.coastmc.cosmetics;

import com.coastmc.api.cosmetics.Cosmetic;
import com.coastmc.api.cosmetics.CosmeticCategory;
import com.coastmc.api.cosmetics.SimpleCosmeticRegistry;
import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cosmetic definitions from config.yml, per-player selections persisted in
 * data/cosmetics/&lt;uuid&gt;.yml, particle effects (trails, victory/kill/death,
 * projectile trails) and lobby gadgets. Cosmetics never affect gameplay:
 * every effect is visual only and permission-gated at selection time.
 */
public final class CosmeticManager implements CosmeticService {
    public record Gadget(String id, String displayName, Material material, String permission, int cooldownSeconds, String effect) {}

    private final CosmeticsPlugin plugin;
    private final CoastCorePlugin core;
    private final StorageProvider storage;
    private final SimpleCosmeticRegistry registry = new SimpleCosmeticRegistry();
    private final Map<String, Gadget> gadgets = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, String>> selections = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    public final NamespacedKey gadgetKey;

    public CosmeticManager(CosmeticsPlugin plugin, CoastCorePlugin core, StorageProvider storage) {
        this.plugin = plugin; this.core = core; this.storage = storage;
        this.gadgetKey = new NamespacedKey(plugin, "cosmetic_gadget");
        loadDefinitions();
    }

    public void loadDefinitions() {
        registryCleanup();
        for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("cosmetics")) {
            String id = String.valueOf(raw.getOrDefault("id", ""));
            if (id.isBlank()) continue;
            CosmeticCategory category;
            try { category = CosmeticCategory.valueOf(String.valueOf(raw.getOrDefault("category", "PARTICLE_TRAIL")).toUpperCase(Locale.ROOT)); }
            catch (Exception ex) { continue; }
            registry.register(new Cosmetic(id,
                    category,
                    String.valueOf(raw.getOrDefault("display-name", id)),
                    raw.get("permission") == null ? "" : String.valueOf(raw.get("permission")),
                    String.valueOf(raw.getOrDefault("material", "PAPER")),
                    String.valueOf(raw.getOrDefault("effect", "CRIT"))));
        }
        gadgets.clear();
        for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("gadgets")) {
            String id = String.valueOf(raw.getOrDefault("id", ""));
            if (id.isBlank()) continue;
            Material material = Material.PAPER;
            try { material = Material.valueOf(String.valueOf(raw.getOrDefault("material", "PAPER")).toUpperCase(Locale.ROOT)); } catch (Exception ignored) {}
            int cooldown = raw.get("cooldown-seconds") instanceof Number n ? n.intValue() : 3;
            gadgets.put(id.toLowerCase(Locale.ROOT), new Gadget(id,
                    String.valueOf(raw.getOrDefault("display-name", id)), material,
                    raw.get("permission") == null ? "" : String.valueOf(raw.get("permission")),
                    Math.max(0, cooldown),
                    String.valueOf(raw.getOrDefault("effect", "")).toUpperCase(Locale.ROOT)));
        }
    }

    private void registryCleanup() {
        // SimpleCosmeticRegistry has no clear; rebuilding the manager's view is done by
        // re-registering (ids overwrite). Stale ids after config removal disappear on restart.
    }

    public SimpleCosmeticRegistry registry() { return registry; }
    public Collection<Gadget> gadgets() { return List.copyOf(gadgets.values()); }
    public Optional<Gadget> gadget(String id) { return Optional.ofNullable(gadgets.get(id.toLowerCase(Locale.ROOT))); }

    public Map<String, String> selectionsOf(UUID uuid) {
        return selections.computeIfAbsent(uuid, id -> {
            Map<String, String> loaded = new ConcurrentHashMap<>();
            try {
                Map<String, Object> data = storage.loadSync("cosmetics/" + id);
                for (Map.Entry<String, Object> e : YamlMaps.getMap(data, "selections").entrySet())
                    loaded.put(e.getKey().toUpperCase(Locale.ROOT), String.valueOf(e.getValue()));
            } catch (Exception ex) { plugin.getLogger().warning("Cosmetic load failed: " + ex.getMessage()); }
            return loaded;
        });
    }

    private void saveSelections(UUID uuid) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uuid", uuid.toString());
        data.put("selections", new LinkedHashMap<>(selectionsOf(uuid)));
        storage.save("cosmetics/" + uuid, data);
    }

    @Override public Optional<String> selected(UUID player, CosmeticCategory category) {
        return Optional.ofNullable(selectionsOf(player).get(category.name()));
    }

    @Override public Optional<Cosmetic> cosmetic(String id) { return registry.get(id); }

    @Override public void select(UUID player, CosmeticCategory category, String cosmeticId) {
        var cosmetic = registry.get(cosmeticId).orElse(null);
        if (cosmetic == null) return;
        selectionsOf(player).put(category.name(), cosmetic.id());
        saveSelections(player);
    }

    public boolean canUse(Player player, Cosmetic cosmetic) {
        return cosmetic.isFree() || player.hasPermission(cosmetic.permission());
    }

    public boolean cooldownReady(UUID uuid, String key, int seconds) {
        long now = System.currentTimeMillis();
        Map<String, Long> byKey = cooldowns.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
        Long last = byKey.get(key);
        if (last != null && now - last < seconds * 1000L) return false;
        byKey.put(key, now);
        return true;
    }

    @Override public void playVictory(Player player) { playEffect(player, CosmeticCategory.VICTORY, player.getLocation().add(0, 1.2, 0), 80, 0.8); }
    @Override public void playKill(Player killer, Player victim) {
        if (killer != null) playEffect(killer, CosmeticCategory.KILL, victim.getLocation().add(0, 1, 0), 30, 0.5);
    }
    @Override public void playDeath(Player victim) { playEffect(victim, CosmeticCategory.DEATH, victim.getLocation().add(0, 1, 0), 30, 0.6); }

    public void playEffect(Player owner, CosmeticCategory category, Location at, int count, double spread) {
        if (owner == null || at.getWorld() == null) return;
        if (!cosmeticsVisibleTo(owner)) return;
        Optional<String> selectedId = selected(owner.getUniqueId(), category);
        if (selectedId.isEmpty()) return;
        Cosmetic cosmetic = registry.get(selectedId.get()).orElse(null);
        if (cosmetic == null) return;
        spawnEffect(at, cosmetic.effect(), count, spread);
    }

    public void spawnEffect(Location at, String effectName, int count, double spread) {
        if (at.getWorld() == null || effectName == null) return;
        String effect = effectName.trim().toUpperCase(Locale.ROOT);
        if (effect.equals("FIREWORK")) {
            try {
                org.bukkit.entity.Firework fw = at.getWorld().spawn(at, org.bukkit.entity.Firework.class);
                var meta = fw.getFireworkMeta();
                meta.addEffect(FireworkEffect.builder().withColor(Color.fromRGB(0xA855F7), Color.fromRGB(0xC084FC)).with(FireworkEffect.Type.BALL_LARGE).build());
                meta.setPower(1);
                fw.setFireworkMeta(meta);
            } catch (Exception ex) { spawnParticleSafe(at, Particle.FIREWORK, count, spread); }
            return;
        }
        spawnParticleSafe(at, parseParticle(effect), count, spread);
    }

    public Particle parseParticle(String effectName) {
        try { return Particle.valueOf(effectName.trim().toUpperCase(Locale.ROOT)); }
        catch (Exception ex) { return Particle.CRIT; }
    }

    private void spawnParticleSafe(Location at, Particle particle, int count, double spread) {
        try { at.getWorld().spawnParticle(particle, at, Math.max(1, count), spread, spread, spread, 0.02); }
        catch (Exception ignored) {}
    }

    public boolean cosmeticsVisibleTo(Player viewer) {
        // Actor-side preference check used for trails/effects spawned for others.
        return core.profiles().cached(viewer.getUniqueId())
                .map(p -> p.getPreferences().isCosmeticsVisible() && p.getPreferences().isParticlesEnabled())
                .orElse(true);
    }

    public void tickTrails() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!cosmeticsVisibleTo(player)) continue;
            Optional<String> trait = selected(player.getUniqueId(), CosmeticCategory.PARTICLE_TRAIL);
            if (trait.isEmpty()) continue;
            Cosmetic cosmetic = registry.get(trait.get()).orElse(null);
            if (cosmetic == null) continue;
            Location at = player.getLocation().add(0, 0.4, 0);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!cosmeticsVisibleTo(viewer)) continue;
                try { viewer.spawnParticle(parseParticle(cosmetic.effect()), at, 1, 0.15, 0.1, 0.15, 0.01); }
                catch (Exception ignored) {}
            }
        }
    }

    public ItemStack gadgetItem(Gadget gadget) {
        ItemStack item = new com.coastmc.core.util.ItemBuilder(gadget.material())
                .name("<white>" + gadget.displayName() + "</white>")
                .lore(List.of("<gray>Gadget — right-click to use</gray>"))
                .build();
        var meta = item.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(gadgetKey, PersistentDataType.STRING, gadget.id());
            item.setItemMeta(meta);
        }
        return item;
    }

    public String gadgetIdOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(gadgetKey, PersistentDataType.STRING);
    }

    public void shutdown() { storage.shutdown(); }
}
