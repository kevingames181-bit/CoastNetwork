package com.coastmc.api.minigame;

import java.util.List;
import java.util.Optional;

public interface MapRegistry {
    void register(MapInfo map);
    Optional<MapInfo> get(String gamemode, String name);
    List<MapInfo> list(String gamemode);
    boolean remove(String gamemode, String name);
    List<String> mapNames(String gamemode);
}
