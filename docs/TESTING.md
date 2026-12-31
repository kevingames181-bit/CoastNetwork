# Testing

## Automated unit tests (JUnit 5)

Run everything:

```bash
./gradlew :CoastAPI:test :CoastTesting:test
```

| Suite | Tests | Covers |
|---|---|---|
| `CoastAPI` (6 classes) | 22 | DurationParser (units/permanent/reject), PermissionResolver (inheritance, wildcards, temp), queue & matchmaking ordering (priority, FIFO, UUID tie-break), voting (weights, ties, expiry), bridge codec + stats fields, YAML storage round-trip/backup & placeholder resolution |
| `CoastTesting` `FrameworkSmokeTest` | 4 | weighted voting close semantics, environment world-times ordering, matchmaking ticket at minimum, duration parsing |

Results are printed per-test (`PASSED` lines) and written to
`<module>/build/test-results/`. No performance benchmarks are claimed — none
were measured.

## In-game runtime self-tests (`/coasttest`)

`CoastTesting` runs 15 checks on a live server and prints PASS/FAIL/SKIP:
CoastCore enabled, API storage initialised, placeholder resolution
(`%player_name%`, `%network_online%`), profile cache, bridge snapshot age,
scoreboard/tab layouts, map registry population, optional services
(statistics/permissions/cosmetics/minigames — SKIP when not installed),
voting logic and matchmaking logic, plus an **async storage round-trip**
(write → reload → delete of `coasttest/selftest`) against the real provider.

## Multi-server smoke test (manual, on a real host)

Minimum topology: 1 Velocity + 2 Paper (lobby + one game server) — see
`examples/` for ready-to-edit configs.

1. Build JARs (INSTALLATION.md §1).
2. Start Velocity with `CoastProxy`; check the console logs a clean init and
   `/coast status` from the proxy console lists your servers.
3. Start Lobby-01 (CoastCore + lobby module set) and one game server
   (TrialX or FFA). Look for “enabled” lines; fix config typos surfaced there.
4. Join through the proxy, run `/coasttest` on each backend — expect PASS for
   core checks and SKIP only for modules you chose not to install.
5. From lobby: `/menu` (server-selector should show live counts),
   `/server <game-server>` transfer, then on the game server `/trialx join`
   with a second account (or `/ffa` with one friend) through voting → match.
6. Stop the game server and confirm `/coast servers` on the proxy marks it
   offline and fallbacks route to Lobby-01.

Docker Compose users can adapt `examples/docker-compose.yml` (illustrative —
image tags must be pinned to versions you trust before use).
