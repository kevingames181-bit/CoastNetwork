package com.coastmc.cosmetics;

import com.coastmc.api.cosmetics.CosmeticCategory;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.util.Vector;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CosmeticsListener implements Listener {
    private final CosmeticsPlugin plugin;
    private final SetHolder holder = new SetHolder();

    public CosmeticsListener(CosmeticsPlugin plugin) { this.plugin = plugin; }

    private static final class SetHolder {
        final java.util.Set<UUID> tracked = ConcurrentHashMap.newKeySet();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        plugin.manager().playDeath(victim);
        Player killer = victim.getKiller();
        if (killer != null) plugin.manager().playKill(killer, victim);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player shooter)) return;
        Optional<String> selected = plugin.manager().selected(shooter.getUniqueId(), CosmeticCategory.PROJECTILE);
        if (selected.isEmpty()) return;
        var cosmetic = plugin.manager().cosmetic(selected.get()).orElse(null);
        if (cosmetic == null) return;
        Projectile projectile = event.getEntity();
        final String effect = cosmetic.effect();
        final int[] ticks = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            ticks[0]++;
            if (!projectile.isValid() || ticks[0] > 120) { task.cancel(); return; }
            plugin.manager().spawnEffect(projectile.getLocation(), effect, 2, 0.05);
        }, 1L, 2L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        String gadgetId = plugin.manager().gadgetIdOf(event.getItem());
        if (gadgetId == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        var gadget = plugin.manager().gadget(gadgetId).orElse(null);
        if (gadget == null) return;
        if (!gadget.permission().isBlank() && !player.hasPermission(gadget.permission())) {
            player.sendMessage(ChatUtil.message("<red>You do not have permission for that gadget.</red>"));
            return;
        }
        if (!plugin.manager().cooldownReady(player.getUniqueId(), "gadget:" + gadget.id(), gadget.cooldownSeconds())) {
            player.sendMessage(ChatUtil.message("<gray>Gadget cooling down...</gray>"));
            return;
        }
        switch (gadget.effect()) {
            case "ROCKET_LAUNCH" -> {
                Vector velocity = player.getLocation().getDirection().multiply(0.6);
                velocity.setY(1.1);
                player.setVelocity(velocity);
                plugin.manager().spawnEffect(player.getLocation(), "FLAME", 25, 0.4);
            }
            case "PAINTBALL" -> {
                Snowball ball = player.launchProjectile(Snowball.class);
                ball.setVelocity(player.getLocation().getDirection().multiply(1.8));
                ball.getPersistentDataContainer().set(plugin.manager().gadgetKey, org.bukkit.persistence.PersistentDataType.STRING, "paintball-hit");
                plugin.manager().spawnEffect(player.getLocation().add(0, 1.4, 0), "SNOWFLAKE", 5, 0.2);
            }
            default -> player.sendMessage(ChatUtil.message("<gray>That gadget has no defined effect.</gray>"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball)) return;
        String mark = ball.getPersistentDataContainer().get(plugin.manager().gadgetKey, org.bukkit.persistence.PersistentDataType.STRING);
        if (!"paintball-hit".equals(mark)) return;
        Location at = ball.getLocation();
        plugin.manager().spawnEffect(at, "HEART", 12, 0.4);
        plugin.manager().spawnEffect(at, "CRIT", 12, 0.4);
    }
}
