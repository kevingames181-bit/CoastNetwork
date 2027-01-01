package com.coastmc.punishments;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.model.PunishmentType;
import com.coastmc.api.permission.DurationParser;
import com.coastmc.api.punishment.PlayerBannedEvent;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.*;

public final class PunishmentCommands implements CommandExecutor, TabCompleter {
    private final PunishmentsPlugin plugin;

    public PunishmentCommands(PunishmentsPlugin plugin) { this.plugin = plugin; }

    private boolean deny(CommandSender sender) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "ban" -> { return punishFromCommand(sender, args, PunishmentType.BAN, false); }
            case "tempban" -> { return punishFromCommand(sender, args, PunishmentType.TEMPBAN, true); }
            case "mute" -> { return punishFromCommand(sender, args, PunishmentType.MUTE, false); }
            case "tempmute" -> { return punishFromCommand(sender, args, PunishmentType.TEMPMUTE, true); }
            case "kick" -> { return punishFromCommand(sender, args, PunishmentType.KICK, false); }
            case "warn" -> { return punishFromCommand(sender, args, PunishmentType.WARN, false); }
            case "unban" -> { return revoke(sender, args, PunishmentType.BAN); }
            case "unmute" -> { return revoke(sender, args, PunishmentType.MUTE); }
            case "history" -> { return history(sender, args, false); }
            case "reports" -> { return history(sender, args, true); }
            case "banlist" -> { return banlist(sender); }
            case "punish" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only (use /ban etc. from console).</red>")); return true; }
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /punish <player></gray>")); return true; }
                PunishGui.openType(plugin, p, args[0]);
                return true;
            }
            case "report" -> { return report(sender, args); }
        }
        return true;
    }

    private OfflinePlayer resolveCached(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        try { return Bukkit.getOfflinePlayerIfCached(name); } catch (Exception ex) { return null; }
    }

    static boolean mayPunish(CommandSender sender, PunishmentType type, boolean hasDuration) {
        return switch (type) {
            case BAN -> sender.hasPermission("coast.punish.ban") || hasDuration && sender.hasPermission("coast.punish.tempban");
            case TEMPBAN -> sender.hasPermission("coast.punish.tempban");
            case MUTE -> sender.hasPermission("coast.punish.mute") || hasDuration && sender.hasPermission("coast.punish.tempmute");
            case TEMPMUTE -> sender.hasPermission("coast.punish.tempmute");
            case KICK -> sender.hasPermission("coast.punish.kick");
            case WARN -> sender.hasPermission("coast.punish.warn");
        };
    }

    private boolean punishFromCommand(CommandSender sender, String[] args, PunishmentType type, boolean needsDuration) {
        if (!mayPunish(sender, type, needsDuration)) return deny(sender);
        if (args.length < 1 || (needsDuration && args.length < 2)) {
            sender.sendMessage(ChatUtil.message("<gray>Usage: /" + type.name().toLowerCase(Locale.ROOT) + " <player>"
                    + (needsDuration ? " <duration>" : "") + " [reason...]</gray>"));
            return true;
        }
        String targetName = args[0];
        Duration duration = null;
        int reasonFrom = 1;
        if (needsDuration) {
            try { duration = DurationParser.parse(args[1]); }
            catch (IllegalArgumentException ex) { sender.sendMessage(ChatUtil.message("<red>" + ex.getMessage() + "</red>")); return true; }
            reasonFrom = 2;
        }
        String reason = args.length > reasonFrom ? String.join(" ", Arrays.copyOfRange(args, reasonFrom, args.length))
                : plugin.getConfig().getString("default-reason", "No reason specified");
        // Offline punishments: resolve via name index / core profiles asynchronously.
        final Duration finalDuration = duration;
        final String finalReason = reason;
        plugin.manager().uuidByName(targetName).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) {
                OfflinePlayer cached = resolveCached(targetName);
                if (cached == null) { sender.sendMessage(ChatUtil.message("<red>Unknown player: " + targetName + "</red>")); return; }
                applyPunishmentInternal(sender, cached.getUniqueId(), cached.getName() == null ? targetName : cached.getName(), type, finalDuration, finalReason, "");
                return;
            }
            applyPunishmentInternal(sender, uuidOpt.get(), targetName, type, finalDuration, finalReason, "");
        }));
        return true;
    }

    /** Entry point used by the /punish GUI. */
    public void applyPunishment(CommandSender sender, String targetName, PunishmentType type, Long durationMillis, String reason, String evidence) {
        if (!mayPunish(sender, type, durationMillis != null)) { deny(sender); return; }
        Duration duration = durationMillis == null ? null : Duration.ofMillis(durationMillis);
        plugin.manager().uuidByName(targetName).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) {
                OfflinePlayer cached = resolveCached(targetName);
                if (cached == null) { sender.sendMessage(ChatUtil.message("<red>Unknown player: " + targetName + "</red>")); return; }
                applyPunishmentInternal(sender, cached.getUniqueId(), cached.getName() == null ? targetName : cached.getName(), type, duration, reason, evidence);
                return;
            }
            applyPunishmentInternal(sender, uuidOpt.get(), targetName, type, duration, reason, evidence);
        }));
    }

    private void applyPunishmentInternal(CommandSender sender, UUID targetUuid, String targetName, PunishmentType type, Duration duration, String reason, String evidence) {
        if (reason == null || reason.isBlank()) reason = plugin.getConfig().getString("default-reason", "No reason specified");
        final String safeReason = reason;
        plugin.manager().rememberName(targetUuid, targetName);
        String issuer = sender instanceof Player p ? p.getName() : "Console";
        UUID issuerUuid = sender instanceof Player p ? p.getUniqueId() : null;
        plugin.manager().punish(targetUuid, targetName, type, reason, issuer, issuerUuid, duration, evidence)
                .whenComplete((punishment, err) -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (err != null) { sender.sendMessage(ChatUtil.message("<red>Failed to record punishment: " + err.getMessage() + "</red>")); return; }
                    sender.sendMessage(ChatUtil.message("<green>" + type.name() + " recorded for " + targetName + "</green>"
                            + (duration == null ? "" : " <gray>(" + DurationParser.formatDurationLong(duration.toMillis()) + ")</gray>")));
                    Player online = Bukkit.getPlayer(targetUuid);
                    if (online != null) {
                        if (type.isBan()) {
                            // Preseed the name so the pre-login check finds the record fast.
                            online.kick(ChatUtil.parse("<red><bold>CoastMC</bold></red>\n<gray>You are banned.</gray>\n<gray>Reason: <white>" + escape(safeReason) + "</white></gray>"));
                        } else if (type == PunishmentType.KICK) {
                            online.kick(ChatUtil.parse("<red>You were kicked from CoastMC.</red> <gray>" + escape(safeReason) + "</gray>"));
                        } else if (type.isMute()) {
                            online.sendMessage(ChatUtil.message("<red>You have been muted.</red> <gray>" + escape(safeReason) + "</gray>"));
                        } else if (type == PunishmentType.WARN) {
                            online.sendMessage(ChatUtil.message("<yellow><bold>Warning</bold></yellow> <gray>" + escape(safeReason) + "</gray>"));
                        }
                    }
                    if (type.isBan()) CoastAPI.events().publish(new PlayerBannedEvent(targetUuid, targetName));
                    // Notify online staff
                    for (Player staff : Bukkit.getOnlinePlayers())
                        if (staff.hasPermission("coast.punish.history") && !staff.equals(sender))
                            staff.sendMessage(ChatUtil.message("<gray>[Staff] " + issuer + " used " + type.name() + " on " + targetName + ".</gray>"));
                }));
    }

    private boolean revoke(CommandSender sender, String[] args, PunishmentType type) {
        String perm = type.isBan() ? "coast.punish.unban" : "coast.punish.unmute";
        if (!sender.hasPermission(perm)) return deny(sender);
        if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /" + (type.isBan() ? "unban" : "unmute") + " <player></gray>")); return true; }
        String issuer = sender instanceof Player p ? p.getName() : "Console";
        plugin.manager().uuidByName(args[0]).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown player: " + args[0] + "</red>")); return; }
            plugin.manager().revoke(uuidOpt.get(), type, issuer).thenAccept(changed ->
                    sender.sendMessage(ChatUtil.message(changed ? "<green>Revoked.</green>" : "<gray>No active " + (type.isBan() ? "ban" : "mute") + " found.</gray>")));
        }));
        return true;
    }

    private boolean history(CommandSender sender, String[] args, boolean reports) {
        String perm = reports ? "coast.report.view" : "coast.punish.history";
        if (!sender.hasPermission(perm)) return deny(sender);
        if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /" + (reports ? "reports" : "history") + " <player></gray>")); return true; }
        plugin.manager().uuidByName(args[0]).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown player: " + args[0] + "</red>")); return; }
            UUID uuid = uuidOpt.get();
            java.util.concurrent.CompletableFuture.supplyAsync(() -> reports ? plugin.manager().reportsSync(uuid) : plugin.manager().historySync(uuid))
                    .thenAccept(entries -> Bukkit.getScheduler().runTask(plugin, () -> {
                        if (sender instanceof Player p && !entries.isEmpty()) {
                            new HistoryGui(args[0], entries, reports).open(p);
                        } else if (entries.isEmpty()) {
                            sender.sendMessage(ChatUtil.message("<gray>No " + (reports ? "reports" : "punishments") + " recorded for " + args[0] + ".</gray>"));
                        } else {
                            for (var e : entries) sender.sendMessage(ChatUtil.message("<gray>" + e.getType() + " by " + e.getIssuerName() + ": " + escape(e.getReason()) + "</gray>"));
                        }
                    }));
        }));
        return true;
    }

    private boolean banlist(CommandSender sender) {
        if (!sender.hasPermission("coast.punish.banlist")) return deny(sender);
        plugin.manager().activeBans().thenAccept(bans -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (bans.isEmpty()) { sender.sendMessage(ChatUtil.message("<gray>No active bans.</gray>")); return; }
            StringBuilder sb = new StringBuilder();
            for (var b : bans) sb.append("\n<gray> ").append(b.getTargetName()).append(" — ").append(DurationParser.formatRemaining(b.getExpiresAt(), System.currentTimeMillis())).append("</gray>");
            sender.sendMessage(ChatUtil.message("<gray>Active bans:" + sb + "</gray>"));
        }));
        return true;
    }

    private boolean report(CommandSender sender, String[] args) {
        if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /report <player> <reason...></gray>")); return true; }
        String targetName = args[0];
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        UUID reporterUuid = sender instanceof Player p ? p.getUniqueId() : null;
        String reporterName = sender instanceof Player p ? p.getName() : "Console";
        plugin.manager().uuidByName(targetName).thenAccept(uuidOpt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (uuidOpt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown player: " + targetName + "</red>")); return; }
            plugin.manager().addReport(reporterUuid, reporterName, uuidOpt.get(), targetName, reason)
                    .thenAccept(r -> sender.sendMessage(ChatUtil.message("<green>Report submitted. Thank you.</green>")));
        }));
        return true;
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return plugin.core().profiles().completeNames(sender, args[0]);
        if (args.length == 2 && (command.getName().equalsIgnoreCase("tempban") || command.getName().equalsIgnoreCase("tempmute")))
            return List.of("1h", "1d", "7d", "30d", "90d").stream().filter(s -> s.startsWith(args[1])).toList();
        return List.of();
    }
}
