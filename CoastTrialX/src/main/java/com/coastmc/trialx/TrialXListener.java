package com.coastmc.trialx;

import org.bukkit.GameMode;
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
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.UUID;

public final class TrialXListener implements Listener {
    private final TrialXPlugin plugin;
    private final TrialXGame game;

    public TrialXListener(TrialXPlugin plugin, TrialXGame game) { this.plugin = plugin; this.game = game; }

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
        if (!game.isInMatch(victim.getUniqueId())) return;
        if (game.current() == null || game.current().state != TrialXGame.State.PLAYING || !game.isAliveParticipant(victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        UUID attacker = null;
        if (event.getDamager() instanceof Player p) attacker = p.getUniqueId();
        else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player p) attacker = p.getUniqueId();
        if (attacker != null && game.isInMatch(attacker) && !game.isAliveParticipant(attacker)) event.setCancelled(true);
        if (game.isInMatch(victim.getUniqueId()) && !game.isAliveParticipant(victim.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player shooter)) return;
        if (game.isInMatch(shooter.getUniqueId()) && !game.isAliveParticipant(shooter.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        if (!game.isParticipant(victim.getUniqueId())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Player killer = victim.getKiller();
        game.eliminate(victim.getUniqueId(), killer == null ? null : killer.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!game.isInMatch(player.getUniqueId())) return;
        var spec = game.spectatorLocation();
        if (spec != null) event.setRespawnLocation(spec);
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && game.isSpectator(player.getUniqueId())) player.setGameMode(GameMode.SPECTATOR);
        }, 5L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!game.isAliveParticipant(player.getUniqueId())) return;
        if (game.current() == null || game.current().state != TrialXGame.State.PLAYING) return;
        if (!game.insideArena(event.getTo())) player.teleport(game.clampToArena(event.getTo()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (game.isAliveParticipant(player.getUniqueId()) && game.current() != null
                && game.current().state == TrialXGame.State.PLAYING && game.insideArena(event.getBlock().getLocation())) {
            game.trackBlock(event.getBlock());
            return;
        }
        if (game.isInMatch(player.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (game.isAliveParticipant(player.getUniqueId()) && game.current() != null
                && game.current().state == TrialXGame.State.PLAYING && game.insideArena(event.getBlockPlaced().getLocation())) {
            game.trackBlock(event.getBlockPlaced());
            return;
        }
        if (game.isInMatch(player.getUniqueId())) event.setCancelled(true);
    }
}
