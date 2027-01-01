package com.coastmc.core.gui;

import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * A paginated list menu: content fills slots 9..44, previous/next arrows and the
 * close button live on the bottom row, the page indicator at the top. Create one instance per open.
 */
public abstract class PaginatedMenu extends Menu {
    private int page = 0;

    protected abstract List<ItemStack> items(Player player);
    protected abstract void onItemClick(Player player, int index, ItemStack item);

    @Override public int size() { return 54; }

    protected int itemsPerPage() { return 36; }
    protected int firstSlot() { return 9; }

    @Override
    protected final void build(GuiContainer gui) {
        Player viewer = viewer();
        List<ItemStack> all = items(viewer);
        int perPage = itemsPerPage();
        int pages = Math.max(1, (all.size() + perPage - 1) / perPage);
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;
        ItemStack border = new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build();
        gui.border(border);
        int start = page * perPage;
        int slot = firstSlot();
        for (int i = start; i < Math.min(all.size(), start + perPage); i++) {
            final int index = i;
            gui.set(slot++, all.get(i), p -> onItemClick(p, index, all.get(index)));
        }
        if (pages > 1) {
            if (page > 0) gui.set(45, new ItemBuilder(Material.ARROW).name("<#C084FC>Previous page</#C084FC>").build(),
                    p -> { page--; reopen(); });
            gui.set(4, new ItemBuilder(Material.PAPER).name("<gray>Page " + (page + 1) + "/" + pages + "</gray>").build());
            if (page < pages - 1) gui.set(53, new ItemBuilder(Material.ARROW).name("<#C084FC>Next page</#C084FC>").build(),
                    p -> { page++; reopen(); });
        }
        gui.set(49, new ItemBuilder(Material.BARRIER).name("<#FF5555>Close</#FF5555>").build(),
                p -> p.closeInventory());
    }
}
