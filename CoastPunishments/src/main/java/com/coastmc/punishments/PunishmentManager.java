package com.coastmc.punishments;

import com.coastmc.api.model.Punishment;
import com.coastmc.api.model.PunishmentType;
import com.coastmc.api.punishment.PunishmentService;
import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent moderation store: one YAML file per target player under
 * data/punishments/&lt;uuid&gt;.yml ({target-uuid, target-name, entries:[...]})
 * plus a names index. This exact layout is what CoastProxy's BanChecker reads
 * for login enforcement on shared-filesystem deployments.
 */
public final class PunishmentManager implements PunishmentService {
    private final JavaPlugin plugin;
    private final StorageProvider storage;
    private final Map<String, UUID> nameIndex = new ConcurrentHashMap<>();
    private final Object lock = new Object();

    public PunishmentManager(JavaPlugin plugin, StorageProvider storage) {
        this.plugin = plugin; this.storage = storage;
        reloadNames();
    }

    public void reloadNames() {
        nameIndex.clear();
        try {
            for (Map.Entry<String, Object> e : storage.loadSync("names").entrySet())
                nameIndex.put(e.getKey().toLowerCase(Locale.ROOT), UUID.fromString(String.valueOf(e.getValue())));
        } catch (Exception ex) { plugin.getLogger().warning("Name index load failed: " + ex.getMessage()); }
    }

    private String section(UUID uuid) { return "punishments/" + uuid; }

    /** Sync load — call from async threads (pre-login/chat) or accept the small file read on command paths. */
    public List<Punishment> historySync(UUID uuid) {
        try {
            Map<String, Object> data = storage.loadSync(section(uuid));
            List<Punishment> out = new ArrayList<>();
            Object entries = data.get("entries");
            if (entries instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> raw) {
                        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) raw;
                        out.add(Punishment.fromMap(m));
                    }
                }
            }
            out.sort(Comparator.comparingLong(Punishment::getCreatedAt).reversed());
            return out;
        } catch (Exception ex) {
            plugin.getLogger().warning("Punishment history load failed for " + uuid + ": " + ex.getMessage());
            return List.of();
        }
    }

    public void rememberName(UUID uuid, String name) {
        if (name == null || name.isBlank() || uuid == null) return;
        nameIndex.put(name.toLowerCase(Locale.ROOT), uuid);
        synchronized (lock) {
            try {
                Map<String, Object> names = storage.loadSync("names");
                names.put(name.toLowerCase(Locale.ROOT), uuid.toString());
                storage.save("names", names);
            } catch (Exception ex) { plugin.getLogger().warning("Name index save failed: " + ex.getMessage()); }
        }
    }

    @Override public CompletableFuture<Optional<UUID>> uuidByName(String name) {
        return CompletableFuture.supplyAsync(() -> {
            UUID hit = nameIndex.get(name.toLowerCase(Locale.ROOT));
            if (hit != null) return Optional.of(hit);
            // Online fallback
            var online = Bukkit.getPlayerExact(name);
            if (online != null) { rememberName(online.getUniqueId(), online.getName()); return Optional.of(online.getUniqueId()); }
            // Core profile index fallback (shared CoastCore storage on this backend)
            try {
                Map<String, Object> names = com.coastmc.api.CoastAPI.storage().loadSync("names");
                String id = YamlMaps.getString(names, name.toLowerCase(Locale.ROOT), "");
                if (!id.isBlank()) { UUID uuid = UUID.fromString(id); rememberName(uuid, name); return Optional.of(uuid); }
            } catch (Exception ignored) {}
            return Optional.empty();
        });
    }

    private Punishment append(Punishment punishment) {
        synchronized (lock) {
            Map<String, Object> data = storage.loadSync(section(punishment.getTargetUuid()));
            List<Object> entries = new ArrayList<>();
            Object existing = data.get("entries");
            if (existing instanceof List<?> list) entries.addAll(list);
            entries.add(punishment.toMap());
            data.put("target-uuid", punishment.getTargetUuid().toString());
            data.put("target-name", punishment.getTargetName());
            data.put("entries", entries);
            storage.saveSync(section(punishment.getTargetUuid()), data);
            rememberName(punishment.getTargetUuid(), punishment.getTargetName());
        }
        return punishment;
    }

    @Override
    public CompletableFuture<Punishment> punish(UUID target, String targetName, PunishmentType type, String reason,
                                                String issuerName, UUID issuerUuid, Duration duration, String evidence) {
        return CompletableFuture.supplyAsync(() -> {
            Punishment p = new Punishment(target, targetName, type, reason == null ? "" : reason);
            p.setIssuerName(issuerName == null ? "Console" : issuerName);
            p.setIssuerUuid(issuerUuid);
            p.setEvidence(evidence == null ? "" : evidence);
            if (duration != null) p.setExpiresAt(System.currentTimeMillis() + duration.toMillis());
            return append(p);
        });
    }

    @Override
    public CompletableFuture<Boolean> revoke(UUID target, PunishmentType type, String revokedBy) {
        return CompletableFuture.supplyAsync(() -> {
            synchronized (lock) {
                Map<String, Object> data = storage.loadSync(section(target));
                Object entriesObj = data.get("entries");
                if (!(entriesObj instanceof List<?> rawList)) return false;
                List<Object> entries = new ArrayList<>(rawList);
                long now = System.currentTimeMillis();
                boolean changed = false;
                // Revoke the most recent active matching punishment (search from newest).
                for (int i = entries.size() - 1; i >= 0; i--) {
                    if (!(entries.get(i) instanceof Map<?, ?> raw)) continue;
                    @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) raw;
                    Punishment p = Punishment.fromMap(new LinkedHashMap<>(m));
                    boolean matches = p.getType().isBan() == type.isBan() && p.getType().isMute() == type.isMute();
                    if (matches && p.isActive(now)) {
                        m.put("revoked", true);
                        m.put("revoked-by", revokedBy == null ? "Console" : revokedBy);
                        m.put("revoked-at", now);
                        entries.set(i, m);
                        changed = true;
                        break;
                    }
                }
                if (changed) {
                    data.put("entries", entries);
                    storage.saveSync(section(target), data);
                }
                return changed;
            }
        });
    }

    @Override public CompletableFuture<List<Punishment>> history(UUID target) {
        return CompletableFuture.supplyAsync(() -> historySync(target));
    }

    @Override public CompletableFuture<Optional<Punishment>> activeBan(UUID target) {
        return CompletableFuture.supplyAsync(() -> historySync(target).stream()
                .filter(p -> p.getType().isBan() && p.isActive(System.currentTimeMillis())).findFirst());
    }
    @Override public CompletableFuture<Optional<Punishment>> activeMute(UUID target) {
        return CompletableFuture.supplyAsync(() -> historySync(target).stream()
                .filter(p -> p.getType().isMute() && p.isActive(System.currentTimeMillis())).findFirst());
    }

    @Override public CompletableFuture<List<Punishment>> activeBans() {
        return CompletableFuture.supplyAsync(() -> {
            List<Punishment> out = new ArrayList<>();
            long now = System.currentTimeMillis();
            for (String sectionName : storage.listSections("punishments")) {
                try {
                    UUID uuid = UUID.fromString(sectionName);
                    for (Punishment p : historySync(uuid))
                        if (p.getType().isBan() && p.isActive(now)) out.add(p);
                } catch (Exception ignored) {}
            }
            out.sort(Comparator.comparingLong(Punishment::getCreatedAt).reversed());
            return out;
        });
    }

    public Optional<Punishment> activeBanSync(UUID target) {
        return historySync(target).stream().filter(p -> p.getType().isBan() && p.isActive(System.currentTimeMillis())).findFirst();
    }
    public Optional<Punishment> activeMuteSync(UUID target) {
        return historySync(target).stream().filter(p -> p.getType().isMute() && p.isActive(System.currentTimeMillis())).findFirst();
    }

    // ---- Reports ----
    public CompletableFuture<Punishment> addReport(UUID reporter, String reporterName, UUID target, String targetName, String reason) {
        return CompletableFuture.supplyAsync(() -> {
            Punishment report = new Punishment(target, targetName, PunishmentType.WARN, reason);
            report.setIssuerName(reporterName == null ? "Console" : reporterName);
            report.setIssuerUuid(reporter);
            report.setEvidence("report");
            synchronized (lock) {
                String section = "reports/" + target;
                Map<String, Object> data = storage.loadSync(section);
                List<Object> entries = new ArrayList<>();
                Object existing = data.get("entries");
                if (existing instanceof List<?> list) entries.addAll(list);
                entries.add(report.toMap());
                data.put("target-uuid", target.toString());
                data.put("target-name", targetName);
                data.put("entries", entries);
                storage.saveSync(section, data);
            }
            return report;
        });
    }

    public List<Punishment> reportsSync(UUID target) {
        try {
            Map<String, Object> data = storage.loadSync("reports/" + target);
            List<Punishment> out = new ArrayList<>();
            if (data.get("entries") instanceof List<?> list) {
                for (Object o : list) if (o instanceof Map<?, ?> raw) {
                    @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) raw;
                    out.add(Punishment.fromMap(m));
                }
            }
            out.sort(Comparator.comparingLong(Punishment::getCreatedAt).reversed());
            return out;
        } catch (Exception ex) { return List.of(); }
    }

    public void shutdown() { storage.shutdown(); }
}
