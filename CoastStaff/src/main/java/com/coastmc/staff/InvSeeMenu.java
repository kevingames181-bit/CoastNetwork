package com.coastmc.staff;

import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Read-only view of another player's inventory / ender chest (snapshot at open time). */
public final class InvSeeMenu extends Menu {
    private final String targetName;
    private final boolean enderChest;
    private final List<ItemStack> snapshot;

    public InvSeeMenu(String targetName, boolean enderChest, List<ItemStack> snapshot) {
        this.targetName = targetName; this.enderChest = enderChest; this.snapshot = snapshot;
    }

    @Override public String title() { return (enderChest ? "Ender Chest: " : "Inventory: ") + targetName; }
    @Override public int size() { return 54; }

    @Override protected void build(GuiContainer gui) {
        ItemStack empty = new ItemBuilder(Material.AIR).build();
        for (int i = 0; i < 45; i++) {
            ItemStack item = i < snapshot.size() ? snapshot.get(i) : null;
            gui.set(i, item == null ? empty : item.clone());
        }
        gui.set(53, new ItemBuilder(Material.BARRIER).name("<#FF5555>Close</#FF5555>").build(), Player::closeInventory);
    }
}
