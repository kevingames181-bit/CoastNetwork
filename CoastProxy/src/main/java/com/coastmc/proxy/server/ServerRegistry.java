package com.coastmc.proxy.server;

import com.coastmc.api.model.ServerInfo;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.proxy.util.YamlFiles;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Network server registry: static entries from servers.yml plus dynamically
 * registered servers announced by bridge heartbeats. Selection is load-aware.
 */
public final class ServerRegistry {
    private final ProxyServer proxy;
    private final Path dataDir;
    private final Map<String, ServerInfo> servers = new ConcurrentHashMap<>();

    public ServerRegistry(ProxyServer proxy, Path dataDir) {
        this.proxy = proxy;
        this.dataDir = dataDir;
    }

    public synchronized void reload() {
        Map<String, Object> root = YamlFiles.read(dataDir.resolve("servers.yml"));
        Map<String, Object> entries = YamlMaps.getMap(root, "servers");
        Set<String> wanted = new HashSet<>();
        for (Map.Entry<String, Object> e : entries.entrySet()) {
            wanted.add(e.getKey());
            ServerInfo info = ServerInfo.fromMap(e.getKey(), YamlMaps.getMap(entries, e.getKey()));
            registerVelocity(info);
            info.setOnline(true);
            servers.put(info.getName(), info);
        }
        for (String existing : new ArrayList<>(servers.keySet())) {
            if (!wanted.contains(existing)) {
                proxy.getServer(existing).ifPresent(rs -> proxy.unregisterServer(rs.getServerInfo()));
                servers.remove(existing);
            }
        }
        refreshCounts();
    }

    private void registerVelocity(ServerInfo info) {
        proxy.getServer(info.getName()).ifPresent(rs -> proxy.unregisterServer(rs.getServerInfo()));
        com.velocitypowered.api.proxy.server.ServerInfo velocityInfo = new com.velocitypowered.api.proxy.server.ServerInfo(info.getName(),
                new InetSocketAddress(info.getHost(), info.getPort()));
        proxy.registerServer(velocityInfo);
    }

    /** Dynamic registration from a bridge heartbeat (host/port may be empty when unknown). */
    public synchronized boolean registerDynamic(String name, String group, String host, int port, int maxPlayers, boolean allow) {
        if (!allow) return false;
        ServerInfo existing = servers.get(name);
        if (existing != null) {
            existing.setCachedMax(maxPlayers > 0 ? maxPlayers : existing.getCachedMax());
            return true;
        }
        ServerInfo info = new ServerInfo(name);
        info.setGroup(group == null || group.isBlank() ? "LOBBY" : group);
        info.setHost(host == null || host.isBlank() ? "127.0.0.1" : host);
        info.setPort(port > 0 ? port : 25565);
        info.setMaxPlayers(maxPlayers > 0 ? maxPlayers : 100);
        info.setOnline(true);
        registerVelocity(info);
        servers.put(name, info);
        return true;
    }

    public boolean unregister(String name) {
        ServerInfo removed = servers.remove(name);
        proxy.getServer(name).ifPresent(rs -> proxy.unregisterServer(rs.getServerInfo()));
        return removed != null;
    }

    public synchronized void refreshCounts() {
        for (ServerInfo info : servers.values()) {
            proxy.getServer(info.getName()).ifPresent(rs -> {
                info.setCachedPlayers(rs.getPlayersConnected().size());
                if (info.getCachedMax() <= 0) info.setCachedMax(rs.getPlayersConnected().size());
            });
        }
    }

    public void refreshPing() {
        for (ServerInfo info : new ArrayList<>(servers.values())) {
            proxy.getServer(info.getName()).ifPresentOrElse(rs -> {
                if (info.getCachedMax() <= 0) info.setCachedMax(info.getMaxPlayers());
                rs.ping().whenComplete((ping, error) -> {
                    if (error == null && ping != null) {
                        info.setOnline(true);
                        ping.getPlayers().ifPresent(players -> {
                            info.setCachedPlayers(players.getOnline());
                            if (players.getMax() > 0) info.setCachedMax(players.getMax());
                        });
                    } else {
                        // No ping answer does not necessarily mean down when players are connected.
                        if (rs.getPlayersConnected().isEmpty()) info.setOnline(false);
                    }
                });
            }, () -> info.setOnline(false));
        }
    }

    public Optional<ServerInfo> info(String name) { return Optional.ofNullable(servers.get(name)); }
    public Collection<ServerInfo> all() { return List.copyOf(servers.values()); }
    public List<ServerInfo> byGroup(String group) {
        String g = group.toUpperCase(Locale.ROOT);
        List<ServerInfo> out = new ArrayList<>();
        for (ServerInfo s : servers.values()) if (s.getGroup().equalsIgnoreCase(g)) out.add(s);
        out.sort(Comparator.comparing(ServerInfo::getName));
        return out;
    }
    public Set<String> groups() {
        Set<String> out = new TreeSet<>();
        for (ServerInfo s : servers.values()) out.add(s.getGroup());
        return out;
    }
    public int totalPlayers() { return proxy.getPlayerCount(); }

    public Optional<RegisteredServer> currentInGroup(Player player, String group) {
        return player.getCurrentServer().map(connection -> connection.getServer())
                .filter(server -> info(server.getServerInfo().getName()).map(i -> i.getGroup().equalsIgnoreCase(group)).orElse(false));
    }

    public boolean isGroupOffline(String group) {
        List<ServerInfo> members = byGroup(group);
        return !members.isEmpty() && members.stream().noneMatch(ServerInfo::isOnline);
    }

    public Optional<RegisteredServer> chooseInGroup(String group) { return choose(group, true); }

    public Optional<RegisteredServer> chooseFallback(String group) {
        return choose(group, true).or(() -> choose(group, false));
    }

    private Optional<RegisteredServer> choose(String group, boolean onlineOnly) {
        refreshCounts();
        RegisteredServer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerInfo info : byGroup(group)) {
            if (!info.isEnabled() || info.isMaintenance() || onlineOnly && !info.isOnline()) continue;
            Optional<RegisteredServer> candidate = proxy.getServer(info.getName());
            if (candidate.isEmpty()) continue;
            int players = candidate.get().getPlayersConnected().size();
            int capacity = info.getCachedMax() > 0 ? info.getCachedMax() : info.getMaxPlayers();
            if (capacity > 0 && players >= capacity) continue;
            double score = capacity <= 0 ? 1.0 : (double) players / capacity;
            if (score < bestScore) {
                best = candidate.get();
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<RegisteredServer> chooseSpecific(String name) {
        return proxy.getServer(name);
    }

    public void save() {
        Map<String, Object> serversMap = new LinkedHashMap<>();
        List<ServerInfo> sorted = new ArrayList<>(servers.values());
        sorted.sort(Comparator.comparing(ServerInfo::getName));
        for (ServerInfo info : sorted) serversMap.put(info.getName(), info.toMap());
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("servers", serversMap);
        YamlFiles.write(dataDir.resolve("servers.yml"), root);
    }

    public void markCurrentServers(Player player) {
        player.getCurrentServer().ifPresent(conn -> {
            ServerInfo info = servers.get(conn.getServerInfo().getName());
            if (info != null) info.setCachedPlayers(conn.getServer().getPlayersConnected().size());
        });
    }
}
