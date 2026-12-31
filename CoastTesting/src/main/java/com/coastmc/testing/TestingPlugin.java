package com.coastmc.testing;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * In-game runtime diagnostics. /coasttest runs synchronous checks immediately
 * and one asynchronous storage round-trip, reporting PASS/FAIL/SKIP per check.
 * This plugin is a soft-dependent observer: it stays enableable even when
 * optional modules are missing so its report can say so.
 */
public final class TestingPlugin extends JavaPlugin implements CommandExecutor {
    private CoastCorePlugin core;
    private TestRunner runner;

    @Override public void onEnable() {
        saveDefaultConfig();
        var found = Bukkit.getPluginManager().getPlugin("CoastCore");
        core = found instanceof CoastCorePlugin ccp ? ccp : null;
        runner = new TestRunner(this, core);
        for (String name : List.of("coasttest", "coasttests")) {
            var cmd = getCommand(name);
            if (cmd != null) cmd.setExecutor(this);
        }
        if (core != null) core.bridgeClient().registerReloadHandler("coasttesting", () -> reloadConfig());
        getLogger().info("CoastTesting enabled (CoastCore " + (core != null ? "present" : "MISSING") + ").");
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        sender.sendMessage(ChatUtil.message("<gray>Running CoastMC self-tests…</gray>"));
        if (core == null) {
            sender.sendMessage(ChatUtil.message("<red>[FAIL]</red> <white>coastcore-enabled</white> <gray>— CoastCore is not installed/enabled on this server.</gray>"));
            return true;
        }
        List<TestRunner.Result> results = runner.runSync(player);
        TestRunner.printResults(sender, results);
        runner.storageRoundTrip().whenComplete((result, err) -> Bukkit.getScheduler().runTask(this, () -> {
            if (result != null) TestRunner.printResults(sender, List.of(result));
        }));
        return true;
    }
}
