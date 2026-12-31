package com.coastmc.core.profile;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;

public final class ProfileListener implements Listener {
    private final CoastCorePlugin plugin;

    public ProfileListener(CoastCorePlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.profiles().onJoin(player);
        if (plugin.configManager().get("messages.yml").getBoolean("join-message.enabled", true)) {
            String template = plugin.configManager().get("messages.yml")
                    .getString("join-message.format", "<lavender>%player_name%</lavender> joined the network.");
            event.joinMessage(ChatUtil.parse(template, Map.of(
                    "player_name", player.getName(),
                    "player_displayname", ChatUtil.plain(player.displayName()),
                    "server_name", plugin.profiles().serverName(),
                    "online", String.valueOf(Bukkit.getOnlinePlayers().size()))));
        } else {
            event.joinMessage(null);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (plugin.configManager().get("messages.yml").getBoolean("leave-message.enabled", true)) {
            String template = plugin.configManager().get("messages.yml")
                    .getString("leave-message.format", "<lavender>%player_name%</lavender> left the network.");
            event.quitMessage(ChatUtil.parse(template, Map.of(
                    "player_name", player.getName(),
                    "server_name", plugin.profiles().serverName(),
                    "online", String.valueOf(Bukkit.getOnlinePlayers().size()))));
        } else {
            event.quitMessage(null);
        }
        plugin.profiles().onQuit(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (!plugin.configManager().get("messages.yml").getBoolean("death-messages.enabled", true)) return;
        String template = plugin.configManager().get("messages.yml").getString("death-messages.format", "");
        if (template != null && !template.isBlank()) {
            Player player = event.getEntity();
            // deathMessage(Component) exists on Paper's PlayerDeathEvent pipeline via deprecated setter fallback
            event.deathMessage(ChatUtil.parse(template, Map.of(
                    "player_name", player.getName(),
                    "world", player.getWorld().getName())));
        }
    }
}
