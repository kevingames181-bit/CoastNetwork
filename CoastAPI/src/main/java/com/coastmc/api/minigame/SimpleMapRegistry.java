package com.coastmc.api.minigame;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class SimpleMapRegistry implements MapRegistry {
    private final Map<String, Map<String, MapInfo>> byGame = new ConcurrentHashMap<>();

    @Override public void register(MapInfo map) {
        byGame.computeIfAbsent(map.getGamemode().toLowerCase(Locale.ROOT), k -> new ConcurrentHashMap<>())
              .put(map.getName().toLowerCase(Locale.ROOT), map);
    }
    @Override public Optional<MapInfo> get(String gamemode, String name) {
        Map<String, MapInfo> maps = byGame.get(gamemode.toLowerCase(Locale.ROOT));
        return maps == null ? Optional.empty() : Optional.ofNullable(maps.get(name.toLowerCase(Locale.ROOT)));
    }
    @Override public List<MapInfo> list(String gamemode) {
        Map<String, MapInfo> maps = byGame.get(gamemode.toLowerCase(Locale.ROOT));
        if (maps == null) return List.of();
        List<MapInfo> out = new ArrayList<>(maps.values());
        out.sort(Comparator.comparing(MapInfo::getName));
        return out;
    }
    @Override public boolean remove(String gamemode, String name) {
        Map<String, MapInfo> maps = byGame.get(gamemode.toLowerCase(Locale.ROOT));
        return maps != null && maps.remove(name.toLowerCase(Locale.ROOT)) != null;
    }
    @Override public List<String> mapNames(String gamemode) {
        List<String> out = new ArrayList<>();
        for (MapInfo m : list(gamemode)) if (m.isEnabled()) out.add(m.getName());
        return out;
    }
}
