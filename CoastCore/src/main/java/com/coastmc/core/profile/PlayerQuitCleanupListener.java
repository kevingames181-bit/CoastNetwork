package com.coastmc.core.profile;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerQuitCleanupListener implements Listener {
    private final CoastCorePlugin plugin;
    public PlayerQuitCleanupListener(CoastCorePlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.scoreboards().shutdownPlayer(event.getPlayer().getUniqueId());
        plugin.bridgeClient().clearPlayer(event.getPlayer().getUniqueId());
    }
}
