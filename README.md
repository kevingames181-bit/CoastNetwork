# CoastMC

A complete, original, modular Minecraft network core: a **Velocity 3.x** proxy
fronting multiple **Paper 1.21.11** backends, built with **Java 21** and Gradle
(multi-module). Discussion/branding: Royal Purple `#A855F7`, Lavender `#C084FC`,
Dark Purple `#24143A`.

> CoastMC is an original implementation. Other networks were used only as a
> functional reference; no proprietary code, assets, branding or interfaces
> from third parties are included.

## Modules

| Module | Runtime | Responsibility |
|---|---|---|
| `CoastAPI` | library | Shared contracts: storage, placeholders, profiles, permissions, punishments, statistics, matchmaking, voting, minigame API, bridge protocol, cosmetics model |
| `CoastProxy` | Velocity | Server registry/groups & load balancing, queues, sessions, login security, maintenance, network commands, backend bridge |
| `CoastCore` | Paper | Shared backend core: profiles, GUI framework, scoreboard/tab rendering, holograms, NPC visuals, maps, bridge client, placeholders |
| `CoastPlayer` | Paper | `/whois`, `/seen`, `/find`, `/playtime`, `/settings`, help |
| `CoastPermissions` | Paper | Rank groups with inheritance, temporary/server/global/wildcard permissions, caching |
| `CoastPunishments` | Paper | Ban/mute/kick/warn with expiry, offline support, evidence/reason logging, GUI history |
| `CoastStaff` | Paper | Vanish, freeze, staff mode (inventory restore), inv/endersee, teleports, staff chat, alerts |
| `CoastChat` | Paper | Private messages/replies, ignores, channels, cooldowns, anti-spam and word filter |
| `CoastServerManager` | Paper | Backend mirror of `servers.yml`, real Server-List-Ping health checks, optional external process-manager hooks |
| `CoastQueue` | Paper | Backend queue menu/commands delegating to the proxy queue |
| `CoastLobby` | Paper | Lobby spawn, join items with click actions, lobby protection |
| `CoastMenus` | Paper | YAML-defined menus incl. a live server-selector generated from proxy status |
| `CoastCosmetics` | Paper | Permission-gated particle trails, victory/kill/death/projectile effects, gadgets (visual only) |
| `CoastStatistics` | Paper | Per-gamemode persistent statistics + `/stats` GUI |
| `CoastLeaderboards` | Paper | Top-10 leaderboards from real stored data (GUI, placeholders, holograms) |
| `CoastNPC` | Paper | Central NPC registry (`npcs.yml`) with click actions |
| `CoastHolograms` | Paper | Persistent hologram registry on TextDisplays, periodic placeholder refresh |
| `CoastScoreboard` | Paper | Sidebar layouts registered into CoastCore (`/scoreboard`, `/sidebar`) |
| `CoastTab` | Paper | Tab-list header/footer layouts registered into CoastCore (`/tablist`) |
| `CoastBridge` | Paper | Diagnostics/service facade over the core-owned `coast:main` bridge |
| `CoastTrialX` | Paper | 1v1-style arena elimination duels: matchmaking, map + environment voting, rounds, kits, stats |
| `CoastFFA` | Paper | Continuous free-for-all deathmatch: voting, respawns, kill streaks, stats |
| `CoastTesting` | Paper | In-game `/coasttest` runtime self-tests (PASS/FAIL/SKIP per check) |

## Quick start

Requirements: Java 21.

```bash
./gradlew :CoastAPI:test :CoastTesting:test     # unit tests
./gradlew :CoastProxy:shadowJar :CoastCore:shadowJar jar   # build everything
```

See [`docs/INSTALLATION.md`](docs/INSTALLATION.md) for a full local network
(1 Velocity + Paper lobby/game servers) and [`docs/TESTING.md`](docs/TESTING.md)
for verification steps.

## Documentation

- [`docs/INSTALLATION.md`](docs/INSTALLATION.md) — install & local network layout
- [`docs/COMMANDS.md`](docs/COMMANDS.md) — every command (generated from descriptors)
- [`docs/PERMISSIONS.md`](docs/PERMISSIONS.md) — every permission node (generated)
- [`docs/CONFIGURATION.md`](docs/CONFIGURATION.md) — config files & storage layout
- [`docs/API.md`](docs/API.md) — developer API (services, minigame lifecycle, placeholders, bridge)
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — how the pieces fit together, known limitations
- [`docs/TESTING.md`](docs/TESTING.md) — automated tests and multi-server testing

Example server configurations live in [`examples/`](examples/).

## Storage

Initial persistence is **YAML files** behind the `StorageProvider` interface
(per-UUID player files under `plugins/CoastCore/data/players/`, async atomic
writes with `.bak` backups). The network runs with no database; a future
MySQL/Redis implementation can replace `YamlStorageProvider` without touching
gameplay modules. See `docs/CONFIGURATION.md`.

## Explicitly out of scope

Party system, friends system, network MOTD, achievements, network levels,
XP progression, daily rewards and quests are **not** part of CoastMC.
