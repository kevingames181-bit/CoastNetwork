package com.coastmc.staff;

import com.coastmc.core.util.ChatUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;

public final class StaffListener implements Listener {
    private final StaffPlugin plugin;
    public StaffListener(StaffPlugin plugin) { this.plugin = plugin; }

    private StaffManager manager() { return plugin.manager(); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        manager().applyVanishForJoiner(event.getPlayer());
        manager().checkPendingRestore(event.getPlayer());
        manager().restoreStaffChat(event.getPlayer());
        manager().restoreFreeze(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        if (event.getCause() == PlayerKickEvent.Cause.BANNED || event.getCause() == PlayerKickEvent.Cause.IP_BANNED)
            manager().onBanned(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.KICK_BANNED) manager().onBanned(event.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { manager().onQuit(event.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!manager().isFrozen(event.getPlayer().getUniqueId())) return;
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        String kind = manager().staffItemKind(event.getItem());
        if (kind != null && event.getAction().isRightClick()) {
            event.setCancelled(true);
            if (!manager().inStaffMode(player.getUniqueId())) {
                event.getItem().setAmount(0);
                return;
            }
            switch (kind) {
                case "teleport" -> new StaffModeMenu().open(player);
                case "vanish" -> {
                    boolean now = manager().toggleVanish(player);
                    player.sendMessage(com.coastmc.core.util.ChatUtil.message("<gray>Vanish: " + (now ? "<green>ON</green>" : "<red>OFF</red>") + "</gray>"));
                    manager().log("vanish", player.getName(), player.getName(), now ? "on" : "off");
                }
                case "exit" -> {
                    if (manager().exitStaffMode(player)) {
                        player.sendMessage(com.coastmc.core.util.ChatUtil.message("<gray>You left staff mode.</gray>"));
                        manager().log("staffmode-exit", player.getName(), player.getName(), "");
                    }
                }
                default -> {}
            }
            return;
        }
        if (manager().isFrozen(player.getUniqueId())) event.setCancelled(true);
        if (manager().inStaffMode(player.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractAtEntityEvent event) {
        if (manager().isFrozen(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (manager().isFrozen(player.getUniqueId())) event.setCancelled(true);
        else if (manager().inStaffMode(player.getUniqueId()) && manager().staffItemKind(event.getCurrentItem()) == null
                && !player.getOpenInventory().getTopInventory().getHolder().getClass().getName().contains("Menu")) {
            // In staff mode the player's own inventory is locked down; menus handle themselves.
            if (event.getClickedInventory() != null && event.getClickedInventory().equals(player.getInventory())) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (manager().inStaffMode(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(item -> manager().staffItemKind(item) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && (manager().isFrozen(p.getUniqueId()) || manager().inStaffMode(p.getUniqueId())))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && manager().inStaffMode(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (manager().isFrozen(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (manager().isFrozen(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (manager().isFrozen(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage(com.coastmc.core.util.ChatUtil.message("<red>You are frozen and cannot chat.</red>"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onStaffChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (manager().isFrozen(player.getUniqueId())) return;
        boolean toggled = manager().inStaffChat(player.getUniqueId());
        boolean allowed = player.hasPermission("coast.staffchat");
        String text = ChatUtil.plain(event.message());

        if (toggled && text.startsWith("!") && text.length() > 1) {
            String rest = withoutPrefix(text);
            if (rest.isBlank()) event.setCancelled(true); else event.message(Component.text(rest));
            return;
        }
        boolean hash = allowed && text.startsWith("#");
        if (!toggled && !hash) return;

        event.setCancelled(true);
        event.message(Component.empty());
        String message = hash ? withoutPrefix(text) : text;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            if (!allowed) {
                manager().setStaffChat(player, false);
                player.sendMessage(ChatUtil.message("<red>You no longer have access to staff chat, so it was turned off. Your message was not sent.</red>"));
            } else if (message.isBlank()) {
                player.sendMessage(ChatUtil.message("<gray>Usage: #<message></gray>"));
            } else {
                manager().staffChat(player, message);
            }
        });
    }

    private static String withoutPrefix(String text) {
        return text.substring(text.startsWith(" ", 1) ? 2 : 1);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!manager().isFrozen(player.getUniqueId())) return;
        String msg = event.getMessage().toLowerCase(java.util.Locale.ROOT);
        if (msg.startsWith("/freeze") || msg.startsWith("/staff") || msg.startsWith("/msg") || msg.startsWith("/reply") || msg.startsWith("/r ")) return;
        event.setCancelled(true);
        player.sendMessage(com.coastmc.core.util.ChatUtil.message("<red>You are frozen.</red>"));
    }
}
