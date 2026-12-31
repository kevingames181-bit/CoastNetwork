package com.coastmc.core.gui;

import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Consumer;

/** Two-button confirmation menu (confirm runs the callback, cancel closes). */
public final class ConfirmationMenu extends Menu {
    private final String title;
    private final List<String> message;
    private final Consumer<Player> onConfirm;
    private final Runnable onCancel;

    public ConfirmationMenu(String title, List<String> message, Consumer<Player> onConfirm) {
        this(title, message, onConfirm, null);
    }
    public ConfirmationMenu(String title, List<String> message, Consumer<Player> onConfirm, Runnable onCancel) {
        this.title = title;
        this.message = message;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    @Override public String title() { return title; }
    @Override public int size() { return 27; }

    @Override protected void build(GuiContainer gui) {
        gui.fill(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
        gui.set(13, new ItemBuilder(Material.PAPER).name("<white>Confirm</white>").lore(message).build());
        gui.set(11, new ItemBuilder(Material.GREEN_STAINED_GLASS_PANE).name("<#55FF55>Confirm</#55FF55>").build(),
                p -> { p.closeInventory(); if (onConfirm != null) onConfirm.accept(p); });
        gui.set(15, new ItemBuilder(Material.RED_STAINED_GLASS_PANE).name("<#FF5555>Cancel</#FF5555>").build(), p -> {
            p.closeInventory();
            if (onCancel != null) onCancel.run();
        });
    }
}
