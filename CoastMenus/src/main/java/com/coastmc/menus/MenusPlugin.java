package com.coastmc.menus;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.config.CoastConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MenusPlugin extends JavaPlugin {
    private CoastCorePlugin core;
    private MenuDefinitionManager menus;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var configs = new CoastConfigManager(this);
        configs.ensureDefaults("config.yml");
        menus = new MenuDefinitionManager(this, core, configs);
        PluginCommand cmd = getCommand("menu");
        var executor = new MenuCommand(this, menus);
        if (cmd != null) { cmd.setExecutor(executor); cmd.setTabCompleter(executor); }
        Bukkit.getServicesManager().register(MenuDefinitionManager.class, menus, this, org.bukkit.plugin.ServicePriority.Normal);
        if (core != null) core.bridgeClient().registerReloadHandler("coastmenus", () -> { reloadConfig(); configs.reloadAll(); });
        getLogger().info("CoastMenus enabled (" + menus.menuIds().size() + " menus).");
    }

    public MenuDefinitionManager menus() { return menus; }
}
