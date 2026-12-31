package com.coastmc.core.map;

import com.coastmc.api.minigame.MapInfo;
import com.coastmc.api.minigame.SimpleMapRegistry;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

/** /map administration: create, delete, list, info, setspawn, setlobby, setboundary, setpreview, reload. */
public final class MapCommand implements CommandExecutor, TabCompleter {
    private final CoastCorePlugin plugin;
    private final MapManager maps;
    private final Map<String, String> pendingBoundaryMin = new java.util.concurrent.ConcurrentHashMap<>();

    public MapCommand(CoastCorePlugin plugin, MapManager maps) {
        this.plugin = plugin;
        this.maps = maps;
    }

    private SimpleMapRegistry registry() { return maps.registry(); }

    private String locationString(Player player) {
        var l = player.getLocation();
        return String.format(Locale.ROOT, "%.2f,%.2f,%.2f,%.2f,%.2f", l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }
    private String blockString(Player player) {
        var l = player.getLocation();
        return String.format(Locale.ROOT, "%d,%d,%d", l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    private Optional<MapInfo> find(String name) {
        for (String game : List.of(plugin.profiles().serverType().toLowerCase(Locale.ROOT), "trialx", "bridge", "ffa", "global")) {
            var found = registry().get(game, name);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { sender.sendMessage(ChatUtil.message("<gray>/map <create|delete|list|info|setspawn|setlobby|setboundary|setpreview|reload> [name] [gamemode]</gray>")); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                String game = args.length > 1 ? args[1] : plugin.profiles().serverType().toLowerCase(Locale.ROOT);
                sender.sendMessage(ChatUtil.message("<gray>Maps for <#C084FC>" + game + "</#C084FC>: " + String.join(", ", registry().mapNames(game))));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.map.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                maps.load();
                sender.sendMessage(ChatUtil.message("<green>Maps reloaded.</green>"));
            }
            case "create", "delete", "info", "setspawn", "setlobby", "setboundary", "setpreview" -> {
                if (!sender.hasPermission("coast.map.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /map " + sub + " <name> [gamemode]</gray>")); return true; }
                String name = args[1];
                String game = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : plugin.profiles().serverType().toLowerCase(Locale.ROOT);
                switch (sub) {
                    case "create" -> {
                        maps.registerGame(game);
                        MapInfo info = new MapInfo(name, game);
                        if (sender instanceof Player p) {
                            info.getSpawns().add(locationString(p));
                            info.setLobbySpawn(locationString(p));
                            info.setSpectatorSpawn(locationString(p));
                        }
                        registry().register(info);
                        maps.save();
                        sender.sendMessage(ChatUtil.message("<green>Map <#C084FC>" + name + "</#C084FC> created for " + game + ".</green>"));
                    }
                    case "delete" -> {
                        boolean removed = registry().remove(game, name) || find(name).map(m -> registry().remove(m.getGamemode(), name)).orElse(false);
                        maps.save();
                        sender.sendMessage(ChatUtil.message(removed ? "<green>Map deleted.</green>" : "<red>Map not found.</red>"));
                    }
                    case "info" -> find(name).ifPresentOrElse(info -> sender.sendMessage(ChatUtil.message(
                            "<gray>" + info.getName() + " (" + info.getGamemode() + ") spawns=" + info.getSpawns().size()
                                    + " boundary=" + info.getBoundaryMin() + " -> " + info.getBoundaryMax() + " enabled=" + info.isEnabled() + "</gray>")),
                            () -> sender.sendMessage(ChatUtil.message("<red>Map not found.</red>")));
                    case "setspawn", "setlobby", "setboundary", "setpreview" -> {
                        if (!(sender instanceof Player player)) { sender.sendMessage(ChatUtil.message("<red>Player-only in-game.</red>")); return true; }
                        Optional<MapInfo> found = registry().get(game, name);
                        if (found.isEmpty()) found = find(name);
                        if (found.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Map not found. Create it first.</red>")); return true; }
                        MapInfo info = found.get();
                        switch (sub) {
                            case "setspawn" -> {
                                info.getSpawns().clear();
                                info.getSpawns().add(locationString(player));
                                sender.sendMessage(ChatUtil.message("<green>Spawn set for " + name + ".</green>"));
                            }
                            case "setlobby" -> { info.setLobbySpawn(locationString(player)); sender.sendMessage(ChatUtil.message("<green>Lobby spawn set.</green>")); }
                            case "setboundary" -> {
                                if (!pendingBoundaryMin.containsKey(name)) {
                                    pendingBoundaryMin.put(name, blockString(player));
                                    info.setBoundaryMin(blockString(player));
                                    sender.sendMessage(ChatUtil.message("<gray>Boundary corner 1 set. Stand at the opposite corner and run again.</gray>"));
                                } else {
                                    info.setBoundaryMax(blockString(player));
                                    pendingBoundaryMin.remove(name);
                                    sender.sendMessage(ChatUtil.message("<green>Boundary corner 2 set.</green>"));
                                }
                            }
                            case "setpreview" -> {
                                info.setPreviewMaterial(player.getInventory().getItemInMainHand().getType().name());
                                sender.sendMessage(ChatUtil.message("<green>Preview set to held item.</green>"));
                            }
                        }
                        maps.save();
                    }
                }
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Unknown /map subcommand.</gray>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("create", "delete", "list", "info", "setspawn", "setlobby", "setboundary", "setpreview", "reload")
                .stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2) {
            List<String> out = new ArrayList<>();
            for (String game : List.of("trialx", "bridge", "ffa", "global"))
                out.addAll(registry().mapNames(game));
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return out.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).distinct().toList();
        }
        return List.of();
    }
}
