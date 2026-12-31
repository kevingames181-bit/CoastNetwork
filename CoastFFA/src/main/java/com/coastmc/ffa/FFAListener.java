package com.coastmc.ffa;

import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.UUID;

public final class FFAListener implements Listener {
    private final FFAPlugin plugin;
    private final FFAGame game;

    public FFAListener(FFAPlugin plugin, FFAGame game) { this.plugin = plugin; this.game = game; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) game.handleJoin(player);
        }, 40L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { game.handleQuit(event.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!game.isParticipant(victim.getUniqueId())) return;
        if (!game.isLive()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        UUID attacker = null;
        if (event.getDamager() instanceof Player p) attacker = p.getUniqueId();
        else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player p) attacker = p.getUniqueId();
        if (attacker != null && game.isParticipant(attacker) && !game.isLive()) event.setCancelled(true);
        if (event.getEntity() instanceof Player victim && game.isParticipant(victim.getUniqueId()) && !game.isLive()) event.setCancelled(true);
        if (attacker != null && game.isParticipant(attacker) && event.getEntity() instanceof Player victim
                && !game.isParticipant(victim.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        if (!game.isParticipant(victim.getUniqueId())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Player killer = victim.getKiller();
        game.handleDeath(victim.getUniqueId(), killer == null ? null : killer.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!game.isParticipant(player.getUniqueId())) return;
        var spawn = game.randomSpawn();
        if (spawn != null) event.setRespawnLocation(spawn);
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && game.isParticipant(player.getUniqueId())) game.respawnSetup(player);
        }, 5L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!game.isParticipant(player.getUniqueId()) || !game.isLive()) return;
        if (!game.insideArena(event.getTo())) player.teleport(game.clampToArena(event.getTo()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (game.isLive() && game.isParticipant(player.getUniqueId()) && game.insideArena(event.getBlock().getLocation())) {
            game.trackBlock(event.getBlock());
            return;
        }
        if (game.isParticipant(player.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (game.isLive() && game.isParticipant(player.getUniqueId()) && game.insideArena(event.getBlockPlaced().getLocation())) {
            game.trackBlock(event.getBlockPlaced());
            return;
        }
        if (game.isParticipant(player.getUniqueId())) event.setCancelled(true);
    }
}
