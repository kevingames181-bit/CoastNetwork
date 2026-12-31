package com.coastmc.leaderboards;

import com.coastmc.api.stats.LeaderboardEntry;
import com.coastmc.core.gui.PaginatedMenu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public final class LeaderboardGui extends PaginatedMenu {
    private final List<LeaderboardEntry> entries;
    private final String label;

    public LeaderboardGui(String label, List<LeaderboardEntry> entries) { this.label = label; this.entries = entries; }

    @Override public String title() { return "Leaderboard: " + label; }

    @Override protected List<ItemStack> items(Player player) {
        return entries.stream().map(e -> {
            Material material = switch (e.rank()) {
                case 1 -> Material.PLAYER_HEAD;
                case 2 -> Material.PLAYER_HEAD;
                case 3 -> Material.PLAYER_HEAD;
                default -> Material.PLAYER_HEAD;
            };
            var builder = new ItemBuilder(material)
                    .name("<white>#" + e.rank() + " " + e.name() + "</white>")
                    .lore(List.of("<#C084FC>" + e.formatted() + "</#C084FC>"));
            if (e.rank() == 1) builder.glow();
            return builder.build();
        }).toList();
    }

    @Override protected void onItemClick(Player player, int index, ItemStack item) {
        // Read-only leaderboard display.
    }
}
