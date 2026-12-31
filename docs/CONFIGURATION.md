# Configuration & storage

Every module ships a default `config.yml` (inside its JAR) that is copied to
the plugin data folder on first boot. Proxy: `plugins/coastproxy/*.yml`.
Backends: `plugins/<Module>/*.yml`, with shared state under
`plugins/CoastCore/data/` (the `YamlStorageProvider` root).

## Storage layout (YAML initial release)

```
plugins/CoastCore/data/
  players/<uuid>.yml        one file per player profile (UUID-keyed)
  names.yml                 username -> uuid index (offline lookups)
  maps.yml                  map registry per gamemode (also editable in-game via /map)
  npcs.yml                  core NPC definitions (CoastNPC keeps its own npcs.yml too)
  holograms.yml             core hologram definitions (CoastHolograms keeps its own)
plugins/CoastStatistics/data/statistics/<gamemode>/<uuid>.yml
plugins/CoastPermissions/data/...   group memberships & direct grants
plugins/CoastPunishments/data/...   punishment records (UUID-keyed)
plugins/CoastCosmetics/data/cosmetics/<uuid>.yml
plugins/CoastChat/data/...          ignores etc.
plugins/CoastServerManager/servers.yml   backend mirror of the proxy registry
```

`YamlStorageProvider` writes atomically (temp file + atomic move, previous
file retained as `.bak`), detects corrupt files and recovers from backup,
and performs all I/O on its async executor — never on the main thread.
One enormous YAML for all players is intentionally avoided.

## Notable files

| File | Purpose |
|---|---|
| proxy `config.yml` / `servers.yml` / `queues.yml` / `maintenance.yml` | Velocity registry, groups (LOBBY/TRIALX/BRIDGE/FFA), capacities, fallback order, queue rules, maintenance mode |
| CoastCore `config.yml` | `server.name`, `server.type`, bridge heartbeat, scoreboard/tab enablement |
| CoastCore `scoreboard.yml` / `tablist.yml` / `messages.yml` | Default layouts and message templates (CoastScoreboard/CoastTab register additional layouts) |
| CoastPermissions `groups.yml` | Ranks: Owner, Admin, Developer, Manager, SrModerator, Moderator, Helper, Default — inheritance chain, prefixes, weights |
| CoastMenus `config.yml` | YAML menus (`menus.<id>.items[]` with `OPEN_MENU:`/`SERVER:`/`GROUP:`/`QUEUE:`/`COMMAND:`/`MESSAGE:` actions); `server-selector` is generated live |
| CoastLobby `config.yml` | Join items (`items[]` with `slot/material/name/action`), protection toggles, void-teleport Y |
| CoastTrialX / CoastFFA `config.yml` | World name, arena size, kits (`kit.items: ["IRON_SWORD:1", …]`), vote/countdown timings, min/max players, rounds-to-win (TrialX) |
| CoastCosmetics `config.yml` | `cosmetics[]` (category, permission, effect) and `gadgets[]` (cooldown, effect) |
| CoastServerManager `config.yml` | `external-manager.mode: NONE|COMMAND` + command templates with `{server}/{group}/{host}/{port}/{path}` placeholders (no shell) |

## Maps without code changes

Maps are registry entries (`/map create|info|setspawn|setlobby|setboundary|setpreview|reload`,
persisted to `maps.yml`). Each map stores spawns as `"x,y,z,yaw,pitch"` strings,
boundary corners, a preview material and free-form `settings`
(`floor-material`, `wall-material`, `spawns-relative`, `obstacles`). TrialX/FFA
build their arena in a dedicated void world from those settings and reset it
with a block tracker; see ARCHITECTURE.md for the honest limits of this design.

## Reloading

`/coast reload` (proxy), `/coastcore reload` (backend core), per-module
`* reload` subcommands, or the bridge `RELOAD_MODULE` message from the proxy
(`/coast module reload <name>`) — handlers are registered with the core bridge
client, so one proxy command reloads matching modules on every backend.
