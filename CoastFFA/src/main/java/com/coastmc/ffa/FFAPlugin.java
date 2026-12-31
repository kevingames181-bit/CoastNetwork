package com.coastmc.ffa;

import com.coastmc.api.minigame.MapInfo;
import com.coastmc.api.minigame.Minigame;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class FFAPlugin extends JavaPlugin {
    private CoastCorePlugin core;
    private FFAGame game;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        if (core == null) {
            getLogger().severe("CoastCore is required but was not found; disabling CoastFFA.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        game = new FFAGame(this, core);
        seedMaps();
        for (String name : List.of("ffa", "ffavote")) {
            PluginCommand cmd = getCommand(name);
            var commands = new FFACommands(this, game);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        Bukkit.getPluginManager().registerEvents(new FFAListener(this, game), this);
        Bukkit.getServicesManager().register(Minigame.class, game, this, ServicePriority.Normal);
        core.bridgeClient().registerReloadHandler("coastffa", () -> { reloadConfig(); game.reloadFromConfig(); seedMaps(); });
        getLogger().info("CoastFFA enabled (min " + game.minPlayers() + ", maps: "
                + core.maps().registry().list("ffa").size() + ").");
    }

    private void seedMaps() {
        if (!getConfig().getBoolean("seed-default-maps", true)) return;
        try {
            if (!core.maps().registry().list("ffa").isEmpty()) return;
            MapInfo first = new MapInfo("ffa-default", "ffa");
            first.setDisplayName("FFA Default");
            first.setPreviewMaterial("DIAMOND_SWORD");
            first.getSpawns().addAll(List.of("6,2,6,0,0", "42,2,6,0,0", "6,2,42,0,0", "42,2,42,0,0", "24,2,24,0,0"));
            first.setLobbySpawn("24,16,24,0,0");
            first.setSpectatorSpawn("24,16,24,0,0");
            first.getSettings().put("floor-material", "STONE_BRICKS");
            first.getSettings().put("wall-material", "BRICKS");
            first.getSettings().put("spawns-relative", true);
            first.getSettings().put("obstacles", true);
            core.maps().registry().register(first);

            MapInfo second = new MapInfo("ffa-canyon", "ffa");
            second.setDisplayName("FFA Canyon");
            second.setPreviewMaterial("SANDSTONE");
            second.getSpawns().addAll(List.of("8,2,24,0,0", "40,2,24,0,0", "24,2,8,0,0", "24,2,40,0,0"));
            second.setLobbySpawn("24,16,24,0,0");
            second.setSpectatorSpawn("24,16,24,0,0");
            second.getSettings().put("floor-material", "SANDSTONE");
            second.getSettings().put("wall-material", "CUT_SANDSTONE");
            second.getSettings().put("spawns-relative", true);
            second.getSettings().put("obstacles", true);
            core.maps().registry().register(second);
            core.maps().save();
        } catch (Exception ex) {
            getLogger().warning("Seeding default FFA maps failed: " + ex.getMessage());
        }
    }

    @Override public void onDisable() { if (game != null) game.shutdown(); }
    public FFAGame game() { return game; }
}
