package com.coastmc.core.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Base class for CoastMC inventory menus. Subclasses fill slots in
 * {@link #build(GuiContainer)}; clicks are dispatched by MenuManager.
 * Create a fresh instance per player-open when per-player state is needed.
 */
public abstract class Menu implements org.bukkit.inventory.InventoryHolder {
    private final Map<Integer, Consumer<Player>> handlers = new HashMap<>();
    private Inventory inventory;
    private Player viewer;

    public abstract String title();
    public int size() { return 54; }
    protected abstract void build(GuiContainer gui);
    public void onClose(Player player) {}

    public final Inventory open(Player player) {
        this.viewer = player;
        handlers.clear();
        int safeSize = Math.max(9, Math.min(54, ((size() + 8) / 9) * 9));
        inventory = Bukkit.createInventory(this, safeSize,
                com.coastmc.core.util.ChatUtil.parse(title(), Map.of("player_name", player.getName())));
        build(new GuiContainer() {
            @Override public void set(int slot, ItemStack item) { set(slot, item, null); }
            @Override public void set(int slot, ItemStack item, Consumer<Player> onClick) {
                if (slot < 0 || slot >= inventory.getSize()) return;
                inventory.setItem(slot, item);
                handlers.remove(slot);
                if (onClick != null) handlers.put(slot, onClick);
            }
            @Override public void fill(ItemStack item) {
                for (int i = 0; i < inventory.getSize(); i++) if (inventory.getItem(i) == null) set(i, item.clone());
            }
            @Override public void border(ItemStack item) {
                int cols = inventory.getSize() / 9;
                for (int i = 0; i < inventory.getSize(); i++) {
                    int row = i / 9, col = i % 9;
                    if (row == 0 || row == cols - 1 || col == 0 || col == 8) set(i, item.clone());
                }
            }
        });
        player.openInventory(inventory);
        return inventory;
    }

    public final void reopen() {
        if (viewer != null) open(viewer);
    }

    Consumer<Player> handler(int slot) { return handlers.get(slot); }
    public Player viewer() { return viewer; }
    public Inventory inventory() { return inventory; }
    @Override public @org.jetbrains.annotations.NotNull Inventory getInventory() { return inventory; }
}
