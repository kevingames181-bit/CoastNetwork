package com.coastmc.core.map;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.minigame.MapInfo;
import com.coastmc.api.minigame.SimpleMapRegistry;
import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/**
 * Map definitions persisted in data/maps.yml (gamemode -> map -> fields).
 * Administrators register/edit maps with /map from in-game; game modules read
 * them through the shared SimpleMapRegistry at runtime.
 */
public final class MapManager {
    private final SimpleMapRegistry registry = new SimpleMapRegistry();

    public SimpleMapRegistry registry() { return registry; }

    public synchronized void load() {
        Map<String, Object> data = CoastAPI.storage().loadSync("maps");
        for (Map.Entry<String, Object> gameEntry : data.entrySet()) {
            KNOWN_GAMES.add(gameEntry.getKey().toLowerCase(Locale.ROOT));
            Map<String, Object> games = YamlMaps.getMap(data, gameEntry.getKey());
            for (Map.Entry<String, Object> mapEntry : games.entrySet()) {
                MapInfo info = MapInfo.fromMap(mapEntry.getKey(), YamlMaps.getMap(games, mapEntry.getKey()));
                info.setGamemode(gameEntry.getKey());
                registry.register(info);
            }
        }
    }

    public synchronized void save() {
        Map<String, Object> data = new LinkedHashMap<>();
        Set<String> games = new TreeSet<>();
        for (String g : allGamemodes()) games.add(g);
        for (String game : games) {
            Map<String, Object> maps = new LinkedHashMap<>();
            for (MapInfo info : registry.list(game)) maps.put(info.getName(), info.toMap());
            data.put(game, maps);
        }
        CoastAPI.storage().save("maps", data);
    }

    private Set<String> allGamemodes() {
        Set<String> out = new HashSet<>();
        // Registry has no gamemode enumeration; tracked games are provided by callers via known set below.
        out.addAll(KNOWN_GAMES);
        return out;
    }

    private static final Set<String> KNOWN_GAMES = ConcurrentKnownGamesHolder.GAMES;

    private static final class ConcurrentKnownGamesHolder {
        static final Set<String> GAMES = new java.util.concurrent.CopyOnWriteArraySet<>(List.of("global", "trialx", "bridge", "ffa"));
    }

    public void registerGame(String gamemode) { KNOWN_GAMES.add(gamemode.toLowerCase(Locale.ROOT)); }
}
