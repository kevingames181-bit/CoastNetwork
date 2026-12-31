package com.coastmc.core.gui;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.Consumer;

/** Central click/drag protection and dispatch for all CoastMC menus. */
public final class MenuManager implements Listener {
    private final JavaPlugin plugin;
    private final boolean playClickSound;

    public MenuManager(JavaPlugin plugin) { this(plugin, true); }
    public MenuManager(JavaPlugin plugin, boolean playClickSound) {
        this.plugin = plugin;
        this.playClickSound = playClickSound;
    }

    public void open(Player player, Menu menu) { menu.open(player); }

    private Menu menuOf(InventoryHolder holder) {
        return holder instanceof Menu menu ? menu : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Menu menu = menuOf(event.getView().getTopInventory().getHolder());
        if (menu == null) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) return;
        Consumer<Player> handler = menu.handler(slot);
        if (handler != null) {
            if (playClickSound) player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            try { handler.accept(player); }
            catch (Exception ex) { plugin.getLogger().warning("Menu click failed: " + ex.getMessage()); ex.printStackTrace(); }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (menuOf(event.getView().getTopInventory().getHolder()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Menu menu = menuOf(event.getInventory().getHolder());
        if (menu != null && event.getPlayer() instanceof Player player) {
            Bukkit.getScheduler().runTask(plugin, () -> menu.onClose(player));
        }
    }
}
