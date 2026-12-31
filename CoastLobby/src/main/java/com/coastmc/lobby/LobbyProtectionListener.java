package com.coastmc.lobby;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;

public final class LobbyProtectionListener implements Listener {
    private final LobbyPlugin plugin;
    public LobbyProtectionListener(LobbyPlugin plugin) { this.plugin = plugin; }

    private boolean canBuild(Player player) {
        return player.hasPermission("coast.lobby.admin")
                && (player.getGameMode() == org.bukkit.GameMode.CREATIVE || plugin.getConfig().getBoolean("protection.allow-admin-survival", false));
    }
    private boolean enabled(String key) { return plugin.getConfig().getBoolean("protection." + key, true); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent event) { plugin.manager().onJoin(event.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (enabled("block-break") && !canBuild(event.getPlayer())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (enabled("block-place") && !canBuild(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        String itemId = plugin.manager().lobbyItemId(event.getItem());
        if (itemId != null && event.getAction().isRightClick()) {
            event.setCancelled(true);
            plugin.manager().executeAction(player, plugin.manager().actionFor(itemId));
            return;
        }
        if (enabled("interact") && !canBuild(player) && event.getClickedBlock() != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (enabled("damage") && event.getEntity() instanceof Player) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (enabled("drop") && !event.getPlayer().hasPermission("coast.lobby.admin")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (enabled("pickup") && event.getEntity() instanceof Player p && !p.hasPermission("coast.lobby.admin")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(EntityExhaustionEvent event) {
        if (enabled("hunger")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVoid(PlayerMoveEvent event) {
        double voidY = plugin.getConfig().getDouble("protection.void-teleport-y", -10);
        if (event.getTo().getY() < voidY) {
            plugin.manager().spawn().ifPresent(spawn -> event.getPlayer().teleport(spawn));
        }
    }
}
