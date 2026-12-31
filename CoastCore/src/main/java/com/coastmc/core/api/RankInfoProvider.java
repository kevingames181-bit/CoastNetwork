package com.coastmc.core.api;

import org.bukkit.entity.Player;

/**
 * Synchronous rank display contract used by scoreboard/tab/chat formatting.
 * CoastPermissions registers an implementation through the Bukkit ServicesManager;
 * without it players render with the plain default display.
 */
public interface RankInfoProvider {
    String primaryGroup(Player player);
    String prefix(Player player);
    String suffix(Player player);
    int sortWeight(Player player);
}
