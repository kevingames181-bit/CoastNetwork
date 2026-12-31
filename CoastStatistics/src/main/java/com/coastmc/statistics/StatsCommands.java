package com.coastmc.statistics;

import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.util.TimeUtil;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class StatsCommands implements CommandExecutor, TabCompleter {
    private final StatisticsPlugin plugin;
    public StatsCommands(StatisticsPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // /stats admin add <player> <gamemode> <field> <amount>
        if (args.length >= 6 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("add")) {
            if (!sender.hasPermission("coast.stats.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
            String targetName = args[2];
            String game = args[3];
            String field = args[4];
            double amount;
            try { amount = Double.parseDouble(args[5]); } catch (NumberFormatException ex) { sender.sendMessage(ChatUtil.message("<red>Invalid amount.</red>")); return true; }
            plugin.core().profiles().uuidByName(targetName).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
                if (uuidOpt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown player.</red>")); return; }
                applyField(uuidOpt.get(), game, field, amount).thenAccept(v ->
                        sender.sendMessage(ChatUtil.message("<green>Updated " + targetName + " " + field + " (+" + amount + ").</green>")));
            }));
            return true;
        }

        String targetName = args.length > 0 ? args[0] : (sender instanceof Player p ? p.getName() : "");
        String gamemode = args.length > 1 ? args[1] : plugin.manager().defaultGamemode();
        if (targetName.isBlank()) { sender.sendMessage(ChatUtil.message("<gray>Usage: /stats [player] [gamemode]</gray>")); return true; }

        plugin.core().profiles().uuidByName(targetName).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Player not found: " + targetName + "</red>")); return; }
            UUID uuid = uuidOpt.get();
            plugin.manager().get(uuid, gamemode).thenAccept(entry -> plugin.manager().top(gamemode, "wins", 5)
                    .thenAccept(top -> Bukkit.getScheduler().runTask(plugin, () -> {
                        if (sender instanceof Player p) {
                            new StatsGui(plugin, targetName, entry, top).open(p);
                        } else {
                            sender.sendMessage(ChatUtil.message(statsLine(targetName, entry)));
                        }
                    })));
        }));
        return true;
    }

    private String statsLine(String name, StatisticEntry e) {
        return "<gray>" + name + " (" + e.getGamemode() + "): played " + e.getGamesPlayed()
                + ", won " + e.getGamesWon() + ", eliminations " + e.getEliminations()
                + ", deaths " + e.getDeaths() + ", best "
                + (e.getBestTimeMillis() == null ? "—" : TimeUtil.formatMillisAsTime(e.getBestTimeMillis())) + "</gray>";
    }

    private java.util.concurrent.CompletableFuture<Void> applyField(UUID uuid, String game, String field, double amount) {
        String f = field.toLowerCase(Locale.ROOT).replace('-', '_');
        return switch (f) {
            case "games_played", "played" -> plugin.manager().mutatePublic(uuid, game, e -> e.setGamesPlayed(e.getGamesPlayed() + (long) amount));
            case "games_won", "wins", "won" -> plugin.manager().mutatePublic(uuid, game, e -> e.setGamesWon(e.getGamesWon() + (long) amount));
            case "games_lost", "losses", "lost" -> plugin.manager().mutatePublic(uuid, game, e -> e.setGamesLost(e.getGamesLost() + (long) amount));
            case "eliminations", "kills" -> plugin.manager().mutatePublic(uuid, game, e -> e.setEliminations(e.getEliminations() + (long) amount));
            case "deaths" -> plugin.manager().mutatePublic(uuid, game, e -> e.setDeaths(e.getDeaths() + (long) amount));
            case "accuracy" -> plugin.manager().recordAccuracy(uuid, game, amount);
            case "playtime", "playtime_seconds" -> plugin.manager().addPlaytime(uuid, game, (long) amount);
            default -> plugin.manager().addCustom(uuid, game, field, amount);
        };
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(p.getName());
            if ("admin".startsWith(prefix)) out.add("admin");
            return out;
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("admin")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return plugin.manager().gamemodes().stream().filter(g -> g.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
