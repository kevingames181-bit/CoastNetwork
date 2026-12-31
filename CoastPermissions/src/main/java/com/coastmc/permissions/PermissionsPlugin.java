package com.coastmc.permissions;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.permission.PermissionService;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.api.RankInfoProvider;
import com.coastmc.core.config.CoastConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

/**
 * Centralised rank/permission system: group + permission inheritance, temporary
 * memberships/grants, wildcards and negations, resolved per player and applied
 * through Bukkit permission attachments. Wildcards are expanded against the
 * known CoastMC node registry so Bukkit checks behave predictably.
 */
public final class PermissionsPlugin extends JavaPlugin {
    static final String[] KNOWN_NODES = {
            "coastcore.admin","coast.map.admin",
            "coast.admin.command","coast.admin.status","coast.admin.reload","coast.admin.broadcast","coast.admin.send","coast.admin.maintenance",
            "coast.maintenance.bypass","coast.queue.priority","coast.queue.vip",
            "coast.perm.rank","coast.perm.groups","coast.perm.setrank","coast.perm.grant","coast.perm.revoke","coast.perm.admin",
            "coast.punish.ban","coast.punish.tempban","coast.punish.unban","coast.punish.mute","coast.punish.tempmute","coast.punish.unmute",
            "coast.punish.kick","coast.punish.warn","coast.punish.history","coast.punish.banlist","coast.punish.punish",
            "coast.report.create","coast.report.view",
            "coast.staff","coast.staffchat","coast.staffchat.receive.default","coast.staff.vanish","coast.staff.freeze",
            "coast.staff.invsee","coast.staff.endersee","coast.staff.teleport","coast.staff.tpall","coast.staff.clearchat",
            "coast.staff.alert","coast.staff.stafflist","coast.staff.staffmode","coast.staff.staffhistory","coast.staff.see-vanished",
            "coast.chat.global","coast.chat.bypass-cooldown","coast.chat.bypass-filter",
            "coast.servermanager.list","coast.servermanager.info","coast.servermanager.register","coast.servermanager.unregister",
            "coast.servermanager.start","coast.servermanager.stop","coast.servermanager.restart","coast.servermanager.status",
            "coast.lobby.admin","coast.menu.admin",
            "coast.cosmetics.admin","coast.stats.admin","coast.leaderboard.admin","coast.npc.admin","coast.hologram.admin",
            "coast.scoreboard.admin","coast.tab.admin","coast.bridge.admin",
            "coast.trialx.admin","coast.bridgegame.admin","coast.ffa.admin","coast.testing.admin"
    };

    private CoastConfigManager configs;
    private PermissionDataManager data;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        configs = new CoastConfigManager(this);
        configs.ensureDefaults("config.yml", "groups.yml");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        data = new PermissionDataManager(this, core, configs, storage);
        data.loadGroups();

        var commands = new RankCommands(this, data);
        register("rank", commands); register("ranks", commands); register("setrank", commands);
        register("addperm", commands); register("removeperm", commands); register("coastperm", commands);

        Bukkit.getPluginManager().registerEvents(data, this);
        Bukkit.getServicesManager().register(PermissionService.class, new PermissionServiceImpl(data), this, ServicePriority.Normal);
        Bukkit.getServicesManager().register(RankInfoProvider.class, data, this, ServicePriority.Normal);

        long period = Math.max(1, getConfig().getLong("expiry-check-minutes", 1)) * 1200L;
        Bukkit.getScheduler().runTaskTimer(this, data::pruneExpired, period, period);

        CoastAPI.placeholders().registerProvider((key, ctx) -> {
            if (ctx == null || ctx.playerUuid() == null) return null;
            var player = Bukkit.getPlayer(ctx.playerUuid());
            if (player == null) return null;
            return switch (key) {
                case "player_rank", "rank_name" -> data.primaryGroupName(player.getUniqueId());
                case "player_prefix", "rank_prefix" -> data.prefixOf(player.getUniqueId());
                case "player_suffix", "rank_suffix" -> data.suffixOf(player.getUniqueId());
                default -> null;
            };
        });

        if (core != null) core.bridgeClient().registerReloadHandler("coastpermissions", this::reloadAll);
        getLogger().info("CoastPermissions enabled (" + data.groups().size() + " groups).");
    }

    private void register(String name, org.bukkit.command.CommandExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) { cmd.setExecutor(executor); if (executor instanceof org.bukkit.command.TabCompleter tc) cmd.setTabCompleter(tc); }
    }

    public void reloadAll() {
        reloadConfig();
        configs.reloadAll();
        data.loadGroups();
        data.reapplyAll();
    }

    @Override public void onDisable() {
        if (data != null) data.shutdown();
        try { CoastAPI.storage(); } catch (Exception ignored) {}
    }

    public PermissionDataManager data() { return data; }
}
