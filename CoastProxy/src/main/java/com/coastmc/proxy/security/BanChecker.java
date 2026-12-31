package com.coastmc.proxy.security;

import com.coastmc.api.model.Punishment;
import com.coastmc.api.model.PunishmentType;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.proxy.config.ProxyConfig;
import com.coastmc.proxy.util.YamlFiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Reads the shared CoastPunishments YAML store (shared filesystem deployment)
 * and exposes the currently active network bans for login enforcement.
 * Missing directory = no bans file yet (first run), never a hard failure.
 */
public final class BanChecker {
    public record ActiveBan(String reason, Long expiresAt, String issuerName) {}

    private final ProxyConfig config;
    private final Map<UUID, ActiveBan> bans = new ConcurrentHashMap<>();

    public BanChecker(ProxyConfig config) { this.config = config; }

    public synchronized void reload() {
        Map<UUID, ActiveBan> loaded = new ConcurrentHashMap<>();
        Path dir = config.punishmentsDir();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> stream = Files.list(dir)) {
                for (Path file : stream.filter(p -> p.getFileName().toString().endsWith(".yml")).toList()) {
                    loadFile(file, loaded);
                }
            } catch (Exception e) {
                System.err.println("[CoastProxy] Ban reload failed: " + e.getMessage());
            }
        }
        bans.clear();
        bans.putAll(loaded);
    }

    private void loadFile(Path file, Map<UUID, ActiveBan> into) {
        try {
            Map<String, Object> data = YamlFiles.read(file);
            String uuidText = YamlMaps.getString(data, "target-uuid", "");
            if (uuidText.isBlank()) return;
            UUID target = UUID.fromString(uuidText);
            Object entriesObj = data.get("entries");
            if (!(entriesObj instanceof List<?> entries)) return;
            long now = System.currentTimeMillis();
            for (Object entryObj : entries) {
                if (!(entryObj instanceof Map<?, ?> raw)) continue;
                @SuppressWarnings("unchecked") Map<String, Object> entry = (Map<String, Object>) raw;
                Punishment p = Punishment.fromMap(entry);
                if (p.getType() == PunishmentType.BAN || p.getType() == PunishmentType.TEMPBAN) {
                    if (p.isActive(now)) into.put(target, new ActiveBan(p.getReason(), p.getExpiresAt(), p.getIssuerName()));
                }
            }
        } catch (Exception e) {
            System.err.println("[CoastProxy] Ignoring unreadable punishment file " + file + ": " + e.getMessage());
        }
    }

    public Optional<ActiveBan> activeBan(UUID uuid) { return Optional.ofNullable(bans.get(uuid)); }
    public int knownBans() { return bans.size(); }
}
