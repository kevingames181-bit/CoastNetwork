package com.coastmc.proxy.session;

import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.storage.YamlMaps;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Live connection sessions plus per-player connection history persisted as YAML. */
public final class SessionManager {
    public static final class Session {
        private final UUID uuid;
        private final String username;
        private final long loginAt;
        private volatile String serverName;
        public Session(UUID uuid, String username, long loginAt, String serverName) {
            this.uuid = uuid; this.username = username; this.loginAt = loginAt; this.serverName = serverName;
        }
        public UUID uuid() { return uuid; }
        public String username() { return username; }
        public long loginAt() { return loginAt; }
        public String serverName() { return serverName; }
        public void serverName(String serverName) { this.serverName = serverName; }
    }

    private final StorageProvider storage;
    private final Map<UUID, Session> active = new ConcurrentHashMap<>();

    public SessionManager(StorageProvider storage) { this.storage = storage; }

    public Session start(UUID uuid, String username) {
        Session session = new Session(uuid, username, System.currentTimeMillis(), "");
        active.put(uuid, session);
        return session;
    }

    public void setServer(UUID uuid, String serverName) {
        Session s = active.get(uuid);
        if (s != null) s.serverName(serverName);
    }

    public Optional<Session> get(UUID uuid) { return Optional.ofNullable(active.get(uuid)); }
    public int activeCount() { return active.size(); }
    public Collection<Session> activeSessions() { return List.copyOf(active.values()); }

    public void end(UUID uuid) {
        Session session = active.remove(uuid);
        if (session == null) return;
        long logout = System.currentTimeMillis();
        String section = "sessions/" + uuid;
        Map<String, Object> data = storage.loadSync(section);
        List<Object> history = new ArrayList<>();
        Object existing = data.get("history");
        if (existing instanceof List<?> list) history.addAll(list);
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("username", session.username());
        entry.put("login", session.loginAt());
        entry.put("logout", logout);
        entry.put("seconds", (logout - session.loginAt()) / 1000);
        entry.put("last-server", session.serverName());
        history.add(entry);
        data.put("uuid", uuid.toString());
        data.put("username", session.username());
        data.put("history", history);
        storage.save(section, data).exceptionally(ex -> {
            System.err.println("[CoastProxy] Failed to save session history for " + uuid + ": " + ex.getMessage());
            return null;
        });
    }

    public Map<String, Object> history(UUID uuid) {
        return storage.loadSync("sessions/" + uuid);
    }
}
