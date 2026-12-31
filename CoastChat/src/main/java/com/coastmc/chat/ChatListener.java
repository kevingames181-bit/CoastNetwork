package com.coastmc.chat;

import com.coastmc.core.util.ChatUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.HashSet;

/**
 * Network chat rendering on this backend: rank-formatted messages, global vs
 * local channel (profile preference or leading "!"), word filter, cooldown /
 * repeat anti-spam, and ignore filtering of the audience.
 */
public final class ChatListener implements Listener {
    private final ChatPlugin plugin;
    public ChatListener(ChatPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String raw = ChatUtil.plain(event.message()).trim();
        if (raw.isEmpty()) { event.setCancelled(true); return; }

        boolean global = plugin.manager().isGlobalChannel(player);
        if (raw.startsWith("!")) {
            global = true;
            raw = raw.substring(1).trim();
            if (raw.isEmpty()) { event.setCancelled(true); return; }
        }

        if (!player.hasPermission("coast.chat.bypass-filter") && plugin.manager().filtered(raw)) {
            event.setCancelled(true);
            player.sendMessage(ChatUtil.message("<red>Your message was blocked by the chat filter.</red>"));
            return;
        }
        if (!plugin.manager().allowMessage(player, raw)) {
            event.setCancelled(true);
            player.sendMessage(ChatUtil.message("<red>Please slow down.</red>"));
            return;
        }

        int radius = plugin.getConfig().getInt("local-radius", 0);
        boolean local = !global && radius > 0;
        if (local) {
            event.viewers().retainAll(new HashSet<>(player.getWorld().getPlayers()));
            event.viewers().removeIf(audience -> audience instanceof Player other
                    && !other.getWorld().equals(player.getWorld()));
            event.viewers().removeIf(audience -> audience instanceof Player other
                    && other.getLocation().distanceSquared(player.getLocation()) > (double) radius * radius
                    && !other.equals(player));
        }
        // Ignore filtering (global + local): viewers who ignore the sender don't see it.
        event.viewers().removeIf(audience -> audience instanceof Player other
                && !other.equals(player) && plugin.manager().ignores(other.getUniqueId(), player.getUniqueId()));

        final String finalRaw = raw;
        final boolean finalLocal = local;
        event.renderer((source, sourceDisplayName, message, viewer) -> plugin.manager().formatMessage(source, finalRaw, finalLocal));
    }
}
