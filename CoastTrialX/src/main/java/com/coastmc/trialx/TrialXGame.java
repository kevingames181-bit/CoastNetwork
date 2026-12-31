package com.coastmc.trialx;

import com.coastmc.api.matchmaking.MatchTicket;
import com.coastmc.api.matchmaking.MatchmakingService;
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
 * TrialX: arena elimination duels on a dedicated server (one live match).
 * Flow: matchmaking ticket -> map vote -> environment vote (Day/Sunset/Night
 * applied to the world) -> countdown -> rounds until a player reaches
 * rounds-to-win. Player inventories are snapshotted and restored; arena block
 * changes are tracked and reset; wins/losses/eliminations/deaths and the
 * winner's best (fastest) match time go to CoastStatistics when installed.
 */
public final class TrialXGame implements Minigame {
    enum State { VOTING_MAP, VOTING_ENV, COUNTDOWN, PLAYING, ROUND_BREAK, ENDED }

    static final class Match {
        final String id = UUID.randomUUID().toString().substring(0, 8);
        final GameContext context;
        final Set<UUID> participants = new LinkedHashSet<>();
        final Set<UUID> spectators = ConcurrentHashMap.newKeySet();
        final Map<UUID, Integer> roundWins = new ConcurrentHashMap<>();
        final Set<UUID> alive = ConcurrentHashMap.newKeySet();
        State state = State.VOTING_MAP;
        MapInfo map;
        EnvironmentOption environment = EnvironmentOption.DAY;
        Location origin;
        int round = 0;
        long startedAt = 0;
        Match(GameContext context) { this.context = context; }
    }

    private final TrialXPlugin plugin;
    private final CoastCorePlugin core;
    private final MatchmakingService matchmaking = new MatchmakingService();
    private final VotingService voting = new VotingService();
    private final Map<UUID, PlayerStateSnapshot> snapshots = new ConcurrentHashMap<>();
    private final ArenaBlockTracker tracker = new ArenaBlockTracker();
    private Match current;
    private BukkitTask voteTask;
    private BukkitTask countdownTask;
    private Runnable countdownDone;
    private String activeVoteSession;
    private Consumer<VotingResult> activeVoteClose;
    private StatisticsService statisticsService;
    private boolean statisticsLoaded;

    public TrialXGame(TrialXPlugin plugin, CoastCorePlugin core) {
        this.plugin = plugin; this.core = core;
        reloadBounds();
    }

    public void reloadBounds() {
        int min = Math.max(2, plugin.getConfig().getInt("min-players", 2));
        int max = Math.max(min, plugin.getConfig().getInt("max-players", 2));
        matchmaking.registerGame(id(), min, max);
    }

    @Override public String id() { return "trialx"; }
    @Override public String displayName() { return "TrialX"; }
    @Override public int minPlayers() { return matchmaking.minPlayers(id()); }
    @Override public int maxPlayers() { return matchmaking.maxPlayers(id()); }

    public Match current() { return current; }
    public boolean isInMatch(UUID uuid) { return current != null && (current.participants.contains(uuid) || current.spectators.contains(uuid)); }
    public boolean isParticipant(UUID uuid) { return current != null && current.participants.contains(uuid); }
    public boolean isSpectator(UUID uuid) { return current != null && current.spectators.contains(uuid); }
    public boolean isAliveParticipant(UUID uuid) { return current != null && current.participants.contains(uuid) && current.alive.contains(uuid); }
    public int queuePosition(UUID uuid) { return matchmaking.position(id(), uuid); }
    public int queueSize() { return matchmaking.queueSize(id()); }

    private StatisticsService statistics() {
        if (!statisticsLoaded) {
            statisticsLoaded = true;
            try { statisticsService = Bukkit.getServicesManager().load(StatisticsService.class); } catch (Throwable ignored) {}
        }
        return statisticsService;
    }

    // ---------- queueing ----------
    public String enqueue(Player player) {
        if (isInMatch(player.getUniqueId())) return "You are already in the current match.";
        int priority = player.hasPermission("coast.trialx.priority") ? plugin.getConfig().getInt("priority-boost", 5) : 0;
        matchmaking.enqueue(id(), player.getUniqueId(), priority);
        tryStartMatch();
        int pos = queuePosition(player.getUniqueId());
        return pos > 0 ? "Queued for TrialX at position " + pos + "."
                : "Match starting — good luck!";
    }

    public void tryStartMatch() {
        if (current != null) return;
        Optional<MatchTicket> ticket = matchmaking.pollReady(id());
        if (ticket.isEmpty()) return;
        GameContext context = new GameContext(id());
        context.set("players", new ArrayList<>(ticket.get().players()));
        onGameCreate(context);
    }

    public boolean forceStart() {
        if (current != null) return false;
        List<UUID> waiting = matchmaking.snapshot(id());
        waiting.removeIf(uuid -> Bukkit.getPlayer(uuid) == null);
        if (waiting.size() < 2) return false;
        int max = Math.max(2, maxPlayers());
        while (waiting.size() > max) waiting.remove(waiting.size() - 1);
        GameContext context = new GameContext(id());
        context.set("players", waiting);
        onGameCreate(context);
        return true;
    }

    public String joinAsSpectator(Player player) {
        if (current == null) return enqueue(player);
        snapshots.putIfAbsent(player.getUniqueId(), PlayerStateSnapshot.capture(player));
        current.spectators.add(player.getUniqueId());
        player.setGameMode(GameMode.SPECTATOR);
        Location spec = spectatorLocation();
        if (spec != null) player.teleport(spec);
        matchmaking.leave(id(), player.getUniqueId());
        onPlayerJoin(current.context, player.getUniqueId());
        return "Spectating the current TrialX match.";
    }

    public boolean leave(Player player) {
        UUID uuid = player.getUniqueId();
        boolean queued = matchmaking.leave(id(), uuid);
        matchmaking.removePlayer(uuid);
        if (current != null && (current.participants.contains(uuid) || current.spectators.contains(uuid))) {
            removeFromMatch(uuid, true);
            return true;
        }
        return queued;
    }

    public void handleJoin(Player player) {
        if (!plugin.getConfig().getBoolean("auto-queue-on-join", true)) return;
        if (current != null) {
            player.sendMessage(ChatUtil.message("<gray>A TrialX match is live — use <#C084FC>/trialx join</#C084FC> to spectate or queue for the next match.</gray>"));
            return;
        }
        String result = enqueue(player);
        player.sendMessage(ChatUtil.message("<gray>" + result + "</gray>"));
    }

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();
        matchmaking.removePlayer(uuid);
        snapshots.remove(uuid);
        if (current != null && (current.participants.contains(uuid) || current.spectators.contains(uuid))) {
            removeFromMatch(uuid, false);
        }
    }

    // ---------- Minigame lifecycle ----------
    @Override public void onGameCreate(GameContext context) {
        @SuppressWarnings("unchecked") List<UUID> players = (List<UUID>) context.get("players", List.class);
        if (players == null || players.isEmpty()) return;
        current = new Match(context);
        current.participants.addAll(players);
        Location origin = ensureArena(null);
        current.origin = origin;
        for (UUID uuid : players) {
            matchmaking.leave(id(), uuid);
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            snapshots.put(uuid, PlayerStateSnapshot.capture(p));
            p.getInventory().clear();
            p.setGameMode(GameMode.ADVENTURE);
            Location lobby = lobbyLocation();
            if (lobby != null) p.teleport(lobby);
            p.sendMessage(ChatUtil.message("<gray>Match found! Voting will begin shortly.</gray>"));
        }
        beginMapVoteOrEnvironment();
    }

    @Override public void onGameStart(GameContext context) {
        // Called when round 1 goes live.
    }

    @Override public void onRoundStart(GameContext context) {
        if (current == null) return;
        current.round++;
        current.alive.clear();
        current.alive.addAll(current.participants);
        int index = 0;
        for (UUID uuid : new ArrayList<>(current.participants)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) { current.alive.remove(uuid); continue; }
            equip(p);
            Location spawn = spawnPoint(index++);
            if (spawn != null) p.teleport(spawn);
        }
        current.state = State.PLAYING;
        if (current.round == 1) {
            current.startedAt = System.currentTimeMillis();
            var stats = statistics();
            if (stats != null) for (UUID uuid : current.participants) stats.recordPlayed(uuid, id());
        }
        broadcast("<gray>Round <#C084FC>" + current.round + "</#C084FC> — fight!</gray>");
        soundAll(Sound.ENTITY_PLAYER_LEVELUP);
    }

    @Override public void onPlayerJoin(GameContext context, UUID player) {
        if (current == null) return;
        context.set("spectators", current.spectators.size());
    }

    @Override public void onPlayerLeave(GameContext context, UUID player) {
        // State cleanup happens in removeFromMatch.
    }

    @Override public void onPlayerDeath(GameContext context, UUID player) {
        eliminate(player, null);
    }

    @Override public void onPlayerEliminate(GameContext context, UUID player) {
        // Paired with onPlayerDeath above.
    }

    @Override public void onRoundEnd(GameContext context) {
        // Handled by endRound below.
    }

    @Override public void onGameEnd(GameContext context) {
        // Handled by finishMatch below.
    }

    @Override public void onGameReset(GameContext context) {
        cancelTasks();
        tracker.reset();
    }

    // ---------- voting ----------
    private void beginMapVoteOrEnvironment() {
        if (current == null) return;
        List<MapInfo> maps = new ArrayList<>();
        for (MapInfo map : core.maps().registry().list(id())) if (map.isEnabled()) maps.add(map);
        int maxOptions = Math.max(2, plugin.getConfig().getInt("vote-max-options", 5));
        if (maps.size() >= 2) {
            List<MapInfo> options = maps.subList(0, Math.min(maps.size(), maxOptions));
            List<String> ids = options.stream().map(MapInfo::getName).toList();
            current.state = State.VOTING_MAP;
            String session = "trialx-map-" + current.id;
            startVote(session, "<#A855F7><bold>Vote: Map</bold>", ids,
                    mapId -> {
                        MapInfo map = core.maps().registry().get(id(), mapId).orElse(null);
                        return new VoteMenu.Option(mapId, map == null ? mapId : map.getDisplayName(),
                                map == null ? org.bukkit.Material.PAPER : ItemBuilder.material(map.getPreviewMaterial(), org.bukkit.Material.PAPER),
                                List.of("<gray>Click to vote</gray>"));
                    },
                    result -> {
                        current.map = core.maps().registry().get(id(), result.winner()).orElse(options.get(0));
                        broadcastMapChosen();
                        beginEnvironmentVote();
                    });
        } else {
            current.map = maps.isEmpty() ? null : maps.get(0);
            beginEnvironmentVote();
        }
    }

    private void broadcastMapChosen() {
        if (current != null && current.map != null)
            broadcast("<gray>Map: <#C084FC>" + current.map.getDisplayName() + "</#C084FC></gray>");
    }

    private void beginEnvironmentVote() {
        if (current == null) return;
        current.state = State.VOTING_ENV;
        String session = "trialx-env-" + current.id;
        List<String> ids = Arrays.stream(EnvironmentOption.values()).map(EnvironmentOption::name).toList();
        startVote(session, "<#A855F7><bold>Vote: Environment</bold>", ids,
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
                    current.environment = EnvironmentOption.fromString(result.winner());
                    applyEnvironment();
                    beginCountdown();
                });
    }

    private void applyEnvironment() {
        if (current == null || current.origin == null || current.origin.getWorld() == null) return;
        World world = current.origin.getWorld();
        world.setTime(current.environment.worldTime());
        world.setStorm(false);
        world.setThundering(false);
        broadcast("<gray>Environment: <#C084FC>" + current.environment.displayName() + "</#C084FC></gray>");
    }

    private void startVote(String sessionId, String title, List<String> optionIds,
                           Function<String, VoteMenu.Option> optionFactory,
                           Consumer<VotingResult> onClose) {
        int timeout = Math.max(3, plugin.getConfig().getInt("vote-seconds", 12));
        voting.createSession(sessionId, optionIds, timeout);
        activeVoteSession = sessionId;
        activeVoteClose = onClose;
        List<VoteMenu.Option> options = optionIds.stream().map(optionFactory).toList();
        for (UUID uuid : new ArrayList<>(current.participants)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) new VoteMenu(title, sessionId, options, voting, this::voteWeight, null).open(p);
        }
        broadcast("<gray><#C084FC>" + stripTags(title) + "</#C084FC> — click in the menu or use the counts below (" + timeout + "s).</gray>");
        cancelVoteTask();
        voteTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            var session = voting.session(sessionId);
            if (session == null || current == null) { closeActiveVote(); return; }
            long remaining = session.remainingSeconds(System.currentTimeMillis());
            StringBuilder sb = new StringBuilder("<gray>Votes (" + remaining + "s): ");
            for (Map.Entry<String, Integer> e : session.countsSnapshot().entrySet())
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
        cancelVoteTask();
        VotingResult result;
        try { result = voting.close(sessionId); }
        catch (IllegalArgumentException ex) { return; }
        if (callback != null && current != null) callback.accept(result);
    }

    public boolean hasActiveVote() { return activeVoteSession != null; }

    private int voteWeight(Player player) {
        return player.hasPermission("coast.trialx.vote.weight") ? Math.max(1, plugin.getConfig().getInt("vote-weight", 2)) : 1;
    }

    // ---------- countdown & rounds ----------
    private void beginCountdown() {
        if (current == null) return;
        ensureArena(current.map);
        current.state = State.COUNTDOWN;
        for (UUID uuid : current.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            p.closeInventory();
            Location lobby = lobbyLocation();
            if (lobby != null) p.teleport(lobby);
        }
        int seconds = Math.max(1, plugin.getConfig().getInt("countdown-seconds", 5));
        startCountdown(seconds, () -> onRoundStart(current.context));
    }

    private void startCountdown(int seconds, Runnable done) {
        cancelCountdownTask();
        countdownDone = done;
        final int[] remaining = {seconds};
        broadcast("<gray>Round starting in <#C084FC>" + seconds + "</#C084FC>…</gray>");
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (current == null) { cancelCountdownTask(); return; }
            if (remaining[0] <= 0) {
                cancelCountdownTask();
                Runnable cb = countdownDone;
                countdownDone = null;
                if (cb != null) cb.run();
                return;
            }
            broadcastActionBar("<gray>Starting in <#C084FC>" + remaining[0] + "</#C084FC></gray>");
            remaining[0]--;
        }, 20L, 20L);
    }

    public void eliminate(UUID victim, UUID killer) {
        if (current == null || current.state != State.PLAYING) return;
        if (!current.alive.remove(victim)) return;
        var stats = statistics();
        if (stats != null) {
            stats.recordDeath(victim, id());
            if (killer != null && !killer.equals(victim)) stats.recordElimination(killer, id());
        }
        Player victimP = Bukkit.getPlayer(victim);
        Player killerP = killer == null ? null : Bukkit.getPlayer(killer);
        if (victimP != null) broadcast("<gray><white>" + victimP.getName() + "</white> was eliminated"
                + (killerP != null ? " by <white>" + killerP.getName() + "</white>" : "") + ".</gray>");
        if (victimP != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!victimP.isOnline() || current == null) return;
                victimP.setGameMode(GameMode.SPECTATOR);
                victimP.getInventory().clear();
                Location spec = spectatorLocation();
                if (spec != null) victimP.teleport(spec);
            }, 20L);
        }
        if (killerP != null) playCosmetic(killerP, "playKill", victimP);
        if (current.alive.size() <= 1) {
            UUID winner = current.alive.isEmpty() ? null : current.alive.iterator().next();
            endRound(winner);
        }
    }

    private void endRound(UUID winner) {
        if (current == null) return;
        current.state = State.ROUND_BREAK;
        int winsNeeded = Math.max(1, plugin.getConfig().getInt("rounds-to-win", 3));
        if (winner != null) {
            int wins = current.roundWins.merge(winner, 1, Integer::sum);
            Player wp = Bukkit.getPlayer(winner);
            if (wp != null) {
                broadcast("<gray>Round to <white>" + wp.getName() + "</white> (<#C084FC>" + wins + "/" + winsNeeded + "</#C084FC>).</gray>");
                playCosmetic(wp, "playVictory", null);
            }
            if (wins >= winsNeeded) { finishMatch(winner); return; }
        } else {
            broadcast("<gray>Round drawn — no players remain.</gray>");
        }
        if (current.participants.size() < 2) {
            UUID remaining = current.participants.isEmpty() ? winner : current.participants.iterator().next();
            finishMatch(remaining);
            return;
        }
        int breakSeconds = Math.max(1, plugin.getConfig().getInt("round-break-seconds", 3));
        startCountdown(breakSeconds, () -> { if (current != null) onRoundStart(current.context); });
    }

    private void finishMatch(UUID winner) {
        if (current == null) return;
        Match match = current;
        match.state = State.ENDED;
        var stats = statistics();
        long duration = match.startedAt > 0 ? System.currentTimeMillis() - match.startedAt : 0;
        for (UUID uuid : match.participants) {
            if (stats != null) {
                if (uuid.equals(winner)) {
                    stats.recordWin(uuid, id());
                    if (duration > 0) stats.recordBestTime(uuid, id(), duration);
                } else stats.recordLoss(uuid, id());
            }
        }
        Player winnerP = winner == null ? null : Bukkit.getPlayer(winner);
        broadcast("<gray>Match winner: <#C084FC><bold>" + (winnerP == null ? "draw" : winnerP.getName()) + "</bold></#C084FC></gray>");
        soundAll(Sound.ENTITY_PLAYER_LEVELUP);
        if (winnerP != null) playCosmetic(winnerP, "playVictory", null);
        onGameEnd(match.context);
        onGameReset(match.context);
        List<UUID> everyone = new ArrayList<>(match.participants);
        everyone.addAll(match.spectators);
        current = null;
        for (UUID uuid : everyone) {
            Player p = Bukkit.getPlayer(uuid);
            PlayerStateSnapshot snap = snapshots.remove(uuid);
            if (p != null && snap != null) snap.restore(p);
            else if (p != null) { p.getInventory().clear(); p.setGameMode(GameMode.SURVIVAL); }
        }
        tryStartMatch();
    }

    private void removeFromMatch(UUID uuid, boolean restore) {
        if (current == null) return;
        boolean wasAliveParticipant = current.alive.contains(uuid);
        boolean wasParticipant = current.participants.contains(uuid);
        current.participants.remove(uuid);
        current.spectators.remove(uuid);
        current.alive.remove(uuid);
        onPlayerLeave(current.context, uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (restore && p != null) {
            PlayerStateSnapshot snap = snapshots.remove(uuid);
            if (snap != null) snap.restore(p);
            else { p.getInventory().clear(); p.setGameMode(GameMode.SURVIVAL); }
        } else snapshots.remove(uuid);
        if (current.state == State.PLAYING && wasAliveParticipant && wasParticipant) {
            if (current.alive.size() == 1 && current.participants.size() >= 1) {
                endRound(current.alive.iterator().next());
                return;
            }
            if (current.alive.isEmpty()) endRound(null);
        }
        if (current.participants.isEmpty() && current.state != State.ENDED) {
            Match match = current;
            current = null;
            onGameReset(match.context);
            tryStartMatch();
        }
    }

    public void stopMatch() {
        if (current == null) return;
        broadcast("<gray>Match stopped by an administrator.</gray>");
        finishMatch(null);
    }

    // ---------- arena ----------
    private Location ensureArena(MapInfo map) {
        int size = Math.max(8, plugin.getConfig().getInt("arena-size", 32));
        int floorY = plugin.getConfig().getInt("floor-y", 64);
        World world = WorldArenas.ensureWorld(plugin.getConfig().getString("world-name", "coast_trialx"));
        Location origin = WorldArenas.arenaOrigin(world, 0, size, floorY);
        captureRegion(origin, size);
        Material floor = map == null ? floorMaterial(null) : floorMaterial(map);
        Material wall = wallMaterial(map);
        WorldArenas.buildFloor(origin, size, floor);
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
            for (int[] pillar : pillars) {
                for (int y = 1; y <= 3; y++) setTracked(origin, pillar[0], y, pillar[1], wall);
            }
        }
        applyEnvironmentQuiet(world, current == null ? EnvironmentOption.DAY : current.environment);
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
        if (current == null || current.origin == null) return null;
        Location resolved = resolvePoint(current.map == null ? null : current.map.getLobbySpawn(), current.origin);
        if (resolved != null) return resolved;
        int size = arenaSize();
        return WorldArenas.center(current.origin, size, 3);
    }

    public Location spectatorLocation() {
        if (current == null || current.origin == null) return null;
        return lobbyLocation();
    }

    public Location spawnPoint(int index) {
        if (current == null || current.origin == null) return null;
        int size = arenaSize();
        Location origin = current.origin;
        String raw = null;
        if (current.map != null && !current.map.getSpawns().isEmpty())
            raw = current.map.getSpawns().get(Math.floorMod(index, current.map.getSpawns().size()));
        Location resolved = resolvePoint(raw, origin);
        if (resolved != null) {
            faceCentre(resolved, origin, size);
            return resolved;
        }
        double fx = index % 2 == 0 ? size * 0.22 : size * 0.78;
        Location loc = new Location(origin.getWorld(), origin.getX() + fx, origin.getY() + 2, origin.getZ() + size / 2.0);
        faceCentre(loc, origin, size);
        return loc;
    }

    private void faceCentre(Location loc, Location origin, int size) {
        double dx = (origin.getX() + size / 2.0) - loc.getX();
        double dz = (origin.getZ() + size / 2.0) - loc.getZ();
        loc.setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
        loc.setPitch(0f);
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
            boolean relative = current != null && current.map != null
                    && "true".equalsIgnoreCase(String.valueOf(current.map.getSettings().getOrDefault("spawns-relative", "false")));
            Location absolute = new Location(origin.getWorld(), x, y, z, yaw, pitch);
            Location rel = new Location(origin.getWorld(), origin.getX() + x, origin.getY() + y, origin.getZ() + z, yaw, pitch);
            if (relative) return rel;
            int size = arenaSize();
            return absolute.distanceSquared(origin) <= Math.pow(size * 4.0, 2) ? absolute : rel;
        } catch (Exception ex) {
            return null;
        }
    }

    private int arenaSize() { return Math.max(8, plugin.getConfig().getInt("arena-size", 32)); }

    public boolean insideArena(Location loc) {
        if (current == null || current.origin == null || loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().equals(current.origin.getWorld())) return false;
        int size = arenaSize();
        return loc.getX() >= current.origin.getX() && loc.getX() < current.origin.getX() + size
                && loc.getZ() >= current.origin.getZ() && loc.getZ() < current.origin.getZ() + size
                && loc.getY() >= current.origin.getY() - 1 && loc.getY() <= current.origin.getY() + 16;
    }

    public Location clampToArena(Location loc) {
        if (current == null || current.origin == null) return loc;
        int size = arenaSize();
        Location origin = current.origin;
        double x = Math.max(origin.getX() + 0.6, Math.min(origin.getX() + size - 0.6, loc.getX()));
        double z = Math.max(origin.getZ() + 0.6, Math.min(origin.getZ() + size - 0.6, loc.getZ()));
        double y = Math.max(origin.getY() + 1, loc.getY());
        return new Location(origin.getWorld(), x, y, z, loc.getYaw(), loc.getPitch());
    }

    private void equip(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[isArmorSize() ? 4 : 0]);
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

    private boolean isArmorSize() { return true; }

    // ---------- helpers ----------
    private void broadcast(String template) {
        if (current == null) return;
        Set<UUID> all = new LinkedHashSet<>(current.participants);
        all.addAll(current.spectators);
        for (UUID uuid : all) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.sendMessage(ChatUtil.message(template));
        }
    }

    private void broadcastActionBar(String template) {
        if (current == null) return;
        for (UUID uuid : current.participants) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.sendActionBar(ChatUtil.parse(template));
        }
    }

    private void soundAll(Sound sound) {
        if (current == null) return;
        for (UUID uuid : current.participants) {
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
    private void cancelTasks() { cancelVoteTask(); cancelCountdownTask(); activeVoteSession = null; activeVoteClose = null; }

    public String statusLine(Player player) {
        StringBuilder sb = new StringBuilder();
        sb.append("<gray>TrialX queue: ").append(queueSize()).append(" waiting");
        int pos = queuePosition(player.getUniqueId());
        if (pos > 0) sb.append(", you are #").append(pos);
        sb.append("</gray>");
        if (current != null) {
            sb.append("\n<gray>Match state: <#C084FC>").append(current.state.name()).append("</#C084FC> round ")
              .append(Math.max(1, current.round)).append(", map: ")
              .append(current.map == null ? "—" : current.map.getDisplayName())
              .append(", environment: ").append(current.environment.displayName()).append("</gray>");
            for (UUID uuid : current.participants) {
                Player p = Bukkit.getPlayer(uuid);
                sb.append("\n<gray> ").append(p == null ? uuid.toString().substring(0, 8) : p.getName())
                  .append(" — wins ").append(current.roundWins.getOrDefault(uuid, 0))
                  .append(current.alive.contains(uuid) ? " <green>(alive)</green>" : " <dark_gray>(out)</dark_gray></gray>");
            }
        }
        return sb.toString();
    }

    public void shutdown() {
        cancelTasks();
        try { if (current != null) finishMatch(null); } catch (Exception ignored) {}
    }

    public void reloadFromConfig() {
        reloadBounds();
        statisticsLoaded = false;
        statisticsService = null;
    }
}
