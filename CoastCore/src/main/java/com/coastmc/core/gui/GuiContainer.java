package com.coastmc.core.gui;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.function.Consumer;

public interface GuiContainer {
    void set(int slot, ItemStack item);
    void set(int slot, ItemStack item, Consumer<Player> onClick);
    void fill(ItemStack item);
    void border(ItemStack item);
}
