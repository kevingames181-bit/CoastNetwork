package com.coastmc.staff;

import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

/** Staff-mode teleport menu: click a head to teleport to that player. */
public final class StaffModeMenu extends Menu {
    @Override public String title() { return "Teleport"; }
    @Override public int size() { return 54; }

    @Override protected void build(GuiContainer gui) {
        gui.fill(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
        int slot = 9;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(viewer())) continue;
            ItemStack head = new ItemBuilder(Material.PLAYER_HEAD).name("<white>" + target.getName() + "</white>").build();
            if (head.getItemMeta() instanceof SkullMeta meta) { meta.setOwningPlayer(target); head.setItemMeta(meta); }
            final Player dest = target;
            gui.set(slot++, head, p -> { p.closeInventory(); p.teleport(dest.getLocation()); });
            if (slot % 9 == 8) slot++;
            if (slot >= 45) break;
        }
    }
}
