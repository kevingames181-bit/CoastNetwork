package com.coastmc.leaderboards;

import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class LeaderboardCommands implements CommandExecutor, TabCompleter {
    private final LeaderboardsPlugin plugin;
    public LeaderboardCommands(LeaderboardsPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("set")) {
            if (!sender.hasPermission("coast.leaderboard.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
            if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
            String field = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "wins";
            String gamemode = args.length > 2 ? args[2] : plugin.manager().defaultGamemode();
            String id = "leaderboard-" + gamemode.toLowerCase(Locale.ROOT) + "-" + field + "-" + System.currentTimeMillis() % 100000;
            List<String> lines = new ArrayList<>();
            for (String line : plugin.getConfig().getStringList("hologram-lines")) {
                String rendered = line.replace("%field%", field)
                        .replace("%leaderboard_wins_1_name%", value(gamemode, field, 1, true))
                        .replace("%leaderboard_wins_1%", value(gamemode, field, 1, false))
                        .replace("%leaderboard_wins_2_name%", value(gamemode, field, 2, true))
                        .replace("%leaderboard_wins_2%", value(gamemode, field, 2, false))
                        .replace("%leaderboard_wins_3_name%", value(gamemode, field, 3, true))
                        .replace("%leaderboard_wins_3%", value(gamemode, field, 3, false));
                lines.add(rendered);
            }
            plugin.core().holograms().create(id, p.getLocation().clone().add(0, 2.2, 0), lines);
            p.sendMessage(ChatUtil.message("<green>Leaderboard hologram created (" + gamemode + "/" + field + "). It refreshes with live values.</green>"));
            return true;
        }
        String field = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "wins";
        String gamemode = args.length > 1 ? args[1] : plugin.manager().defaultGamemode();
        var entries = plugin.manager().top(gamemode, field, 100);
        if (sender instanceof Player p) {
            new LeaderboardGui(gamemode + " — " + field, entries).open(p);
        } else {
            if (entries.isEmpty()) { sender.sendMessage(ChatUtil.message("<gray>No leaderboard data yet.</gray>")); return true; }
            StringBuilder sb = new StringBuilder();
            for (var e : entries.stream().limit(10).toList())
                sb.append("\n<gray>#").append(e.rank()).append(" ").append(e.name()).append(" — ").append(e.formatted()).append("</gray>");
            sender.sendMessage(ChatUtil.message("<gray>Top " + field + " (" + gamemode + "):" + sb + "</gray>"));
        }
        return true;
    }

    private String value(String gamemode, String field, int rank, boolean name) {
        var entry = plugin.manager().entry(gamemode, field, rank);
        if (entry.isEmpty()) return name ? "—" : "0";
        return name ? entry.get().name() : entry.get().formatted();
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>(plugin.manager().fields());
            if ("set".startsWith(prefix)) out.add("set");
            return out.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return plugin.manager().gamemodes().stream().filter(g -> g.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
