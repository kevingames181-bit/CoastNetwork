package com.coastmc.proxy;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.storage.YamlStorageProvider;
import com.coastmc.proxy.bridge.ProxyBridgeListener;
import com.coastmc.proxy.command.CoastProxyCommand;
import com.coastmc.proxy.command.PlayerProxyCommands;
import com.coastmc.proxy.config.ProxyConfig;
import com.coastmc.proxy.listener.ConnectionListener;
import com.coastmc.proxy.queue.ProxyQueueManager;
import com.coastmc.proxy.security.BanChecker;
import com.coastmc.proxy.security.RateLimiter;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.session.SessionManager;
import com.coastmc.proxy.util.ProxyMessages;
import com.coastmc.proxy.util.YamlFiles;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import org.slf4j.Logger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * CoastMC velocity proxy: server registry, load balancing, queues, sessions,
 * login security (rate limiting + network bans), maintenance mode and the
 * backend bridge protocol. Storage is YAML in this release (see CoastAPI).
 */
@Plugin(id = "coastproxy", name = "CoastProxy", version = "1.0.0", authors = {"CoastMC"})
public final class CoastProxyPlugin {
    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDir;

    private ProxyConfig config;
    private ServerRegistry registry;
    private SessionManager sessions;
    private BanChecker banChecker;
    private RateLimiter rateLimiter;
    private ProxyQueueManager queueManager;
    private ScheduledTask queueTask;
    private ScheduledTask healthTask;
    private ScheduledTask banTask;

    private static final List<String> MODULES = List.of(
            "CoastAPI", "CoastProxy", "CoastCore", "CoastPlayer", "CoastPermissions", "CoastPunishments",
            "CoastStaff", "CoastChat", "CoastServerManager", "CoastQueue", "CoastLobby", "CoastMenus",
            "CoastCosmetics", "CoastStatistics", "CoastLeaderboards", "CoastNPC", "CoastHolograms",
            "CoastScoreboard", "CoastTab", "CoastBridge", "CoastTrialX", "CoastFFA", "CoastTesting");

    @com.google.inject.Inject
    public CoastProxyPlugin(ProxyServer proxy, Logger logger, @com.velocitypowered.api.plugin.annotation.DataDirectory Path dataDir) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataDir = dataDir;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        try {
            Files.createDirectories(dataDir);
            for (String file : List.of("config.yml", "servers.yml", "queues.yml", "maintenance.yml"))
                YamlFiles.ensureDefault(dataDir.resolve(file), "/" + file);
        } catch (Exception ex) {
            logger.error("Failed to prepare CoastProxy data files", ex);
        }

        YamlStorageProvider storage = new YamlStorageProvider(dataDir.resolve("data"));
        CoastAPI.initialize(storage);

        this.config = new ProxyConfig(dataDir);
        this.registry = new ServerRegistry(proxy, dataDir);
        this.registry.reload();
        this.sessions = new SessionManager(storage);
        this.banChecker = new BanChecker(config);
        this.rateLimiter = new RateLimiter();
        this.queueManager = new ProxyQueueManager(proxy, config, registry);

        proxy.getChannelRegistrar().register(ProxyQueueManager.CHANNEL);

        var eventManager = proxy.getEventManager();
        eventManager.register(this, new ConnectionListener(proxy, config, registry, sessions, banChecker, rateLimiter, queueManager));
        eventManager.register(this, new ProxyBridgeListener(proxy, registry, queueManager, config, logger));

        registerCommands();
        startTasks();
        java.util.concurrent.CompletableFuture.runAsync(() -> banChecker.reload());
        registry.refreshPing();

        logger.info("CoastProxy enabled: {} servers in {} groups, {} players online.",
                registry.all().size(), registry.groups(), proxy.getPlayerCount());
    }

    private void registerCommands() {
        var manager = proxy.getCommandManager();
        manager.register(manager.metaBuilder("coast").plugin(this).build(),
                new CoastProxyCommand(this, proxy, registry, sessions, queueManager));

        var holder = new PlayerProxyCommands.ProxyServerHolder(proxy, registry, config, queueManager);
        manager.register(manager.metaBuilder("hub").aliases("lobby").plugin(this).build(), PlayerProxyCommands.hub(holder));
        manager.register(manager.metaBuilder("server").plugin(this).build(), PlayerProxyCommands.server(holder));
        manager.register(manager.metaBuilder("ping").plugin(this).build(), PlayerProxyCommands.ping());
        manager.register(manager.metaBuilder("queue").plugin(this).build(), PlayerProxyCommands.queue(holder));
    }

    private void startTasks() {
        queueTask = proxy.getScheduler().buildTask(this, () -> queueManager.tick())
                .repeat(config.queueTickSeconds(), TimeUnit.SECONDS).schedule();
        healthTask = proxy.getScheduler().buildTask(this, () -> { registry.refreshPing(); rateLimiter.cleanup(); })
                .repeat(config.healthPingSeconds(), TimeUnit.SECONDS).schedule();
        banTask = proxy.getScheduler().buildTask(this, () -> java.util.concurrent.CompletableFuture.runAsync(banChecker::reload))
                .repeat(30, TimeUnit.SECONDS).schedule();
    }

    public void reloadAll(CommandSource source) {
        config.reload();
        registry.reload();
        banChecker.reload();
        source.sendMessage(ProxyMessages.success("CoastProxy configuration reloaded (" + registry.all().size() + " servers)."));
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent event) {
        if (queueTask != null) queueTask.cancel();
        if (healthTask != null) healthTask.cancel();
        if (banTask != null) banTask.cancel();
        if (sessions != null) {
            for (var s : sessions.activeSessions()) sessions.end(s.uuid());
        }
        try { CoastAPI.storage().shutdown(); } catch (Exception ignored) {}
        logger.info("CoastProxy disabled.");
    }

    public ProxyConfig config() { return config; }
    public ServerRegistry registry() { return registry; }
    public BanChecker banChecker() { return banChecker; }
    public List<String> loadedModules() { return MODULES; }
    public boolean moduleLoadedOnProxy(String module) {
        return module != null && (module.equalsIgnoreCase("CoastProxy") || module.equalsIgnoreCase("CoastAPI"));
    }

}
