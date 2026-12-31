package com.coastmc.testing;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.matchmaking.MatchmakingService;
import com.coastmc.api.minigame.Minigame;
import com.coastmc.api.permission.PermissionService;
import com.coastmc.api.stats.StatisticsService;
import com.coastmc.api.voting.VotingService;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * Runtime self-tests executed in-game via /coasttest. Every check reports
 * PASS / FAIL / SKIP with a concrete detail line; optional-module checks SKIP
 * (not FAIL) when that module simply is not installed on this server.
 */
public final class TestRunner {
    public enum Status { PASS, FAIL, SKIP }
    public record Result(String name, Status status, String detail) {}

    private final TestingPlugin plugin;
    private final CoastCorePlugin core;

    public TestRunner(TestingPlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    public List<Result> runSync(Player sender) {
        List<Result> out = new ArrayList<>();
        check(out, "coastcore-enabled", () -> {
            require(core != null && core.isEnabled(), "CoastCore plugin not enabled");
            return "server=" + core.profiles().serverName() + ", type=" + core.profiles().serverType();
        });
        check(out, "api-storage-initialized", () -> {
            var storage = CoastAPI.storage();
            require(storage != null, "CoastAPI storage is null");
            return "root=" + storage.root();
        });
        check(out, "placeholders-player", () -> {
            require(sender != null, "run /coasttest in-game for per-player checks");
            String resolved = core.resolve("%player_name%", sender);
            require(sender.getName().equals(resolved), "resolved to '" + resolved + "'");
            String network = core.resolve("%network_online%", sender);
            Integer.parseInt(network.trim());
            return "player_name=" + resolved + ", network_online=" + network;
        });
        check(out, "profile-cached", () -> {
            require(sender != null, "no player context");
            var cached = core.profiles().cached(sender.getUniqueId());
            require(cached.isPresent(), "profile not loaded yet (join just happened?)");
            return "username=" + cached.get().getUsername();
        });
        check(out, "bridge-snapshot", () -> {
            var snapshot = core.bridgeClient().statusSnapshot();
            require(!snapshot.isEmpty(), "no proxy snapshot received yet");
            long age = core.bridgeClient().statusAgeMillis();
            require(age != Long.MAX_VALUE, "snapshot timestamp missing");
            return snapshot.size() + " servers, snapshot " + (age / 1000) + "s old";
        });
        check(out, "scoreboard-layouts", () -> {
            var names = core.scoreboards().layoutNames();
            require(names.contains("default"), "default layout missing, have " + names);
            return "layouts=" + names + ", active=" + core.scoreboards().activeLayout();
        });
        check(out, "tab-layout", () -> {
            String active = core.tab().activeLayout();
            require(active != null && !active.isBlank(), "no active tab layout");
            return "active=" + active + ", rankProvider=" + (core.tab().rankProvider() != null ? "present" : "absent");
        });
        check(out, "map-registry", () -> {
            int total = 0;
            for (String game : List.of("trialx", "ffa", "bridge", "global"))
                total += core.maps().registry().list(game).size();
            require(total > 0, "no maps registered in any gamemode");
            return "total maps=" + total;
        });
        check(out, "statistics-service", () -> {
            var service = Bukkit.getServicesManager().load(StatisticsService.class);
            require(service != null, "CoastStatistics not installed");
            return "service present";
        });
        check(out, "permission-service", () -> {
            var service = Bukkit.getServicesManager().load(PermissionService.class);
            require(service != null, "CoastPermissions not installed");
            return "service present";
        });
        check(out, "cosmetics-service", () -> {
            Class<?> clazz = Class.forName("com.coastmc.cosmetics.CosmeticService");
            Object service = Bukkit.getServicesManager().load(clazz);
            require(service != null, "CoastCosmetics not installed");
            return "service present";
        });
        check(out, "minigame-services", () -> {
            var registrations = Bukkit.getServicesManager().getRegistrations(Minigame.class);
            require(!registrations.isEmpty(), "no Minigame services registered (TrialX/FFA)");
            StringBuilder sb = new StringBuilder();
            for (var reg : registrations) sb.append(((Minigame) reg.getProvider()).id()).append(" ");
            return "games: " + sb.toString().trim();
        });
        check(out, "voting-logic", () -> {
            VotingService voting = new VotingService(() -> new Random(42));
            voting.createSession("selftest", List.of("DAY", "NIGHT"), 60);
            voting.vote("selftest", UUID.randomUUID(), "DAY", 2);
            voting.vote("selftest", UUID.randomUUID(), "NIGHT", 1);
            var result = voting.close("selftest");
            require("DAY".equals(result.winner()) && result.winningVotes() == 2, "unexpected winner " + result.winner());
            return "weighted winner=" + result.winner() + " votes=" + result.winningVotes();
        });
        check(out, "matchmaking-logic", () -> {
            MatchmakingService mm = new MatchmakingService();
            mm.registerGame("selftest", 2, 2);
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            mm.enqueue("selftest", a, 0);
            require(mm.pollReady("selftest").isEmpty(), "ticket formed below minimum");
            mm.enqueue("selftest", b, 0);
            var ticket = mm.pollReady("selftest");
            require(ticket.isPresent() && ticket.get().players().size() == 2, "no ticket at minimum");
            return "ticket with 2 players formed correctly";
        });
        return out;
    }

    /** Async YAML storage write/read/delete round-trip against the live provider. */
    public java.util.concurrent.CompletableFuture<Result> storageRoundTrip() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("marker", "coasttest-" + System.currentTimeMillis());
        data.put("value", 42);
        String section = "coasttest/selftest";
        return CoastAPI.storage().save(section, data)
                .thenCompose(v -> CoastAPI.storage().load(section))
                .thenApply(map -> {
                    boolean ok = "42".equals(String.valueOf(map.get("value"))) || Integer.valueOf(42).equals(map.get("value"))
                            || map.get("value") instanceof Number n && n.intValue() == 42;
                    if (ok && plugin.getConfig().getBoolean("storage-cleanup", true))
                        CoastAPI.storage().delete(section);
                    return ok ? new Result("storage-roundtrip", Status.PASS, "saved and reloaded section " + section)
                            : new Result("storage-roundtrip", Status.FAIL, "reloaded data mismatch: " + map);
                })
                .exceptionally(err -> new Result("storage-roundtrip", Status.FAIL, "storage error: " + err.getMessage()));
    }

    public static void printResults(CommandSender sender, List<Result> results) {
        int pass = 0, fail = 0, skip = 0;
        for (Result r : results) {
            String color = switch (r.status()) { case PASS -> "<green>[PASS]</green>"; case FAIL -> "<red>[FAIL]</red>"; case SKIP -> "<yellow>[SKIP]</yellow>"; };
            sender.sendMessage(com.coastmc.core.util.ChatUtil.message(color + " <white>" + r.name() + "</white> <gray>— " + escape(r.detail()) + "</gray>"));
            switch (r.status()) { case PASS -> pass++; case FAIL -> fail++; case SKIP -> skip++; }
        }
        sender.sendMessage(com.coastmc.core.util.ChatUtil.message(
                "<gray>Results: <green>" + pass + " passed</green>, <red>" + fail + " failed</red>, <yellow>" + skip + " skipped</yellow>.</gray>"));
    }

    private static String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    private void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private interface Check { String run() throws Exception; }

    private void check(List<Result> out, String name, Check check) {
        try {
            String detail = check.run();
            out.add(new Result(name, Status.PASS, detail));
        } catch (AssertionError err) {
            String detail = err.getMessage() == null ? "" : err.getMessage();
            boolean optional = detail.contains("not installed") || detail.contains("no proxy snapshot")
                    || detail.contains("no Minigame") || detail.contains("not loaded yet") || detail.contains("in-game");
            out.add(new Result(name, optional ? Status.SKIP : Status.FAIL, detail));
        } catch (Exception ex) {
            out.add(new Result(name, Status.FAIL, ex.getClass().getSimpleName() + ": " + ex.getMessage()));
        }
    }
}
