package com.coastmc.proxy.config;

import com.coastmc.api.storage.YamlMaps;
import com.coastmc.proxy.util.YamlFiles;

import java.nio.file.Path;
import java.util.*;

public final class ProxyConfig {
    private final Path dataDir;
    private Map<String, Object> root;
    private String fallbackGroup = "LOBBY";
    private boolean maintenanceEnabled;
    private String maintenanceReason = "Network maintenance";
    private String maintenanceBypassPermission = "coast.maintenance.bypass";
    private int loginRateLimitPerMinute = 12;
    private boolean allowDynamicRegistration = true;
    private boolean queueEnabled = true;
    private int queueTickSeconds = 1;
    private Path punishmentsDir;
    private Path punishmentNamesFile;
    private int healthPingSeconds = 10;

    public record QueueDef(String group, boolean enabled, String targetGroup, Map<String, Integer> priorities) {}

    private final Map<String, QueueDef> queues = new LinkedHashMap<>();

    public ProxyConfig(Path dataDir) {
        this.dataDir = dataDir;
        reload();
    }

    public synchronized void reload() {
        this.root = YamlFiles.read(dataDir.resolve("config.yml"));
        fallbackGroup = YamlMaps.getString(root, "fallback-group", "LOBBY").toUpperCase(Locale.ROOT);
        Map<String, Object> maintenance = YamlMaps.getMap(root, "maintenance");
        maintenanceEnabled = YamlMaps.getBoolean(maintenance, "enabled", false);
        maintenanceReason = YamlMaps.getString(maintenance, "reason", "Network maintenance");
        maintenanceBypassPermission = YamlMaps.getString(maintenance, "bypass-permission", "coast.maintenance.bypass");
        Map<String, Object> security = YamlMaps.getMap(root, "security");
        loginRateLimitPerMinute = Math.max(1, YamlMaps.getInt(security, "login-rate-limit-per-minute", 12));
        allowDynamicRegistration = YamlMaps.getBoolean(security, "allow-dynamic-server-registration", true);
        Map<String, Object> queue = YamlMaps.getMap(root, "queue");
        queueEnabled = YamlMaps.getBoolean(queue, "enabled", true);
        queueTickSeconds = Math.max(1, YamlMaps.getInt(queue, "tick-seconds", 1));
        Map<String, Object> health = YamlMaps.getMap(root, "health");
        healthPingSeconds = Math.max(2, YamlMaps.getInt(health, "ping-seconds", 10));

        Map<String, Object> punishments = YamlMaps.getMap(root, "punishments");
        String pDir = YamlMaps.getString(punishments, "shared-directory", "../../CoastPunishments/data/punishments");
        String nFile = YamlMaps.getString(punishments, "names-file", "../../CoastPunishments/data/names.yml");
        punishmentsDir = dataDir.resolve(pDir).normalize();
        punishmentNamesFile = dataDir.resolve(nFile).normalize();

        // Runtime maintenance toggle (maintenance.yml) overrides the static config default.
        Map<String, Object> runtime = YamlFiles.read(dataDir.resolve("maintenance.yml"));
        if (runtime.containsKey("enabled")) maintenanceEnabled = YamlMaps.getBoolean(runtime, "enabled", maintenanceEnabled);
        if (runtime.containsKey("reason")) maintenanceReason = YamlMaps.getString(runtime, "reason", maintenanceReason);

        queues.clear();
        Map<String, Object> qRoot = YamlFiles.read(dataDir.resolve("queues.yml"));
        for (Map.Entry<String, Object> e : YamlMaps.getMap(qRoot, "queues").entrySet()) {
            Map<String, Object> qm = YamlMaps.getMap(YamlMaps.getMap(qRoot, "queues"), e.getKey());
            Map<String, Integer> priorities = new LinkedHashMap<>();
            for (Map.Entry<String, Object> pe : YamlMaps.getMap(qm, "priority-permissions").entrySet())
                priorities.put(pe.getKey(), YamlMaps.getInt(Map.of(pe.getKey(), pe.getValue()), pe.getKey(), 0));
            String group = e.getKey().toUpperCase(Locale.ROOT);
            queues.put(group, new QueueDef(group, YamlMaps.getBoolean(qm, "enabled", true),
                    YamlMaps.getString(qm, "target-group", group).toUpperCase(Locale.ROOT), priorities));
        }
    }

    public synchronized void setMaintenance(boolean enabled, String reason) {
        maintenanceEnabled = enabled;
        if (reason != null && !reason.isBlank()) maintenanceReason = reason;
        Map<String, Object> runtime = new LinkedHashMap<>();
        runtime.put("enabled", maintenanceEnabled);
        runtime.put("reason", maintenanceReason);
        YamlFiles.write(dataDir.resolve("maintenance.yml"), runtime);
    }

    public String fallbackGroup() { return fallbackGroup; }
    public synchronized boolean isMaintenanceEnabled() { return maintenanceEnabled; }
    public synchronized String maintenanceReason() { return maintenanceReason; }
    public String maintenanceBypassPermission() { return maintenanceBypassPermission; }
    public int loginRateLimitPerMinute() { return loginRateLimitPerMinute; }
    public boolean allowDynamicRegistration() { return allowDynamicRegistration; }
    public boolean queueEnabled() { return queueEnabled; }
    public int queueTickSeconds() { return queueTickSeconds; }
    public Path punishmentsDir() { return punishmentsDir; }
    public Path punishmentNamesFile() { return punishmentNamesFile; }
    public int healthPingSeconds() { return healthPingSeconds; }
    public Map<String, QueueDef> queues() { return Map.copyOf(queues); }
    public Optional<QueueDef> queue(String group) { return Optional.ofNullable(queues.get(group.toUpperCase(Locale.ROOT))); }
    public Map<String, Object> raw() { return root; }
}
