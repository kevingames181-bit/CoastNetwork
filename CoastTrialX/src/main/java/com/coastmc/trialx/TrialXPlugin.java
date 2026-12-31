package com.coastmc.trialx;

import com.coastmc.api.minigame.MapInfo;
import com.coastmc.api.minigame.Minigame;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class TrialXPlugin extends JavaPlugin {
    private CoastCorePlugin core;
    private TrialXGame game;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        if (core == null) {
            getLogger().severe("CoastCore is required but was not found; disabling CoastTrialX.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        game = new TrialXGame(this, core);
        seedMaps();
        PluginCommand cmd = getCommand("trialx");
        var commands = new TrialXCommands(this, game);
        if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        Bukkit.getPluginManager().registerEvents(new TrialXListener(this, game), this);
        Bukkit.getServicesManager().register(Minigame.class, game, this, ServicePriority.Normal);
        core.bridgeClient().registerReloadHandler("coasttrialx", () -> { reloadConfig(); game.reloadFromConfig(); seedMaps(); });
        getLogger().info("CoastTrialX enabled (min " + game.minPlayers() + ", max " + game.maxPlayers()
                + ", maps: " + core.maps().registry().list("trialx").size() + ").");
    }

    private void seedMaps() {
        if (!getConfig().getBoolean("seed-default-maps", true)) return;
        try {
            if (!core.maps().registry().list("trialx").isEmpty()) return;
            MapInfo first = new MapInfo("trialx-default", "trialx");
            first.setDisplayName("TrialX Default");
            first.setPreviewMaterial("IRON_SWORD");
            first.getSpawns().addAll(List.of("5,2,16,0,0", "27,2,16,0,0"));
            first.setLobbySpawn("16,14,16,0,0");
            first.setSpectatorSpawn("16,14,16,0,0");
            first.getSettings().put("floor-material", "STONE_BRICKS");
            first.getSettings().put("wall-material", "BRICKS");
            first.getSettings().put("spawns-relative", true);
            first.getSettings().put("obstacles", true);
            core.maps().registry().register(first);

            MapInfo second = new MapInfo("trialx-courtyard", "trialx");
            second.setDisplayName("TrialX Courtyard");
            second.setPreviewMaterial("SANDSTONE");
            second.getSpawns().addAll(List.of("16,2,4,0,0", "16,2,28,0,0"));
            second.setLobbySpawn("16,14,16,0,0");
            second.setSpectatorSpawn("16,14,16,0,0");
            second.getSettings().put("floor-material", "SANDSTONE");
            second.getSettings().put("wall-material", "CUT_SANDSTONE");
            second.getSettings().put("spawns-relative", true);
            second.getSettings().put("obstacles", true);
            core.maps().registry().register(second);
            core.maps().save();
        } catch (Exception ex) {
            getLogger().warning("Seeding default TrialX maps failed: " + ex.getMessage());
        }
    }

    @Override public void onDisable() { if (game != null) game.shutdown(); }
    public TrialXGame game() { return game; }
}
