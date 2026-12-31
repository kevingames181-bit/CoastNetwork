# Installation

## 1. Build

Requires a JDK 21. From the project root:

```bash
./gradlew :CoastAPI:test :CoastTesting:test
./gradlew :CoastProxy:shadowJar :CoastCore:shadowJar jar
```

Output JARs are in each module's `build/libs/` (`CoastProxy-1.0.0.jar`,
`CoastCore-1.0.0.jar`, …, `CoastAPI-1.0.0.jar` is a library, not a plugin).

## 2. Proxy (Velocity)

1. Create `proxy/`, copy `CoastProxy-1.0.0.jar` to `proxy/plugins/`.
2. Copy `examples/velocity/velocity.toml` to `proxy/velocity.toml` and adjust
   server entries (names must match `servers.yml` on the proxy plugin and the
   backend `server.name` in each Paper server's CoastCore `config.yml`).
3. Start Velocity (`java -jar velocity.jar`). On first run CoastProxy creates
   `plugins/coastproxy/{config,servers,queues,maintenance}.yml` from its
   bundled defaults — edit them, then `/coast reload` on the proxy console.
4. Default groups baked into `servers.yml`: `LOBBY` (Lobby-01..03),
   `TRIALX` (TrialX-01..02), `BRIDGE` (Bridge-01..02), `FFA` (FFA-01..02).
   Add/remove entries to match your Velocity `velocity.toml`.
5. Set `player-data-mode` etc. in Velocity to forwarding mode `none` unless
   you integrate a Velocity secret you control yourself; backends accept
   connections only from the proxy by firewall/security-group rules.

## 3. Paper backends

For each backend (lobby, trial, bridge, ffa):

1. Install Paper 1.21.11, copy its `server.properties` tweaks from
   `examples/paper/` (online-mode=false behind the proxy, level-type flat for
   game servers).
2. Copy JARs to `plugins/`: **always `CoastCore` first**, then the modules
   that server should run, e.g. lobby:
   `CoastCore, CoastPlayer, CoastPermissions, CoastPunishments, CoastStaff,
   CoastChat, CoastQueue, CoastLobby, CoastMenus, CoastCosmetics,
   CoastStatistics, CoastLeaderboards, CoastNPC, CoastHolograms,
   CoastScoreboard, CoastTab, CoastBridge, CoastTesting`
   (trial server adds `CoastTrialX`, FFA server adds `CoastFFA`).
   `CoastServerManager` is optional on any backend (mirrors `servers.yml`).
3. In each backend's `plugins/CoastCore/config.yml` set `server.name` and
   `server.type` (LOBBY/TRIALX/BRIDGE/FFA) to match the proxy registry.
4. Start the server. Default configs are generated on first boot; run
   `/coasttest` in-game to verify the installation (see TESTING.md).
5. Lobby setup: `/lobbyadmin setspawn`, `/lobbyadmin setitem` for join items,
   `/npc create …`, `/hologram create …` — everything persists to YAML.

## 4. Process management

A Velocity/Paper plugin **cannot** (and CoastMC does not pretend to) start OS
processes on other machines. `CoastServerManager` start/stop/restart therefore
only work through an explicitly configured *external* manager command
(`external-manager.mode: COMMAND` + `start-command` templates in its
`config.yml`, executed directly with no shell). With `mode: NONE` the commands
explain this instead of faking success — run your panel/systemd/Docker
lifecycle outside the game.

## 5. Database readiness

No database is required. All state lives in per-section YAML files (see
CONFIGURATION.md). To move to MySQL later, implement `StorageProvider`
(CoastAPI) and swap it in `CoastAPI.initialize(...)` — gameplay modules only
talk to the interface/services.
