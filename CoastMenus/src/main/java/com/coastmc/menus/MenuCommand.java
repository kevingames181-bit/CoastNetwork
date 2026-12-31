package com.coastmc.menus;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class MenuCommand implements CommandExecutor, TabCompleter {
    private final MenusPlugin plugin;
    private final MenuDefinitionManager menus;
    public MenuCommand(MenusPlugin plugin, MenuDefinitionManager menus) { this.plugin = plugin; this.menus = menus; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
        String id = args.length > 0 ? args[0] : plugin.getConfig().getString("default-menu", "main");
        menus.open(p, id);
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>(menus.menuIds());
            out.add("server-selector");
            return out.stream().filter(s -> s.startsWith(prefix)).distinct().toList();
        }
        return List.of();
    }
}
