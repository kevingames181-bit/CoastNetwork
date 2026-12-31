package com.coastmc.punishments;

import com.coastmc.api.permission.DurationParser;
import com.coastmc.core.util.ChatUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Map;

/** Login ban enforcement and chat mute enforcement (async paths do file IO off-thread). */
public final class PunishmentListener implements Listener {
    private final PunishmentsPlugin plugin;

    public PunishmentListener(PunishmentsPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        var ban = plugin.manager().activeBanSync(event.getUniqueId());
        if (ban.isPresent()) {
            var p = ban.get();
            String expiry = p.getExpiresAt() == null ? "Permanent" : DurationParser.formatRemaining(p.getExpiresAt(), System.currentTimeMillis()) + " remaining";
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                    ChatUtil.parse("<red><bold>CoastMC</bold></red>\n<gray>You are banned from this network.</gray>\n<gray>Reason: <white>" + escape(p.getReason()) + "</white></gray>\n<gray>Expires: <white>" + expiry + "</white></gray>\n<gray>Issued by: <white>" + escape(p.getIssuerName()) + "</white></gray>"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("coast.punish.mute")) {
            // Permission alone does not exempt: only an explicit bypass for staff test accounts.
            if (player.hasPermission("coast.punish.bypass-mute")) return;
        }
        var mute = plugin.manager().activeMuteSync(player.getUniqueId());
        if (mute.isPresent()) {
            event.setCancelled(true);
            var p = mute.get();
            String remaining = DurationParser.formatRemaining(p.getExpiresAt(), System.currentTimeMillis());
            player.sendMessage(ChatUtil.message("<red>You are muted.</red> <gray>Reason: " + escape(p.getReason()) + " (" + remaining + ")</gray>"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        plugin.manager().rememberName(event.getPlayer().getUniqueId(), event.getPlayer().getName());
        // Re-check ban in case it was issued while connecting
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            var ban = plugin.manager().activeBanSync(event.getPlayer().getUniqueId());
            if (ban.isPresent() && event.getPlayer().isOnline()) {
                var p = ban.get();
                event.getPlayer().kick(ChatUtil.parse("<red>You are banned from CoastMC.</red> <gray>" + escape(p.getReason()) + "</gray>"));
            }
        }, 10L);
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }
}
