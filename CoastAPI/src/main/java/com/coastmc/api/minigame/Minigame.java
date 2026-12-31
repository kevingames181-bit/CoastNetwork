package com.coastmc.api.minigame;

import java.util.UUID;

/**
 * Lifecycle contract every CoastMC minigame implements. Game modules translate
 * platform events (Bukkit listeners / arena controllers) into these calls.
 */
public interface Minigame {
    String id();
    String displayName();
    int minPlayers();
    int maxPlayers();

    void onGameCreate(GameContext context);
    void onGameStart(GameContext context);
    void onRoundStart(GameContext context);
    void onPlayerJoin(GameContext context, UUID player);
    void onPlayerLeave(GameContext context, UUID player);
    void onPlayerDeath(GameContext context, UUID player);
    void onPlayerEliminate(GameContext context, UUID player);
    void onRoundEnd(GameContext context);
    void onGameEnd(GameContext context);
    void onGameReset(GameContext context);
}
