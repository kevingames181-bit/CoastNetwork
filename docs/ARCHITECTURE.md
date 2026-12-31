# Architecture & known limitations

## Shape

```
players ──► Velocity (CoastProxy) ──► Paper backends (CoastCore + modules)
                │  servers.yml           │
                │  queues, sessions      │  coast:main bridge (CoastCore BridgeClient)
                └──────────────◄─────────┘  transfers · queues · status · reloads
```

- **CoastProxy** owns truth for *where players are*: registry, groups
  (LOBBY/TRIALX/BRIDGE/FFA), capacity-aware load balancing, fallback servers,
  queues with priority/positions, session + rate-limit tracking, maintenance.
- **CoastCore** owns the per-backend shared runtime: UUID profiles (YAML),
  GUI/menu framework, scoreboard/tab rendering (layouts registered by
  CoastScoreboard/CoastTab), TextDisplay holograms, NPC visuals, map registry,
  and the single registration of the `coast:main` plugin-message channel.
- **Feature modules** are thin Paper plugins that register layouts, menus,
  listeners and commands into core services and Bukkit's ServicesManager.
- **CoastAPI** is the contract layer (storage, services, voting, matchmaking,
  minigame lifecycle, bridge codec) shaded into CoastCore/CoastProxy.

Threading rule: gameplay reads hit caches; all file I/O goes through the
async `StorageProvider` executor. Timers are Bukkit/Velocity scheduler tasks.

## Game servers

- **TrialX** (one match at a time on its server): local matchmaking ticket →
  map vote (GUI, weighted) → environment vote (Day/Sunset/Night applied to
  the world) → countdown → rounds with kits, elimination, spectator mode,
  first to `rounds-to-win`. Snapshots restore inventories; an
  `ArenaBlockTracker` resets player-built blocks.
- **FFA**: continuous session once min players join — same voting, then
  respawns, kill streak announcements and per-minute playtime accrual.

## Known limitations (explicit, by design or scope)

1. **No schematic import.** Arenas are built procedurally in a dedicated void
   world from map settings (floor/wall materials, spawns, obstacles toggle).
   Rich hand-built schematics are not loaded; block-tracker reset covers
   blocks changed during play, not a copy/paste of external templates.
2. **Process control is external.** `CoastServerManager` never starts OS
   processes itself; start/stop/restart require a configured external manager
   command (see INSTALLATION.md) and report honestly when unconfigured.
3. **Bridge heartbeats need a carrier player** on very new Paper versions
   (plugin messages ride on a connected player); the proxy also learns
   backends from `servers.yml` + its own health checks, so an empty server
   still appears from static config.
4. **YAML is the initial store.** Per-UUID files keep the network bootable
   with zero infrastructure; `StorageProvider` is the seam for MySQL/Redis.
5. **TrialX/FFA run one session per server** (dedicated TrialX-0x/FFA-0x
   servers). Multiple simultaneous instances per JVM are not implemented.
6. Cosmetic *accuracy* is not fabricated for melee games: TrialX records
   wins/losses/eliminations/deaths/best match time; accuracy fields exist in
   the stats model for games that measure them.

## Verification status

Compiled end-to-end (all 23 modules) and unit-tested (26 tests, see
TESTING.md) in the build environment. A live multi-server (Velocity + Paper)
smoke test was **not** run in the sandbox (2 GB RAM); INSTALLATION.md +
`/coasttest` provide the exact steps to perform it on a real host.
