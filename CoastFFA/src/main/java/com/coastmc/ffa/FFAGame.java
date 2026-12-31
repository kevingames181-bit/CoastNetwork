package com.coastmc.ffa;

import com.coastmc.api.minigame.GameContext;
import com.coastmc.api.minigame.MapInfo;
import com.coastmc.api.minigame.Minigame;
import com.coastmc.api.stats.StatisticsService;
import com.coastmc.api.voting.EnvironmentOption;
import com.coastmc.api.voting.VotingResult;
import com.coastmc.api.voting.VotingService;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.game.ArenaBlockTracker;
import com.coastmc.core.game.PlayerStateSnapshot;
import com.coastmc.core.game.VoteMenu;
import com.coastmc.core.game.WorldArenas;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * CoastFFA: continuous free-for-all deathmatch on a dedicated server.
 * A session starts (map vote -> environment vote -> countdown) once enough
 * players join, then runs until empty or an admin stops it. Kills, deaths,
 * streaks and playtime are recorded to CoastStatistics (gamemode "ffa") when
 * installed; inventories are snapshotted and restored on leave.
 */
public final class FFAGame implements Minigame {
    enum State { VOTING_MAP, VOTING_ENV, COUNTDOWN, LIVE }

    static final class Score {
        int kills, deaths, streak, bestStreak;
    }

    static final class Session {
        final String id = UUID.randomUUID().toString().substring(0, 8);
        final GameContext context = new GameContext("ffa");
        final Set<UUID> participants = new LinkedHashSet<>();
        final Map<UUID, Score> scores = new ConcurrentHashMap<>();
        final Set<UUID> countedPlayed = ConcurrentHashMap.newKeySet();
        State state = State.VOTING_MAP;
        MapInfo map;
        EnvironmentOption environment = EnvironmentOption.DAY;
        Location origin;
        long startedAt;
    }

    private final FFAPlugin plugin;
    private final CoastCorePlugin core;
    private final VotingService voting = new VotingService();
    private final Map<UUID, PlayerStateSnapshot> snapshots = new ConcurrentHashMap<>();
    private final ArenaBlockTracker tracker = new ArenaBlockTracker();
    private final Random random = new Random();
    private Session session;
    private BukkitTask voteTask;
    private BukkitTask countdownTask;
    private BukkitTask playtimeTask;
    private String activeVoteSession;
    private Consumer<VotingResult> activeVoteClose;
    private String voteTitle;
    private List<VoteMenu.Option> voteOptions = List.of();
    private StatisticsService statisticsService;
    private boolean statisticsLoaded;

    public FFAGame(FFAPlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    @Override public String id() { return "ffa"; }
    @Override public String displayName() { return "FFA Arena"; }
    @Override public int minPlayers() { return Math.max(1, plugin.getConfig().getInt("min-players", 2)); }
    @Override public int maxPlayers() { return Math.max(minPlayers(), plugin.getConfig().getInt("max-players", 32)); }

    public Session session() { return session; }
    public boolean isParticipant(UUID uuid) { return session != null && session.participants.contains(uuid); }
    public boolean isLive() { return session != null && session.state == State.LIVE; }
    public boolean hasActiveVote() { return activeVoteSession != null; }
    public List<String> voteOptionIds() {
        if (activeVoteSession == null) return List.of();
        var s = voting.session(activeVoteSession);
        return s == null ? List.of() : s.options();
    }

    private StatisticsService statistics() {
        if (!statisticsLoaded) {
            statisticsLoaded = true;
            try { statisticsService = Bukkit.getServicesManager().load(StatisticsService.class); } catch (Throwable ignored) {}
        }
        return statisticsService;
    }

    // ---------- joining / leaving ----------
    public String join(Player player) {
        UUID uuid = player.getUniqueId();
        if (session != null && session.participants.contains(uuid)) return "You are already in the FFA session.";
        if (session == null) {
            GameContext context = new GameContext(id());
            context.set("players", List.of(uuid));
            onGameCreate(context);
        } else {
            session.participants.add(uuid);
            session.scores.putIfAbsent(uuid, new Score());
            snapshots.putIfAbsent(uuid, PlayerStateSnapshot.capture(player));
            onPlayerJoin(session.context, uuid);
            if (session.state == State.LIVE) {
                spawnIn(player);
                if (statistics() != null && session.countedPlayed.add(uuid)) statistics().recordPlayed(uuid, id());
            } else {
                player.getInventory().clear();
                player.setGameMode(GameMode.ADVENTURE);
                Location lobby = lobbyLocation();
                if (lobby != null) player.teleport(lobby);
                if (activeVoteSession != null && !voteOptions.isEmpty())
                    new VoteMenu(voteTitle, activeVoteSession, voteOptions, voting, this::voteWeight, null).open(player);
            }
        }
        maybeStartVoting();
        return "Joined FFA (" + (session == null ? 0 : session.participants.size()) + " playing).";
    }

    public boolean leave(Player player) {
        UUID uuid = player.getUniqueId();
        if (session == null || !session.participants.contains(uuid)) return false;
        removeParticipant(uuid, true);
        return true;
    }

    private void removeParticipant(UUID uuid, boolean restore) {
        if (session == null) return;
        session.participants.remove(uuid);
        session.scores.remove(uuid);
        onPlayerLeave(session.context, uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (restore && p != null) {
            PlayerStateSnapshot snap = snapshots.remove(uuid);
            if (snap != null) snap.restore(p);
            else { p.getInventory().clear(); p.setGameMode(GameMode.SURVIVAL); }
        } else snapshots.remove(uuid);
        if (session.participants.isEmpty()) endSession();
    }

    public void handleJoin(Player player) {
        if (!plugin.getConfig().getBoolean("auto-join-on-join", true)) return;
        String result = join(player);
        player.sendMessage(ChatUtil.message("<gray>" + result + "</gray>"));
    }

    public void handleQuit(Player player) {
        if (isParticipant(player.getUniqueId())) removeParticipant(player.getUniqueId(), false);
    }

    private void maybeStartVoting() {
        if (session != null && session.state == State.VOTING_MAP && activeVoteSession == null
                && session.participants.size() >= minPlayers()) {
            beginMapVote();
        }
    }

    // ---------- Minigame lifecycle ----------
    @Override public void onGameCreate(GameContext context) {
        @SuppressWarnings("unchecked") List<UUID> players = (List<UUID>) context.get("players", List.class);
        session = new Session();
        session.origin = ensureArena(null);
        if (players != null) {
            for (UUID uuid : players) {
                session.participants.add(uuid);
                session.scores.put(uuid, new Score());
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    snapshots.put(uuid, PlayerStateSnapshot.capture(p));
                    p.getInventory().clear();
                    p.setGameMode(GameMode.ADVENTURE);
                    Location lobby = lobbyLocation();
                    if (lobby != null) p.teleport(lobby);
                }
            }
        }
    }

    @Override public void onGameStart(GameContext context) {
        // Session goes LIVE in startLive().
    }

    @Override public void onRoundStart(GameContext context) {
        // FFA is continuous; "round" == session start.
    }

    @Override public void onPlayerJoin(GameContext context, UUID player) {
        if (session != null) context.set("participants", session.participants.size());
    }

    @Override public void onPlayerLeave(GameContext context, UUID player) {}

    @Override public void onPlayerDeath(GameContext context, UUID player) { handleDeath(player, null); }

    @Override public void onPlayerEliminate(GameContext context, UUID player) {}

    @Override public void onRoundEnd(GameContext context) {}

    @Override public void onGameEnd(GameContext context) {}

    @Override public void onGameReset(GameContext context) {
        cancelTasks();
        tracker.reset();
    }

    // ---------- voting ----------
    private void beginMapVote() {
        if (session == null) return;
        List<MapInfo> maps = new ArrayList<>();
        for (MapInfo map : core.maps().registry().list(id())) if (map.isEnabled()) maps.add(map);
        int maxOptions = Math.max(2, plugin.getConfig().getInt("vote-max-options", 5));
        if (maps.size() >= 2) {
            List<MapInfo> options = maps.subList(0, Math.min(maps.size(), maxOptions));
            List<String> ids = options.stream().map(MapInfo::getName).toList();
            session.state = State.VOTING_MAP;
            String sessId = "ffa-map-" + session.id;
            startVote(sessId, "<#A855F7><bold>Vote: Map</bold>", ids,
                    mapId -> {
                        MapInfo map = core.maps().registry().get(id(), mapId).orElse(null);
                        return new VoteMenu.Option(mapId, map == null ? mapId : map.getDisplayName(),
                                map == null ? org.bukkit.Material.PAPER : ItemBuilder.material(map.getPreviewMaterial(), org.bukkit.Material.PAPER),
                                List.of("<gray>Click to vote</gray>"));
                    },
                    result -> {
                        session.map = core.maps().registry().get(id(), result.winner()).orElse(options.get(0));
                        broadcast("<gray>Map: <#C084FC>" + session.map.getDisplayName() + "</#C084FC></gray>");
                        beginEnvironmentVote();
                    });
        } else {
            session.map = maps.isEmpty() ? null : maps.get(0);
            beginEnvironmentVote();
        }
    }

    private void beginEnvironmentVote() {
        if (session == null) return;
        session.state = State.VOTING_ENV;
        String sessId = "ffa-env-" + session.id;
        List<String> ids = Arrays.stream(EnvironmentOption.values()).map(EnvironmentOption::name).toList();
        startVote(sessId, "<#A855F7><bold>Vote: Environment</bold>", ids,
                envId -> {
                    EnvironmentOption env = EnvironmentOption.fromString(envId);
                    org.bukkit.Material mat = switch (env) {
                        case DAY -> org.bukkit.Material.SUNFLOWER;
                        case SUNSET -> org.bukkit.Material.ORANGE_DYE;
                        case NIGHT -> org.bukkit.Material.ENDER_PEARL;
                    };
                    return new VoteMenu.Option(envId, "<white>" + env.displayName() + "</white>", mat,
                            List.of("<gray>Click to vote</gray>"));
                },
                result -> {
                    session.environment = EnvironmentOption.fromString(result.winner());
                    applyEnvironment();
                    beginCountdown();
                });
    }

    private void applyEnvironment() {
        if (session == null || session.origin == null || session.origin.getWorld() == null) return;
        World world = session.origin.getWorld();
        world.setTime(session.environment.worldTime());
        world.setStorm(false);
        world.setThundering(false);
        broadcast("<gray>Environment: <#C084FC>" + session.environment.displayName() + "</#C084FC></gray>");
    }

    private void startVote(String sessionId, String title, List<String> optionIds,
                           Function<String, VoteMenu.Option> optionFactory,
                           Consumer<VotingResult> onClose) {
        int timeout = Math.max(3, plugin.getConfig().getInt("vote-seconds", 12));
        voting.createSession(sessionId, optionIds, timeout);
        activeVoteSession = sessionId;
        activeVoteClose = onClose;
        voteTitle = title;
        voteOptions = optionIds.stream().map(optionFactory).toList();
        for (UUID uuid : new ArrayList<>(session.participants)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) new VoteMenu(title, sessionId, voteOptions, voting, this::voteWeight, null).open(p);
        }
        broadcast("<gray><#C084FC>" + stripTags(title) + "</#C084FC> — vote in the menu or with /ffa vote <option> (" + timeout + "s).</gray>");
        cancelVoteTask();
        voteTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var current = voting.session(sessionId);
            if (current == null || session == null) { closeActiveVote(); return; }
            long remaining = current.remainingSeconds(System.currentTimeMillis());
            StringBuilder sb = new StringBuilder("<gray>Votes (" + remaining + "s): ");
            for (Map.Entry<String, Integer> e : current.countsSnapshot().entrySet())
                sb.append(e.getKey()).append("=").append(e.getValue()).append(" ");
            sb.append("</gray>");
            broadcast(sb.toString());
            if (remaining <= 0) closeActiveVote();
        }, 20L, 20L);
    }

    public void closeActiveVote() {
        if (activeVoteSession == null) return;
        String sessionId = activeVoteSession;
        Consumer<VotingResult> callback = activeVoteClose;
        activeVoteSession = null;
        activeVoteClose = null;
        voteOptions = List.of();
        cancelVoteTask();
        VotingResult result;
        try { result = voting.close(sessionId); }
        catch (IllegalArgumentException ex) { return; }
        if (callback != null && session != null) callback.accept(result);
    }

    public String vote(Player player, String option) {
        if (activeVoteSession == null) return "No vote is running right now.";
        try {
            voting.vote(activeVoteSession, player.getUniqueId(), option, voteWeight(player));
            return "Vote recorded for " + option + ".";
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
    }

    private int voteWeight(Player player) {
        return player.hasPermission("coast.ffa.vote.weight") ? Math.max(1, plugin.getConfig().getInt("vote-weight", 2)) : 1;
    }

    // ---------- session flow ----------
    private void beginCountdown() {
        if (session == null) return;
        ensureArena(session.map);
        session.context.set("map", session.map == null ? "default" : session.map.getName());
        session.state = State.COUNTDOWN;
        for (UUID uuid : session.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            p.closeInventory();
            Location lobby = lobbyLocation();
            if (lobby != null) p.teleport(lobby);
        }
        int seconds = Math.max(1, plugin.getConfig().getInt("countdown-seconds", 5));
        final int[] remaining = {seconds};
        cancelCountdownTask();
        broadcast("<gray>FFA starting in <#C084FC>" + seconds + "</#C084FC>…</gray>");
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (session == null) { cancelCountdownTask(); return; }
            if (remaining[0] <= 0) { cancelCountdownTask(); startLive(); return; }
            broadcastActionBar("<gray>Starting in <#C084FC>" + remaining[0] + "</#C084FC></gray>");
            remaining[0]--;
        }, 20L, 20L);
    }

    private void startLive() {
        if (session == null) return;
        session.state = State.LIVE;
        session.startedAt = System.currentTimeMillis();
        onGameStart(session.context);
        onRoundStart(session.context);
        var stats = statistics();
        for (UUID uuid : new ArrayList<>(session.participants)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) spawnIn(p);
            if (stats != null && session.countedPlayed.add(uuid)) stats.recordPlayed(uuid, id());
        }
        broadcast("<gray><#C084FC><bold>FFA is live!</bold></#C084FC> First to dominate the arena wins bragging rights.</gray>");
        soundAll(Sound.ENTITY_PLAYER_LEVELUP);
        cancelPlaytimeTask();
        playtimeTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var st = statistics();
            if (st == null || session == null || session.state != State.LIVE) return;
            for (UUID uuid : session.participants) st.addPlaytime(uuid, id(), 60);
        }, 1200L, 1200L);
    }

    private void spawnIn(Player player) {
        equip(player);
        Location spawn = randomSpawn();
        if (spawn != null) player.teleport(spawn);
    }

    public void respawnSetup(Player player) {
        if (!isParticipant(player.getUniqueId()) || !isLive()) return;
        equip(player);
        player.setGameMode(GameMode.SURVIVAL);
    }

    public void handleDeath(UUID victim, UUID killer) {
        if (session == null || session.state != State.LIVE) return;
        if (!session.participants.contains(victim)) return;
        Score victimScore = session.scores.computeIfAbsent(victim, k -> new Score());
        victimScore.deaths++;
        victimScore.streak = 0;
        var stats = statistics();
        if (stats != null) stats.recordDeath(victim, id());
        Player victimP = Bukkit.getPlayer(victim);
        String killerName = null;
        if (killer != null && !killer.equals(victim) && session.participants.contains(killer)) {
            Score killerScore = session.scores.computeIfAbsent(killer, k -> new Score());
            killerScore.kills++;
            killerScore.streak++;
            killerScore.bestStreak = Math.max(killerScore.bestStreak, killerScore.streak);
            if (stats != null) stats.recordElimination(killer, id());
            Player killerP = Bukkit.getPlayer(killer);
            killerName = killerP == null ? null : killerP.getName();
            if (killerP != null && victimP != null) playCosmetic(killerP, "playKill", victimP);
            announceStreak(killerP, killerScore.streak);
        }
        if (victimP != null) {
            int delay = Math.max(1, plugin.getConfig().getInt("respawn-seconds", 3));
            broadcast("<gray><white>" + victimP.getName() + "</white> was eliminated"
                    + (killerName != null ? " by <white>" + killerName + "</white>" : "") + ".</gray>");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (victimP.isOnline() && isParticipant(victim) && !isLive()) return;
                if (victimP.isOnline() && isParticipant(victim)) respawnSetup(victimP);
            }, delay * 20L);
        }
    }

    private void announceStreak(Player player, int streak) {
        if (player == null) return;
        for (int milestone : plugin.getConfig().getIntegerList("streak-announcements")) {
            if (streak == milestone) {
                broadcast("<gray><#C084FC>" + player.getName() + "</#C084FC> is on a <white>" + streak + " kill streak</white>!</gray>");
                playCosmetic(player, "playVictory", null);
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
            }
        }
    }

    private void endSession() {
        if (session == null) return;
        Session ended = session;
        session = null;
        onGameEnd(ended.context);
        onGameReset(ended.context);
        for (UUID uuid : new ArrayList<>(ended.participants)) {
            Player p = Bukkit.getPlayer(uuid);
            PlayerStateSnapshot snap = snapshots.remove(uuid);
            if (p != null && snap != null) snap.restore(p);
            else if (p != null) { p.getInventory().clear(); p.setGameMode(GameMode.SURVIVAL); }
        }
    }

    public void stopSession() {
        if (session == null) return;
        broadcast("<gray>FFA session stopped by an administrator.</gray>");
        List<UUID> everyone = new ArrayList<>(session.participants);
        for (UUID uuid : everyone) removeParticipant(uuid, true);
        if (session != null) endSession();
    }

    // ---------- arena ----------
    private Location ensureArena(MapInfo map) {
        int size = Math.max(8, plugin.getConfig().getInt("arena-size", 48));
        int floorY = plugin.getConfig().getInt("floor-y", 64);
        World world = WorldArenas.ensureWorld(plugin.getConfig().getString("world-name", "coast_ffa"));
        Location origin = WorldArenas.arenaOrigin(world, 0, size, floorY);
        captureRegion(origin, size);
        WorldArenas.buildFloor(origin, size, floorMaterial(map));
        Material wall = wallMaterial(map);
        int wallHeight = Math.max(0, plugin.getConfig().getInt("wall-height", 3));
        for (int x = 0; x < size; x++) {
            for (int y = 1; y <= wallHeight; y++) {
                setTracked(origin, x, y, 0, wall);
                setTracked(origin, x, y, size - 1, wall);
                setTracked(origin, 0, y, x, wall);
                setTracked(origin, size - 1, y, x, wall);
            }
        }
        if (map == null || !"false".equalsIgnoreCase(String.valueOf(map.getSettings().getOrDefault("obstacles", "true")))) {
            int[][] pillars = {{size / 4, size / 4}, {3 * size / 4, size / 4}, {size / 2, size / 2}, {size / 4, 3 * size / 4}, {3 * size / 4, 3 * size / 4}};
            for (int[] pillar : pillars)
                for (int y = 1; y <= 3; y++) setTracked(origin, pillar[0], y, pillar[1], wall);
        }
        applyEnvironmentQuiet(world, session == null ? EnvironmentOption.DAY : session.environment);
        return origin;
    }

    private void applyEnvironmentQuiet(World world, EnvironmentOption env) {
        world.setTime(env.worldTime());
        world.setStorm(false);
        world.setThundering(false);
    }

    private void captureRegion(Location origin, int size) {
        World world = origin.getWorld();
        if (world == null) return;
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                for (int y = 0; y <= 8; y++)
                    tracker.capture(world.getBlockAt(origin.getBlockX() + x, origin.getBlockY() + y, origin.getBlockZ() + z));
    }

    private void setTracked(Location origin, int dx, int dy, int dz, Material material) {
        if (origin.getWorld() == null) return;
        Location loc = new Location(origin.getWorld(), origin.getBlockX() + dx, origin.getBlockY() + dy, origin.getBlockZ() + dz);
        tracker.capture(loc);
        loc.getBlock().setType(material, false);
    }

    public void trackBlock(org.bukkit.block.Block block) { tracker.capture(block); }

    private Material floorMaterial(MapInfo map) {
        String name = map == null ? plugin.getConfig().getString("default-floor-material", "STONE_BRICKS")
                : String.valueOf(map.getSettings().getOrDefault("floor-material", plugin.getConfig().getString("default-floor-material", "STONE_BRICKS")));
        return ItemBuilder.material(name, Material.STONE_BRICKS);
    }
    private Material wallMaterial(MapInfo map) {
        String name = map == null ? plugin.getConfig().getString("default-wall-material", "BRICKS")
                : String.valueOf(map.getSettings().getOrDefault("wall-material", plugin.getConfig().getString("default-wall-material", "BRICKS")));
        return ItemBuilder.material(name, Material.BRICKS);
    }

    public Location lobbyLocation() {
        if (session == null || session.origin == null) return null;
        Location resolved = resolvePoint(session.map == null ? null : session.map.getLobbySpawn(), session.origin);
        if (resolved != null) return resolved;
        return WorldArenas.center(session.origin, arenaSize(), 4);
    }

    public Location randomSpawn() {
        if (session == null || session.origin == null) return null;
        int size = arenaSize();
        Location origin = session.origin;
        if (session.map != null && !session.map.getSpawns().isEmpty()) {
            String raw = session.map.getSpawns().get(random.nextInt(session.map.getSpawns().size()));
            Location resolved = resolvePoint(raw, origin);
            if (resolved != null) return resolved;
        }
        double fx = 4 + random.nextDouble() * Math.max(1, size - 8);
        double fz = 4 + random.nextDouble() * Math.max(1, size - 8);
        return new Location(origin.getWorld(), origin.getX() + fx, origin.getY() + 2, origin.getZ() + fz,
                random.nextFloat() * 360f - 180f, 0f);
    }

    private Location resolvePoint(String raw, Location origin) {
        if (raw == null || raw.isBlank() || origin.getWorld() == null) return null;
        try {
            String[] parts = raw.split(",");
            if (parts.length < 3) return null;
            double x = Double.parseDouble(parts[0].trim());
            double y = Double.parseDouble(parts[1].trim());
            double z = Double.parseDouble(parts[2].trim());
            float yaw = parts.length > 3 ? Float.parseFloat(parts[3].trim()) : 0f;
            float pitch = parts.length > 4 ? Float.parseFloat(parts[4].trim()) : 0f;
            boolean relative = session != null && session.map != null
                    && "true".equalsIgnoreCase(String.valueOf(session.map.getSettings().getOrDefault("spawns-relative", "false")));
            Location absolute = new Location(origin.getWorld(), x, y, z, yaw, pitch);
            Location rel = new Location(origin.getWorld(), origin.getX() + x, origin.getY() + y, origin.getZ() + z, yaw, pitch);
            if (relative) return rel;
            int size = arenaSize();
            return absolute.distanceSquared(origin) <= Math.pow(size * 4.0, 2) ? absolute : rel;
        } catch (Exception ex) { return null; }
    }

    private int arenaSize() { return Math.max(8, plugin.getConfig().getInt("arena-size", 48)); }

    public boolean insideArena(Location loc) {
        if (session == null || session.origin == null || loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().equals(session.origin.getWorld())) return false;
        int size = arenaSize();
        return loc.getX() >= session.origin.getX() && loc.getX() < session.origin.getX() + size
                && loc.getZ() >= session.origin.getZ() && loc.getZ() < session.origin.getZ() + size
                && loc.getY() >= session.origin.getY() - 1 && loc.getY() <= session.origin.getY() + 16;
    }

    public Location clampToArena(Location loc) {
        if (session == null || session.origin == null) return loc;
        int size = arenaSize();
        Location origin = session.origin;
        double x = Math.max(origin.getX() + 0.6, Math.min(origin.getX() + size - 0.6, loc.getX()));
        double z = Math.max(origin.getZ() + 0.6, Math.min(origin.getZ() + size - 0.6, loc.getZ()));
        double y = Math.max(origin.getY() + 1, loc.getY());
        return new Location(origin.getWorld(), x, y, z, loc.getYaw(), loc.getPitch());
    }

    private void equip(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getActivePotionEffects().forEach(e -> player.removePotionEffect(e.getType()));
        player.setHealth(player.getMaxHealth());
        player.setFoodLevel(20);
        player.setSaturation(20f);
        player.setGameMode(GameMode.SURVIVAL);
        player.setAllowFlight(false);
        for (String entry : plugin.getConfig().getStringList("kit.items")) {
            String[] parts = entry.split(":");
            Material material = Material.matchMaterial(parts[0].trim().toUpperCase(Locale.ROOT));
            if (material == null) continue;
            int amount = 1;
            if (parts.length > 1) { try { amount = Math.max(1, Integer.parseInt(parts[1].trim())); } catch (NumberFormatException ignored) {} }
            player.getInventory().addItem(new ItemStack(material, amount));
        }
        player.updateInventory();
    }

    // ---------- helpers ----------
    private void broadcast(String template) {
        if (session == null) return;
        for (UUID uuid : session.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.sendMessage(ChatUtil.message(template));
        }
    }

    private void broadcastActionBar(String template) {
        if (session == null) return;
        for (UUID uuid : session.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.sendActionBar(ChatUtil.parse(template));
        }
    }

    private void soundAll(Sound sound) {
        if (session == null) return;
        for (UUID uuid : session.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.playSound(p.getLocation(), sound, 0.7f, 1.2f);
        }
    }

    private void playCosmetic(Player player, String method, Object arg) {
        try {
            Class<?> clazz = Class.forName("com.coastmc.cosmetics.CosmeticService");
            Object service = Bukkit.getServicesManager().load(clazz);
            if (service == null) return;
            if (arg == null) clazz.getMethod(method, Player.class).invoke(service, player);
            else clazz.getMethod(method, Player.class, Player.class).invoke(service, player, arg);
        } catch (Throwable ignored) {}
    }

    private String stripTags(String s) { return s == null ? "" : s.replaceAll("<[^>]+>", ""); }

    private void cancelVoteTask() { if (voteTask != null) { voteTask.cancel(); voteTask = null; } }
    private void cancelCountdownTask() { if (countdownTask != null) { countdownTask.cancel(); countdownTask = null; } }
    private void cancelPlaytimeTask() { if (playtimeTask != null) { playtimeTask.cancel(); playtimeTask = null; } }
    private void cancelTasks() { cancelVoteTask(); cancelCountdownTask(); cancelPlaytimeTask(); activeVoteSession = null; activeVoteClose = null; voteOptions = List.of(); }

    public String statusLine(Player player) {
        StringBuilder sb = new StringBuilder();
        if (session == null) {
            sb.append("<gray>FFA: no session. <#C084FC>/ffa join</#C084FC> to start one (min ").append(minPlayers()).append(" players).</gray>");
            return sb.toString();
        }
        sb.append("<gray>FFA state: <#C084FC>").append(session.state.name()).append("</#C084FC>, map: ")
          .append(session.map == null ? "—" : session.map.getDisplayName())
          .append(", environment: ").append(session.environment.displayName()).append(", players: ").append(session.participants.size()).append("</gray>");
        Score mine = session.scores.get(player.getUniqueId());
        if (mine != null)
            sb.append("\n<gray>You: <#C084FC>").append(mine.kills).append(" kills</#C084FC> / ").append(mine.deaths)
              .append(" deaths, streak ").append(mine.streak).append(" (best ").append(mine.bestStreak).append(")</gray>");
        List<Map.Entry<UUID, Score>> ranked = new ArrayList<>(session.scores.entrySet());
        ranked.sort((a, b) -> Integer.compare(b.getValue().kills, a.getValue().kills));
        sb.append("\n<gray>Top this session:</gray>");
        for (int i = 0; i < Math.min(3, ranked.size()); i++) {
            Player p = Bukkit.getPlayer(ranked.get(i).getKey());
            sb.append("\n<gray> #").append(i + 1).append(" ").append(p == null ? "?" : p.getName())
              .append(" — ").append(ranked.get(i).getValue().kills).append(" kills</gray>");
        }
        return sb.toString();
    }

    public void shutdown() {
        cancelTasks();
        try { if (session != null) stopSession(); } catch (Exception ignored) {}
    }

    public void reloadFromConfig() {
        statisticsLoaded = false;
        statisticsService = null;
    }
}
