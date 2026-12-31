package com.coastmc.statistics;

import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.util.TimeUtil;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ItemBuilder;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

public final class StatsGui extends Menu {
    private final StatisticsPlugin plugin;
    private final String targetName;
    private final StatisticEntry entry;
    private final List<com.coastmc.api.stats.LeaderboardEntry> topWins;

    public StatsGui(StatisticsPlugin plugin, String targetName, StatisticEntry entry,
                    List<com.coastmc.api.stats.LeaderboardEntry> topWins) {
        this.plugin = plugin; this.targetName = targetName; this.entry = entry; this.topWins = topWins;
    }

    @Override public String title() { return "Stats: " + targetName; }
    @Override public int size() { return 54; }

    @Override protected void build(GuiContainer gui) {
        gui.border(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
        gui.set(4, new ItemBuilder(Material.PLAYER_HEAD).name("<white>" + targetName + "</white>")
                .lore(List.of("<gray>Gamemode: <#C084FC>" + entry.getGamemode() + "</#C084FC></gray>")).build());
        stat(gui, 19, Material.PAPER, "Games played", String.valueOf(entry.getGamesPlayed()));
        stat(gui, 20, Material.GOLD_INGOT, "Wins", String.valueOf(entry.getGamesWon()));
        stat(gui, 21, Material.IRON_INGOT, "Losses", String.valueOf(entry.getGamesLost()));
        stat(gui, 22, Material.DIAMOND_SWORD, "Eliminations", String.valueOf(entry.getEliminations()));
        stat(gui, 23, Material.SKELETON_SKULL, "Deaths", String.valueOf(entry.getDeaths()));
        stat(gui, 24, Material.CLOCK, "Best time", entry.getBestTimeMillis() == null ? "—" : TimeUtil.formatMillisAsTime(entry.getBestTimeMillis()));
        stat(gui, 28, Material.TARGET, "Accuracy", String.format(java.util.Locale.ROOT, "%.1f%%", entry.getAccuracy()));
        stat(gui, 29, Material.EXPERIENCE_BOTTLE, "Win rate", String.format(java.util.Locale.ROOT, "%.1f%%", entry.winRate() * 100));
        stat(gui, 30, Material.NAME_TAG, "K/D", String.format(java.util.Locale.ROOT, "%.2f", entry.kdRatio()));
        stat(gui, 31, Material.CLOCK, "Playtime", TimeUtil.formatPlaytime(entry.getPlaytimeSeconds()));
        for (var custom : entry.getCustom().entrySet()) {
            gui.set(37, new ItemBuilder(Material.BOOK).name("<white>" + custom.getKey() + "</white>")
                    .lore(List.of("<gray>" + StatisticsManager.formatNumber(custom.getValue()) + "</gray>")).build());
            break;
        }
        int slot = 40;
        for (var top : topWins) {
            gui.set(Math.min(52, slot++), new ItemBuilder(Material.PLAYER_HEAD).name("<white>#" + top.rank() + " " + top.name() + "</white>")
                    .lore(List.of("<gray>" + top.formatted() + " wins</gray>")).build());
        }
        if (topWins.isEmpty())
            gui.set(49, new ItemBuilder(Material.PAPER).name("<gray>No public leaderboard data yet.</gray>").build());
    }

    private void stat(GuiContainer gui, int slot, Material material, String label, String value) {
        gui.set(slot, new ItemBuilder(material).name("<white>" + label + "</white>")
                .lore(List.of("<#C084FC>" + value + "</#C084FC>")).build());
    }
}
