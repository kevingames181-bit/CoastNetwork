package com.coastmc.core.game;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks every block changed inside an arena instance (captured lazily before
 * the first change) plus entities spawned during the match, so resetting an
 * arena is a precise restore instead of a world copy.
 */
public final class ArenaBlockTracker {
    private final Map<Location, BlockData> originals = new ConcurrentHashMap<>();
    private final Set<UUID> spawnedEntities = ConcurrentHashMap.newKeySet();

    public void capture(Block block) {
        Location key = block.getLocation();
        originals.computeIfAbsent(key, k -> block.getBlockData().clone());
    }

    public void capture(Location location) {
        if (location != null && location.getWorld() != null) capture(location.getBlock());
    }

    public void trackEntity(Entity entity) {
        if (entity != null) spawnedEntities.add(entity.getUniqueId());
    }

    public int trackedBlocks() { return originals.size(); }

    public void reset() {
        for (Map.Entry<Location, BlockData> e : originals.entrySet()) {
            Location loc = e.getKey();
            if (loc.getWorld() == null) continue;
            try { loc.getBlock().setBlockData(e.getValue().clone(), false); }
            catch (Exception ignored) {}
        }
        originals.clear();
        for (UUID id : spawnedEntities) {
            java.util.Optional.ofNullable(org.bukkit.Bukkit.getEntity(id)).ifPresent(e -> {
                if (!e.getType().isAlive() || e instanceof org.bukkit.entity.Player) return;
                try { e.remove(); } catch (Exception ignored) {}
            });
        }
        spawnedEntities.clear();
    }
}
