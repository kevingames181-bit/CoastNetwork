package com.coastmc.servermanager;

import com.coastmc.api.model.ServerInfo;
import com.coastmc.api.util.ServerListPing;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Backend-side mirror of the network server registry (servers.yml) with real
 * health probing via the Minecraft Server List Ping protocol and process
 * control delegated to an explicitly configured external manager command.
 */
public final class ServerRegistryManager {
    public record PingState(boolean reachable, int online, int max, String version, long checkedAt) {}

    private final JavaPlugin plugin;
    private final File registryFile;
    private final Map<String, ServerInfo> servers = new ConcurrentHashMap<>();
    private final Map<String, PingState> pings = new ConcurrentHashMap<>();
    private final Map<String, Process> processes = new ConcurrentHashMap<>();

    public ServerRegistryManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.registryFile = new File(plugin.getDataFolder(), "servers.yml");
    }

    public synchronized void load() {
        servers.clear();
        if (!registryFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(registryFile);
        var section = yaml.getConfigurationSection("servers");
        if (section == null) return;
        for (String name : section.getKeys(false)) {
            Map<String, Object> map = new LinkedHashMap<>();
            var sec = section.getConfigurationSection(name);
            if (sec == null) continue;
            for (String key : sec.getKeys(false)) map.put(key, sec.get(key));
            servers.put(name, ServerInfo.fromMap(name, map));
        }
    }

    public synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("config-version", 1);
        for (ServerInfo info : servers.values()) {
            String path = "servers." + info.getName();
            yaml.set(path + ".group", info.getGroup());
            yaml.set(path + ".host", info.getHost());
            yaml.set(path + ".port", info.getPort());
            yaml.set(path + ".max-players", info.getMaxPlayers());
            yaml.set(path + ".enabled", info.isEnabled());
            yaml.set(path + ".maintenance", info.isMaintenance());
        }
        try { yaml.save(registryFile); }
        catch (IOException ex) { plugin.getLogger().warning("Failed to save servers.yml: " + ex.getMessage()); }
    }

    public Collection<ServerInfo> all() {
        List<ServerInfo> out = new ArrayList<>(servers.values());
        out.sort(Comparator.comparing(ServerInfo::getName));
        return out;
    }
    public Optional<ServerInfo> get(String name) { return Optional.ofNullable(servers.get(name)); }
    public boolean register(ServerInfo info) {
        if (!info.getName().matches("[A-Za-z0-9_-]{1,32}")) return false;
        servers.put(info.getName(), info);
        save();
        return true;
    }
    public boolean unregister(String name) {
        boolean removed = servers.remove(name) != null;
        if (removed) save();
        return removed;
    }

    public void pingAllAsync() {
        for (ServerInfo info : all()) {
            int timeout = Math.max(250, plugin.getConfig().getInt("health.timeout-millis", 2000));
            BukkitAsync.run(() -> {
                var status = ServerListPing.ping(info.getHost(), info.getPort(), timeout);
                status.ifPresentOrElse(st -> {
                    pings.put(info.getName(), new PingState(true, st.online(), st.max(), st.versionName(), System.currentTimeMillis()));
                    info.setOnline(true);
                    info.setCachedPlayers(st.online());
                    if (st.max() > 0) info.setCachedMax(st.max());
                }, () -> {
                    pings.put(info.getName(), new PingState(false, 0, info.getMaxPlayers(), "", System.currentTimeMillis()));
                    info.setOnline(false);
                });
            });
        }
    }

    public Optional<PingState> ping(String name) { return Optional.ofNullable(pings.get(name)); }

    // ---- external process manager ----
    private String expand(String template, ServerInfo info) {
        String base = plugin.getConfig().getString("external-manager.base-path", "../servers");
        Path path = plugin.getDataFolder().toPath().resolve(base).resolve(info.getName()).normalize();
        return template.replace("{server}", info.getName())
                .replace("{group}", info.getGroup())
                .replace("{host}", info.getHost())
                .replace("{port}", String.valueOf(info.getPort()))
                .replace("{path}", path.toString());
    }

    private List<String> splitCommand(String command) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            if (c == '"') { inQuotes = !inQuotes; continue; }
            if (Character.isWhitespace(c) && !inQuotes) {
                if (!current.isEmpty()) { out.add(current.toString()); current.setLength(0); }
            } else current.append(c);
        }
        if (!current.isEmpty()) out.add(current.toString());
        return out;
    }

    /** @return human-readable result; runs on the calling (async) thread. */
    public String start(ServerInfo info) {
        String mode = plugin.getConfig().getString("external-manager.mode", "NONE");
        String template = plugin.getConfig().getString("external-manager.start-command", "");
        if (!"COMMAND".equalsIgnoreCase(mode) || template.isBlank())
            return "External process manager is not configured (external-manager.mode/start-command). Register the server in the proxy and start it with your panel/systemd instead.";
        try {
            List<String> parts = splitCommand(expand(template, info));
            if (parts.isEmpty()) return "Empty start command.";
            Path logDir = plugin.getDataFolder().toPath().resolve("logs");
            Files.createDirectories(logDir);
            ProcessBuilder builder = new ProcessBuilder(parts);
            builder.redirectOutput(ProcessBuilder.Redirect.appendTo(logDir.resolve(info.getName() + ".log").toFile()));
            builder.redirectErrorStream(true);
            Process process = builder.start();
            processes.put(info.getName(), process);
            return "Started " + info.getName() + " (pid " + process.pid() + ") via external manager.";
        } catch (IOException ex) {
            return "Failed to start " + info.getName() + ": " + ex.getMessage();
        }
    }

    public String stop(ServerInfo info) {
        Process tracked = processes.remove(info.getName());
        if (tracked != null && tracked.isAlive()) {
            tracked.destroy();
            return "Stopped " + info.getName() + " (tracked process terminated).";
        }
        String mode = plugin.getConfig().getString("external-manager.mode", "NONE");
        String template = plugin.getConfig().getString("external-manager.stop-command", "");
        if (!"COMMAND".equalsIgnoreCase(mode) || template.isBlank())
            return "No tracked process and no stop-command configured; stop " + info.getName() + " via your external manager.";
        try {
            List<String> parts = splitCommand(expand(template, info));
            Process p = new ProcessBuilder(parts).start();
            if (!p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)) p.destroy();
            return "Stop command executed for " + info.getName() + ".";
        } catch (Exception ex) {
            return "Failed to run stop command: " + ex.getMessage();
        }
    }

    public String restart(ServerInfo info) {
        String stopResult = stop(info);
        String mode = plugin.getConfig().getString("external-manager.mode", "NONE");
        String restartTemplate = plugin.getConfig().getString("external-manager.restart-command", "");
        if ("COMMAND".equalsIgnoreCase(mode) && !restartTemplate.isBlank()) {
            try {
                Process p = new ProcessBuilder(splitCommand(expand(restartTemplate, info))).start();
                processes.put(info.getName(), p);
                return stopResult + " Restart command issued.";
            } catch (IOException ex) {
                return stopResult + " Restart failed: " + ex.getMessage();
            }
        }
        return stopResult + " " + start(info);
    }

    public boolean processAlive(String name) {
        Process p = processes.get(name);
        return p != null && p.isAlive();
    }

    public void shutdown() { processes.values().forEach(p -> { if (p.isAlive()) p.destroy(); }); }
}
