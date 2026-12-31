package com.coastmc.lobby;

import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public final class LobbyAdminCommand implements CommandExecutor, TabCompleter {
    private final LobbyPlugin plugin;
    public LobbyAdminCommand(LobbyPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("coast.lobby.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "help";
        if (command.getName().equalsIgnoreCase("lobbysetspawn")) sub = "setspawn";
        switch (sub) {
            case "help" -> sender.sendMessage(ChatUtil.message("<gray>/lobbyadmin <setspawn|setitem|reload></gray>"));
            case "setspawn" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                plugin.manager().setSpawn(p.getLocation());
                sender.sendMessage(ChatUtil.message("<green>Lobby spawn saved here.</green>"));
            }
            case "setitem" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                ItemStack held = p.getInventory().getItemInMainHand();
                if (held.getType() == Material.AIR) { sender.sendMessage(ChatUtil.message("<red>Hold an item first.</red>")); return true; }
                String id = args.length > 1 ? args[1] : ("item-" + held.getType().name().toLowerCase(Locale.ROOT));
                String action = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "OPEN_MENU:server-selector";
                // Persist into config.yml items list (replace by id).
                var cfg = plugin.getConfig();
                var list = new ArrayList<Map<String, Object>>((List<Map<String, Object>>) (List<?>) cfg.getMapList("items"));
                list.removeIf(m -> id.equals(String.valueOf(m.getOrDefault("id", ""))));
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", id);
                entry.put("slot", p.getInventory().getHeldItemSlot());
                entry.put("material", held.getType().name());
                entry.put("name", "<white>" + id + "</white>");
                entry.put("action", action);
                list.add(entry);
                cfg.set("items", list);
                try { cfg.save(plugin.configFile()); }
                catch (Exception ex) { sender.sendMessage(ChatUtil.message("<red>Save failed: " + ex.getMessage() + "</red>")); return true; }
                sender.sendMessage(ChatUtil.message("<green>Lobby item '" + id + "' saved (action: " + action + "). Rejoin or /lobbyadmin reload + rejoins to receive it.</green>"));
            }
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage(ChatUtil.message("<green>Lobby config reloaded.</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /lobbyadmin <setspawn|setitem|reload></gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("setspawn", "setitem", "reload").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("setitem")) return List.of("server-selector", "settings", "profile");
        return List.of();
    }
}
