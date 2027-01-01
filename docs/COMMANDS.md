# CoastMC Commands

Generated from the plugin descriptors shipped in each module (Paper `plugin.yml`).
Proxy-level (Velocity) commands are listed at the end.

| Module | Command | Description | Permission | Usage |
|---|---|---|---|---|
| CoastBridge | `/bridge` | Proxy bridge diagnostics | `coast.bridge.use` | `/bridge <status|servers|refresh|broadcast <msg>|alert <msg>>` |
| CoastChat | `/chat` | Toggle chat channel | `coast.chat.global` | `/chat` |
| CoastChat | `/globalchat` | Toggle global chat | `coast.chat.global` | `/globalchat` |
| CoastChat | `/ignore` | Ignore a player | `coast.chat.ignore` | `/ignore <player>` |
| CoastChat | `/msg` | Private message | `coast.chat.msg` | `/msg <player> <message...>` |
| CoastChat | `/r` | Reply alias | `coast.chat.msg` | `/r <message...>` |
| CoastChat | `/reply` | Reply to private message | `coast.chat.msg` | `/reply <message...>` |
| CoastCore | `/coastcore` | CoastCore administration | `coastcore.admin` | `/coastcore` |
| CoastCore | `/map` | Map administration | `coast.map.admin` | `/map` |
| CoastCosmetics | `/cosmetics` | Cosmetics menu | `coast.cosmetics.use` | `/cosmetics` |
| CoastCosmetics | `/gadget` | Use a lobby gadget | `coast.cosmetics.use` | `/gadget <id>` |
| CoastFFA | `/ffa` | FFA arena | `coast.ffa.use` | `/ffa <join|leave|status|vote <option>|skipvote|stop|reload>` |
| CoastFFA | `/ffavote` | Vote in FFA | `coast.ffa.use` | `/ffavote <option>` |
| CoastHolograms | `/hologram` | Hologram administration | `coast.holograms.admin` | `/hologram <create|remove|list|reload> ...` |
| CoastLeaderboards | `/leaderboard` | Leaderboards | `coast.leaderboard.use` | `/leaderboard [field] [gamemode] | /leaderboard set <field>` |
| CoastLobby | `/lobbyadmin` | Lobby administration | `coast.lobby.admin` | `/lobbyadmin <setspawn|setitem|reload>` |
| CoastLobby | `/lobbysetspawn` | Set lobby spawn (alias) | `coast.lobby.admin` | `/lobbysetspawn` |
| CoastMenus | `/menu` | Open a CoastMC menu | `coast.menu.open` | `/menu [id]` |
| CoastNPC | `/npc` | NPC administration | `coast.npc.admin` | `/npc <create|remove|list|reload> ...` |
| CoastPermissions | `/addperm` | Grant a permission | `coast.perm.grant` | `/addperm <player> <node> [duration]` |
| CoastPermissions | `/coastperm` | Permissions administration | `coast.perm.admin` | `/coastperm <reload|groups>` |
| CoastPermissions | `/rank` | View rank information | `coast.perm.rank` | `/rank [player]` |
| CoastPermissions | `/ranks` | List permission groups | `coast.perm.groups` | `/ranks` |
| CoastPermissions | `/removeperm` | Revoke a permission | `coast.perm.revoke` | `/removeperm <player> <node>` |
| CoastPermissions | `/setrank` | Set a player's primary group | `coast.perm.setrank` | `/setrank <player> <group> [duration]` |
| CoastPlayer | `/coasthelp` | CoastMC help | `coast.player.help` | `/coasthelp` |
| CoastPlayer | `/find` | Find a player | `coast.player.find` | `/find <player>` |
| CoastPlayer | `/playtime` | Playtime | `coast.player.playtime` | `/playtime [player]` |
| CoastPlayer | `/seen` | When a player was last seen | `coast.player.seen` | `/seen <player>` |
| CoastPlayer | `/settings` | Your settings | `coast.player.settings` | `/settings` |
| CoastPlayer | `/whois` | Inspect a player profile | `coast.player.whois` | `/whois <player>` |
| CoastPunishments | `/ban` | Ban a player | `coast.punish.ban` | `/ban <player> [reason...]` |
| CoastPunishments | `/banlist` | Active bans | `coast.punish.banlist` | `/banlist` |
| CoastPunishments | `/history` | Punishment history | `coast.punish.history` | `/history <player>` |
| CoastPunishments | `/kick` | Kick a player | `coast.punish.kick` | `/kick <player> [reason...]` |
| CoastPunishments | `/mute` | Mute a player | `coast.punish.mute` | `/mute <player> [reason...]` |
| CoastPunishments | `/punish` | Punish GUI | `coast.punish.punish` | `/punish <player>` |
| CoastPunishments | `/report` | Report a player | `coast.report.create` | `/report <player> <reason...>` |
| CoastPunishments | `/reports` | View reports | `coast.report.view` | `/reports [player]` |
| CoastPunishments | `/tempban` | Temporary ban | `coast.punish.tempban` | `/tempban <player> <duration> [reason...]` |
| CoastPunishments | `/tempmute` | Temporary mute | `coast.punish.tempmute` | `/tempmute <player> <duration> [reason...]` |
| CoastPunishments | `/unban` | Unban a player | `coast.punish.unban` | `/unban <player>` |
| CoastPunishments | `/unmute` | Unmute a player | `coast.punish.unmute` | `/unmute <player>` |
| CoastPunishments | `/warn` | Warn a player | `coast.punish.warn` | `/warn <player> [reason...]` |
| CoastQueue | `/queue` | Queue controls (proxy-backed) | `coast.queue.use` | `/queue <join|leave|status|list> [group]` |
| CoastQueue | `/queuemenu` | Queue menu | `coast.queue.use` | `/queuemenu` |
| CoastScoreboard | `/scoreboard` | Sidebar scoreboard controls | `coast.scoreboard.use` | `/scoreboard [toggle|reload|list|layout <name>]` |
| CoastScoreboard | `/sidebar` | Toggle sidebar scoreboard | `coast.scoreboard.use` | `/sidebar` |
| CoastServerManager | `/servermanager` | Server management | `coast.servermanager.list` | `/servermanager <list|info|register|unregister|start|stop|restart|status|reload>` |
| CoastStaff | `/alert` | Network alert | `coast.staff.alert` | `/alert <message>` |
| CoastStaff | `/clearchat` | Clear chat | `coast.staff.clearchat` | `/clearchat` |
| CoastStaff | `/endersee` | View a player's ender chest | `coast.staff.endersee` | `/endersee <player>` |
| CoastStaff | `/freeze` | Freeze or unfreeze a player (lasts until unfrozen or banned; unfreezing also works while they are offline) | `coast.staff.freeze` | `/freeze <player>` |
| CoastStaff | `/invsee` | View a player's inventory | `coast.staff.invsee` | `/invsee <player>` |
| CoastStaff | `/staff` | Toggle staff mode / list staff | `coast.staff.staffmode` | `/staff [list]` |
| CoastStaff | `/staffchat`, `/sc` | Send a staff message, or toggle staff chat without one (`#msg` = staff chat, `!msg` = public while toggled) | `coast.staffchat` | `/staffchat [message]` |
| CoastStaff | `/staffhistory` | Staff action history | `coast.staff.staffhistory` | `/staffhistory <player>` |
| CoastStaff | `/stafflist` | List online staff | `coast.staff.stafflist` | `/stafflist` |
| CoastStaff | `/tp` | Teleport to a player | `coast.staff.teleport` | `/tp <player> [player]` |
| CoastStaff | `/tpall` | Teleport all players to you | `coast.staff.tpall` | `/tpall` |
| CoastStaff | `/tphere` | Teleport a player to you | `coast.staff.teleport` | `/tphere <player>` |
| CoastStaff | `/vanish` | Toggle vanish (another player needs `coast.staff.vanish.others`) | `coast.staff.vanish` | `/vanish [player]` |
| CoastStatistics | `/stats` | Player statistics | `coast.stats.use` | `/stats [player] [gamemode]` |
| CoastTab | `/tablist` | Tab list controls | `coast.tab.use` | `/tablist [toggle|reload|list|layout <name>]` |
| CoastTesting | `/coasttest` | Run CoastMC runtime self-tests | `coast.testing.use` | `/coasttest [run]` |
| CoastTesting | `/coasttests` | Alias for /coasttest | `coast.testing.use` | `/coasttests` |
| CoastTrialX | `/trialx` | TrialX arena duels | `coast.trialx.use` | `/trialx <join|leave|status|skipvote|forcestart|stop|reload>` |

## Velocity proxy commands (CoastProxy)

Player commands on the proxy: `/hub`, `/lobby`, `/server <name|group>`, `/queue <group> join|leave|status`, `/ping`, `/send` (staff).
Administration: `/coast help|version|reload|status|servers|maintenance on|off|broadcast <msg>|send <player> <server>|queue|module list|module info <name>|module reload <name>`.
Backend `/coastcore` (CoastCore): `help|version|reload|status|maps`.
