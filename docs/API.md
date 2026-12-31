# Developer API

All contracts live in **CoastAPI** (shaded into the CoastCore/CoastProxy JARs,
so backend modules compile against `project(":CoastAPI")` and receive the
classes from CoastCore at runtime).

## Entry points

```java
CoastAPI.storage()       // StorageProvider (YAML impl by default)
CoastAPI.placeholders()  // SimplePlaceholderService
CoastAPI.events()        // EventBus (typed pub/sub for API events)
```

## Services (Bukkit ServicesManager on backends)

| Interface | Provided by | Notes |
|---|---|---|
| `ProfileService` | CoastCore `ProfileManager` | UUID-keyed profiles, cached; `getOrCreate`, `uuidByName`, `save` |
| `PermissionService` | CoastPermissions | group resolution incl. inheritance & wildcards |
| `RankInfoProvider` | CoastPermissions | sync prefix/suffix/sort-weight for tab/chat/scoreboard |
| `PunishmentService` | CoastPunishments | create/query/expire punishments |
| `StatisticsService` | CoastStatistics | per-gamemode stats, leaderboards, custom fields |
| `CosmeticService` | CoastCosmetics | selections + victory/kill/death effects (visual only) |
| `BridgeService` | CoastBridge | status snapshot, transfers, queues, broadcast (proxy-gated) |
| `Minigame` | CoastTrialX / CoastFFA | lifecycle contract below |

Look services up defensively — optional modules may not be installed:

```java
StatisticsService stats = Bukkit.getServicesManager().load(StatisticsService.class);
if (stats != null) stats.recordElimination(uuid, "trialx");
```

## Minigame lifecycle (`com.coastmc.api.minigame.Minigame`)

`onGameCreate → onGameStart → onRoundStart → onPlayerJoin/onPlayerLeave ·
onPlayerDeath/onPlayerEliminate → onRoundEnd → onGameEnd → onGameReset`,
all receiving a `GameContext` attribute bag. TrialX drives real rounds
(first to `rounds-to-win`); FFA is continuous (round == session start).
The shared helpers in CoastCore (`WorldArenas`, `ArenaBlockTracker`,
`PlayerStateSnapshot`, `VoteMenu`) handle arena build/reset, inventory
snapshot/restore and live GUI voting for new games.

## Voting & matchmaking frameworks

- `VotingService` — sessions for gamemode/map/environment/team/modifier votes;
  weighted ballots, live count snapshots, random tie-breaking on close.
  `EnvironmentOption` = DAY(1000) / SUNSET(12000) / NIGHT(17500); TrialX and
  FFA apply the winner with `World#setTime(...)`.
- `MatchmakingService` — per-game queues with priority + FIFO ordering and
  `MatchTicket` formation at min..max players (used by TrialX; queues on the
  network itself live on the proxy).

## Placeholders

Unified resolution via `CoastAPI.placeholders().resolve("%key%", ctx)` or
`CoastCorePlugin.resolve(template, player)`. Built-ins include
`%player_name%`, `%player_uuid%`, `%player_ping%`, `%player_rank%`,
`%player_prefix%`, `%player_playtime%`, `%server_name%`, `%server_online%`,
`%server_max%`, `%network_online%`, `%network_servers%`, `%gamemode_name%`,
`%gamemode_players%`, plus module providers: `%stats_wins%`,
`%stats_<gamemode>_wins%`, `%leaderboard_<field>_<rank>%`,
`%leaderboard_<field>_<rank>_name%` (and gamemode-prefixed forms).

## Bridge protocol (`coast:main`)

`BridgeMessageType` + `BridgeProtocol` encode/decode UTF-framed field lists.
Backend → proxy: `TRANSFER_REQUEST`, `QUEUE_JOIN/LEAVE`, `STATUS_REQUEST`,
`HEARTBEAT`, `STAFF_CHAT`, `BROADCAST/ALERT` (proxy re-checks
`coast.admin.broadcast`/`coast.staff.alert`), `KICK_REQUEST`,
`TELEPORT_REQUEST`. Proxy → backend: `STATUS_SNAPSHOT`, `QUEUE_POSITION`,
`RELOAD_MODULE`, staff-chat relay. The channel is registered **once**, by
CoastCore's `BridgeClient`; modules hook in via
`registerHandler(type, …)` / `registerReloadHandler(module, …)`.

## Storage

Implement `StorageProvider` to swap persistence (e.g. MySQL) without touching
callers: `load/loadSync/save/delete/exists/listSections` on section paths like
`players/<uuid>`. The YAML implementation is async, atomic and backup-aware.
