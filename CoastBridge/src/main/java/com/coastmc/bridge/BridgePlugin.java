package com.coastmc.bridge;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.bridge.BridgeClient;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * Diagnostics and convenience commands over the core-owned coast:main bridge.
 * The plugin-message channel itself is registered exactly once by CoastCore;
 * this module only reads its cached state and sends through BridgeClient.
 */
public final class BridgePlugin extends JavaPlugin implements CommandExecutor, TabCompleter, BridgeService {
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        if (core == null) {
            getLogger().severe("CoastCore is required but was not found; disabling CoastBridge.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        var cmd = getCommand("bridge");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        Bukkit.getServicesManager().register(BridgeService.class, this, this, ServicePriority.Normal);
        core.bridgeClient().registerReloadHandler("coastbridge", () -> reloadConfig());
        getLogger().info("CoastBridge enabled (status snapshot: " + core.bridgeClient().statusSnapshot().size() + " servers).");
    }

    @Override public Map<String, BridgeClient.ServerStatus> statusSnapshot() { return core.bridgeClient().statusSnapshot(); }
    @Override public long statusAgeMillis() { return core.bridgeClient().statusAgeMillis(); }
    @Override public boolean connected() {
        long stale = Math.max(5, getConfig().getLong("stale-after-seconds", 90)) * 1000L;
        return statusAgeMillis() <= stale;
    }
    @Override public Optional<BridgeClient.QueueState> queueState(Player player) { return core.bridgeClient().queueState(player.getUniqueId()); }
    @Override public void requestStatus(Player player) { core.bridgeClient().requestStatus(player); }
    @Override public void transfer(Player player, String target, boolean isGroup) { core.bridgeClient().transfer(player, target, isGroup); }
    @Override public void queueJoin(Player player, String group) { core.bridgeClient().queueJoin(player, group); }
    @Override public void queueLeave(Player player, String group) { core.bridgeClient().queueLeave(player, group); }
    @Override public boolean broadcast(Player player, String message, boolean alert) {
        return core.bridgeClient().send(player, BridgeMessage.of(alert ? BridgeMessageType.ALERT : BridgeMessageType.BROADCAST, message));
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ChatUtil.message("<gray>/bridge <status|servers|refresh|broadcast <msg>|alert <msg>></gray>"));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "status" -> {
                long age = statusAgeMillis();
                String ageText = age == Long.MAX_VALUE ? "never received" : (age / 1000) + "s ago";
                sender.sendMessage(ChatUtil.message("<gray>Bridge status for <#C084FC>" + core.profiles().serverName() + "</#C084FC>: "
                        + (connected() ? "<green>connected</green>" : "<red>stale</red>") + " <gray>(last snapshot " + ageText + ", "
                        + statusSnapshot().size() + " servers)</gray>"));
            }
            case "servers" -> {
                var snapshot = statusSnapshot();
                if (snapshot.isEmpty()) { sender.sendMessage(ChatUtil.message("<gray>No proxy snapshot yet (is CoastProxy running and a player online here?).</gray>")); return true; }
                StringBuilder sb = new StringBuilder();
                for (var s : new TreeMap<>(snapshot).values()) {
                    sb.append("\n<gray> ").append(s.name()).append(" [").append(s.group()).append("] ");
                    if (s.maintenance()) sb.append("<yellow>MAINTENANCE</yellow>");
                    else if (s.online()) sb.append("<green>").append(s.players()).append("/").append(s.max()).append("</green>");
                    else sb.append("<red>OFFLINE</red>");
                    sb.append("</gray>");
                }
                sender.sendMessage(ChatUtil.message("<gray>Network servers:" + sb + "</gray>"));
            }
            case "refresh" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(ChatUtil.message("<red>Bridge messages ride on a connected player — run this in-game.</red>"));
                    return true;
                }
                requestStatus(p);
                sender.sendMessage(ChatUtil.message("<gray>Status requested from the proxy…</gray>"));
            }
            case "broadcast", "alert" -> {
                if (!sender.hasPermission("coast.bridge.admin") && !sender.hasPermission("coast.admin.broadcast")) {
                    sender.sendMessage(ChatUtil.message("<red>No permission.</red>"));
                    return true;
                }
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /bridge " + args[0] + " <message></gray>")); return true; }
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(ChatUtil.message("<red>Run this in-game (bridge traffic needs a carrier player).</red>"));
                    return true;
                }
                String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                boolean sent = broadcast(p, message, args[0].equalsIgnoreCase("alert"));
                sender.sendMessage(ChatUtil.message(sent
                        ? "<green>Sent to the proxy (it re-checks coast.admin.broadcast / coast.staff.alert before relaying).</green>"
                        : "<red>Could not send (no connection).</red>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /bridge <status|servers|refresh|broadcast <msg>|alert <msg>></gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("status", "servers", "refresh", "broadcast", "alert").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
