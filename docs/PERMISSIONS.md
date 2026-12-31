# CoastMC Permissions

Defaults below mirror each module's `plugin.yml`. Rank/group inheritance, temporary and
server-scoped permissions are managed by CoastPermissions (`groups.yml`); wildcard nodes
(`coast.staff.*`) are supported by the permission resolver.

| Module | Permission | Default |
|---|---|---|
| CoastBridge | `coast.admin.broadcast` | `op` |
| CoastBridge | `coast.bridge.admin` | `op` |
| CoastBridge | `coast.bridge.use` | `true` |
| CoastChat | `coast.chat.bypass-cooldown` | `op` |
| CoastChat | `coast.chat.bypass-filter` | `op` |
| CoastChat | `coast.chat.global` | `true` |
| CoastChat | `coast.chat.ignore` | `true` |
| CoastChat | `coast.chat.msg` | `true` |
| CoastCore | `coast.map.admin` | `op` |
| CoastCore | `coastcore.admin` | `op` |
| CoastCosmetics | `coast.cosmetics.admin` | `op` |
| CoastCosmetics | `coast.cosmetics.trail.flame` | `false` |
| CoastCosmetics | `coast.cosmetics.trail.rainbow` | `false` |
| CoastCosmetics | `coast.cosmetics.use` | `true` |
| CoastFFA | `coast.ffa.admin` | `op` |
| CoastFFA | `coast.ffa.use` | `true` |
| CoastFFA | `coast.ffa.vote.weight` | `false` |
| CoastHolograms | `coast.holograms.admin` | `op` |
| CoastLeaderboards | `coast.leaderboard.admin` | `op` |
| CoastLeaderboards | `coast.leaderboard.use` | `true` |
| CoastLobby | `coast.lobby.admin` | `op` |
| CoastMenus | `coast.menu.admin` | `op` |
| CoastMenus | `coast.menu.open` | `true` |
| CoastNPC | `coast.npc.admin` | `op` |
| CoastPermissions | `coast.perm.admin` | `op` |
| CoastPermissions | `coast.perm.grant` | `op` |
| CoastPermissions | `coast.perm.groups` | `true` |
| CoastPermissions | `coast.perm.rank` | `true` |
| CoastPermissions | `coast.perm.revoke` | `op` |
| CoastPermissions | `coast.perm.setrank` | `op` |
| CoastPlayer | `coast.player.find` | `op` |
| CoastPlayer | `coast.player.help` | `true` |
| CoastPlayer | `coast.player.playtime` | `true` |
| CoastPlayer | `coast.player.seen` | `true` |
| CoastPlayer | `coast.player.settings` | `true` |
| CoastPlayer | `coast.player.whois` | `true` |
| CoastPunishments | `coast.punish.ban` | `op` |
| CoastPunishments | `coast.punish.banlist` | `op` |
| CoastPunishments | `coast.punish.history` | `op` |
| CoastPunishments | `coast.punish.kick` | `op` |
| CoastPunishments | `coast.punish.mute` | `op` |
| CoastPunishments | `coast.punish.punish` | `op` |
| CoastPunishments | `coast.punish.tempban` | `op` |
| CoastPunishments | `coast.punish.tempmute` | `op` |
| CoastPunishments | `coast.punish.unban` | `op` |
| CoastPunishments | `coast.punish.unmute` | `op` |
| CoastPunishments | `coast.punish.warn` | `op` |
| CoastPunishments | `coast.report.create` | `true` |
| CoastPunishments | `coast.report.view` | `op` |
| CoastQueue | `coast.queue.priority` | `false` |
| CoastQueue | `coast.queue.use` | `true` |
| CoastQueue | `coast.queue.vip` | `false` |
| CoastScoreboard | `coast.scoreboard.admin` | `op` |
| CoastScoreboard | `coast.scoreboard.use` | `true` |
| CoastServerManager | `coast.servermanager.info` | `op` |
| CoastServerManager | `coast.servermanager.list` | `op` |
| CoastServerManager | `coast.servermanager.register` | `op` |
| CoastServerManager | `coast.servermanager.restart` | `op` |
| CoastServerManager | `coast.servermanager.start` | `op` |
| CoastServerManager | `coast.servermanager.status` | `op` |
| CoastServerManager | `coast.servermanager.stop` | `op` |
| CoastServerManager | `coast.servermanager.unregister` | `op` |
| CoastStaff | `coast.staff` | `true` |
| CoastStaff | `coast.staff.alert` | `op` |
| CoastStaff | `coast.staff.clearchat` | `op` |
| CoastStaff | `coast.staff.endersee` | `op` |
| CoastStaff | `coast.staff.freeze` | `op` |
| CoastStaff | `coast.staff.invsee` | `op` |
| CoastStaff | `coast.staff.see-vanished` | `op` |
| CoastStaff | `coast.staff.staffhistory` | `op` |
| CoastStaff | `coast.staff.stafflist` | `op` |
| CoastStaff | `coast.staff.staffmode` | `op` |
| CoastStaff | `coast.staff.teleport` | `op` |
| CoastStaff | `coast.staff.tpall` | `op` |
| CoastStaff | `coast.staff.vanish` | `op` |
| CoastStaff | `coast.staffchat` | `op` |
| CoastStatistics | `coast.stats.admin` | `op` |
| CoastStatistics | `coast.stats.use` | `true` |
| CoastTab | `coast.tab.admin` | `op` |
| CoastTab | `coast.tab.use` | `true` |
| CoastTesting | `coast.testing.admin` | `op` |
| CoastTesting | `coast.testing.use` | `true` |
| CoastTrialX | `coast.trialx.admin` | `op` |
| CoastTrialX | `coast.trialx.priority` | `false` |
| CoastTrialX | `coast.trialx.use` | `true` |
| CoastTrialX | `coast.trialx.vote.weight` | `false` |

## Built-in ranks (CoastPermissions `groups.yml`)

Owner > Admin > Developer > Manager > SrModerator > Moderator > Helper > Default
(each rank inherits the permissions of the ranks below it). Edit `groups.yml` to change
prefixes, weights or membership.
