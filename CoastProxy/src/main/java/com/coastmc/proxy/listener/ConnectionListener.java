package com.coastmc.proxy.listener;

import com.coastmc.proxy.config.ProxyConfig;
import com.coastmc.proxy.queue.ProxyQueueManager;
import com.coastmc.proxy.security.BanChecker;
import com.coastmc.proxy.security.RateLimiter;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.session.SessionManager;
import com.coastmc.proxy.util.ProxyMessages;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.net.InetSocketAddress;
import java.util.Optional;

public final class ConnectionListener {
    private final ProxyServer proxy;
    private final ProxyConfig config;
    private final ServerRegistry registry;
    private final SessionManager sessions;
    private final BanChecker bans;
    private final RateLimiter rateLimiter;
    private final ProxyQueueManager queueManager;

    public ConnectionListener(ProxyServer proxy, ProxyConfig config, ServerRegistry registry,
                              SessionManager sessions, BanChecker bans, RateLimiter rateLimiter,
                              ProxyQueueManager queueManager) {
        this.proxy = proxy;
        this.config = config;
        this.registry = registry;
        this.sessions = sessions;
        this.bans = bans;
        this.rateLimiter = rateLimiter;
        this.queueManager = queueManager;
    }

    @Subscribe
    public void onLogin(LoginEvent event) {
        Player player = event.getPlayer();
        String ip = player.getRemoteAddress() == null ? "unknown" : player.getRemoteAddress().getHostString();
        if (!rateLimiter.allow(ip, config.loginRateLimitPerMinute())) {
            event.setResult(ResultedEvent.ComponentResult.denied(
                    Component.text("Too many login attempts. Please wait a minute and try again.", NamedTextColor.RED)));
            return;
        }
        bans.activeBan(player.getUniqueId()).ifPresent(ban -> {
            String expiry = ban.expiresAt() == null ? "Permanent" : new java.util.Date(ban.expiresAt()).toString();
            event.setResult(ResultedEvent.ComponentResult.denied(
                    Component.text("You are banned from CoastMC.\nReason: " + ban.reason() + "\nExpires: " + expiry + "\nIssued by: " + ban.issuerName(), NamedTextColor.RED)));
        });
    }

    @Subscribe
    public void onPostLogin(com.velocitypowered.api.event.connection.PostLoginEvent event) {
        Player player = event.getPlayer();
        sessions.start(player.getUniqueId(), player.getUsername());
        if (config.isMaintenanceEnabled() && !player.hasPermission(config.maintenanceBypassPermission())) {
            player.disconnect(Component.text("CoastMC is under maintenance: " + config.maintenanceReason(), NamedTextColor.RED));
        }
    }

    @Subscribe
    public void onChooseInitialServer(PlayerChooseInitialServerEvent event) {
        if (event.getInitialServer().isEmpty()) return;
        // Keep velocity.toml's initial server when it is available; otherwise fall back to least-loaded lobby.
        RegisteredServer initial = event.getInitialServer().get();
        var info = registry.info(initial.getServerInfo().getName());
        boolean usable = info.map(i -> i.isEnabled() && !i.isMaintenance()).orElse(true)
                && proxy.getServer(initial.getServerInfo().getName()).isPresent();
        if (!usable) {
            registry.chooseFallback(config.fallbackGroup()).ifPresent(event::setInitialServer);
        }
    }

    @Subscribe
    public void onServerConnected(ServerConnectedEvent event) {
        Player player = event.getPlayer();
        String serverName = event.getServer().getServerInfo().getName();
        sessions.setServer(player.getUniqueId(), serverName);
        registry.info(serverName).ifPresent(info -> {
            queueManager.queues().remove(player.getUniqueId(), info.getGroup());
            info.setCachedPlayers(event.getServer().getPlayersConnected().size());
        });
    }

    @Subscribe
    public void onServerPreConnect(ServerPreConnectEvent event) {
        Player player = event.getPlayer();
        String serverName = event.getOriginalServer().getServerInfo().getName();
        Optional<com.coastmc.api.model.ServerInfo> info = registry.info(serverName);
        if (info.isPresent()) {
            com.coastmc.api.model.ServerInfo model = info.get();
            if (!model.isEnabled() || model.isMaintenance()) {
                if (!player.hasPermission("coast.maintenance.bypass")) {
                    event.setResult(ServerPreConnectEvent.ServerResult.denied());
                    player.sendMessage(ProxyMessages.error(serverName + " is currently unavailable (maintenance)."));
                }
            }
        }
    }

    @Subscribe
    public void onKicked(KickedFromServerEvent event) {
        if (event.kickedDuringServerConnect() && event.getPlayer().getCurrentServer().isPresent()) return;
        // Backend crashed or kicked us: try the fallback lobby group automatically.
        Component text = event.getServerKickReason()
                .map(reason -> ProxyMessages.info("You were moved to a lobby: ").append(reason))
                .orElseGet(() -> ProxyMessages.info("That server went offline — moving you to a lobby."));
        registry.chooseFallback(config.fallbackGroup()).ifPresent(fallback -> {
            if (!fallback.getServerInfo().getName().equals(event.getServer().getServerInfo().getName())) {
                event.setResult(KickedFromServerEvent.RedirectPlayer.create(fallback, text));
            }
        });
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        Player player = event.getPlayer();
        queueManager.forget(player.getUniqueId());
        sessions.end(player.getUniqueId());
    }
}
