# Permissions

Pengu's Teams works without a permission mod: players can use the player commands, and operators
(permission level 2) can use the admin commands. With **LuckPerms** installed, every command word
also has its own permission node, so you can take commands away from players or give admin
commands to trusted staff without making them operators.

## How the nodes work

- Every command word has a node `penguteams.command.<path>`, where the path follows the
  `/penguteams` command. `/penguteams claims claimcolor team` is
  `penguteams.command.claims.claimcolor.team`.
- Short forms use the node of their long form. `/claimcolor` is
  `penguteams.command.claims.claimcolor`, `/trust` is `penguteams.command.claims.trust`,
  `/war` is `penguteams.command.team.party.war` and `/allychat` is `penguteams.command.team.allychat`.
- **Not set** (the default): the command works as it does without LuckPerms. Player commands are for
  everyone (still with their own rules, e.g. only officers may invite), and op commands need op level 2.
- **`false`** takes the command away, even from operators.
- **`true`** on an *op* command gives it to that player or group without making them an operator.
- A node covers the words after it. Giving `penguteams.command.claims.admin` gives every
  `/penguteams claims admin …` command. To give all but one, also set that one to `false`.
- **`penguteams.admin`** makes a player an admin inside the mod: they may edit any claim, change other
  teams' trust and colours, and see admin tools on the web panel. Set it to `false` to take this
  away from an operator.
- **`penguteams.web.admin`** gives admin rights on the web panel only.

Players see command changes in tab completion after they rejoin (or after `/lp` sends the update).

Operators can list every node and its default in game with `/penguteams permissions [filter]`,
e.g. `/penguteams permissions claims.admin`.

## Examples

```
# Moderators: the claim admin commands and the team admin commands, without op
/lp group moderator permission set penguteams.command.claims.admin true
/lp group moderator permission set penguteams.command.team.server true
/lp group moderator permission set penguteams.command.team.force_add true
/lp group moderator permission set penguteams.command.team.force_remove true

# ...but not the commands that wipe the whole world
/lp group moderator permission set penguteams.command.claims.admin.unclaim_everything false
/lp group moderator permission set penguteams.command.claims.admin.unclaim_dimension false
/lp group moderator permission set penguteams.command.claims.admin.unload_everything false

# A helper who may only change claim allowances and playtime
/lp group helper permission set penguteams.command.claims.admin true
/lp group helper permission set penguteams.command.claims.admin.bypass_protection false
/lp group helper permission set penguteams.command.claims.admin.claim_as false
/lp group helper permission set penguteams.command.claims.admin.unclaim_as false
/lp group helper permission set penguteams.command.claims.admin.transfer_claim false
/lp group helper permission set penguteams.command.claims.admin.unclaim_everything false
/lp group helper permission set penguteams.command.claims.admin.unclaim_dimension false
/lp group helper permission set penguteams.command.claims.admin.unload_everything false

# Staff who manage everything in the mod and on the web panel
/lp group staff permission set penguteams.admin true

# Nobody may declare wars or sell land
/lp group default permission set penguteams.command.team.party.war.declare false
/lp group default permission set penguteams.command.claims.claimsell false
/lp group default permission set penguteams.command.claims.claimrent false
```

## Limit nodes

These are read per player and are not command nodes:

| Node | Type | Meaning |
|---|---|---|
| `penguteams.claims.max_claimed` | meta (number) | the player's starting claim chunks |
| `penguteams.claims.max_force_loaded` | meta (number) | chunks the player may force-load |
| `penguteams.claims.chunk_load_offline` | permission | the team's force-loads stay active while this member is offline |
| `penguteams.claims.no_wilderness` | permission | `true`: may only build inside claims; `false`: exempt from `no_wilderness` |

```
/lp group vip meta set penguteams.claims.max_claimed 1000
/lp group vip meta set penguteams.claims.max_force_loaded 50
```

## Every command node

"op" means operators only unless the node is set to `true`.

### Claims (player)

| Node | Default |
|---|---|
| `penguteams.command.claims` | everyone |
| `penguteams.command.claims.abandonallclaims` | everyone |
| `penguteams.command.claims.abandonallclaims.confirm` | everyone |
| `penguteams.command.claims.abandonwholeclaim` | everyone |
| `penguteams.command.claims.abandonwholeclaim.confirm` | everyone |
| `penguteams.command.claims.accesstrust` | everyone |
| `penguteams.command.claims.accesstrust.all` | everyone |
| `penguteams.command.claims.claim` | everyone |
| `penguteams.command.claims.claimbuy` | everyone |
| `penguteams.command.claims.claimbuy.confirm` | everyone |
| `penguteams.command.claims.claimcolor` | everyone |
| `penguteams.command.claims.claimcolor.personal` | everyone |
| `penguteams.command.claims.claimcolor.team` | everyone |
| `penguteams.command.claims.claimflag` | everyone |
| `penguteams.command.claims.claimflag.explosions` | everyone |
| `penguteams.command.claims.claimflag.explosions.allow` | everyone |
| `penguteams.command.claims.claimflag.explosions.default` | everyone |
| `penguteams.command.claims.claimflag.explosions.deny` | everyone |
| `penguteams.command.claims.claimflag.messages` | everyone |
| `penguteams.command.claims.claimflag.messages.allow` | everyone |
| `penguteams.command.claims.claimflag.messages.default` | everyone |
| `penguteams.command.claims.claimflag.messages.deny` | everyone |
| `penguteams.command.claims.claimflag.mob_griefing` | everyone |
| `penguteams.command.claims.claimflag.mob_griefing.allow` | everyone |
| `penguteams.command.claims.claimflag.mob_griefing.default` | everyone |
| `penguteams.command.claims.claimflag.mob_griefing.deny` | everyone |
| `penguteams.command.claims.claiminfo` | everyone |
| `penguteams.command.claims.claimmarket` | everyone |
| `penguteams.command.claims.claimmarket.cancel` | everyone |
| `penguteams.command.claims.claimmarket.collect` | everyone |
| `penguteams.command.claims.claimmarket.confirm` | everyone |
| `penguteams.command.claims.claimmarket.deals` | everyone |
| `penguteams.command.claims.claimmarket.list` | everyone |
| `penguteams.command.claims.claimmenu` | everyone |
| `penguteams.command.claims.claimmode` | everyone |
| `penguteams.command.claims.claimmode.personal` | everyone |
| `penguteams.command.claims.claimmode.team` | everyone |
| `penguteams.command.claims.claimname` | everyone |
| `penguteams.command.claims.claimpublic` | everyone |
| `penguteams.command.claims.claimpublic.access` | everyone |
| `penguteams.command.claims.claimpublic.build` | everyone |
| `penguteams.command.claims.claimpublic.container` | everyone |
| `penguteams.command.claims.claimpublic.none` | everyone |
| `penguteams.command.claims.claimpublic.none` | everyone |
| `penguteams.command.claims.claimrent` | everyone |
| `penguteams.command.claims.claimsell` | everyone |
| `penguteams.command.claims.claimslist` | everyone |
| `penguteams.command.claims.claimunlist` | everyone |
| `penguteams.command.claims.containertrust` | everyone |
| `penguteams.command.claims.containertrust.all` | everyone |
| `penguteams.command.claims.info` | everyone |
| `penguteams.command.claims.load` | everyone |
| `penguteams.command.claims.myclaims` | everyone |
| `penguteams.command.claims.permissiontrust` | everyone |
| `penguteams.command.claims.permissiontrust.all` | everyone |
| `penguteams.command.claims.trust` | everyone |
| `penguteams.command.claims.trust.all` | everyone |
| `penguteams.command.claims.trustlist` | everyone |
| `penguteams.command.claims.unclaim` | everyone |
| `penguteams.command.claims.unclaim_all` | everyone |
| `penguteams.command.claims.unload` | everyone |
| `penguteams.command.claims.unload_all` | everyone |
| `penguteams.command.claims.untrust` | everyone |
| `penguteams.command.claims.untrust.all` | everyone |

### Claims (admin)

| Node | Default |
|---|---|
| `penguteams.command.claims.admin` | op |
| `penguteams.command.claims.admin.allowance` | op |
| `penguteams.command.claims.admin.allowance.get` | op |
| `penguteams.command.claims.admin.allowance.give` | op |
| `penguteams.command.claims.admin.allowance.set` | op |
| `penguteams.command.claims.admin.allowance.set_bonus` | op |
| `penguteams.command.claims.admin.allowance.take` | op |
| `penguteams.command.claims.admin.bypass_protection` | op |
| `penguteams.command.claims.admin.claim_as` | op |
| `penguteams.command.claims.admin.color` | op |
| `penguteams.command.claims.admin.extra_claim_chunks` | op |
| `penguteams.command.claims.admin.extra_claim_chunks.add` | op |
| `penguteams.command.claims.admin.extra_claim_chunks.get` | op |
| `penguteams.command.claims.admin.extra_claim_chunks.set` | op |
| `penguteams.command.claims.admin.extra_force_load_chunks` | op |
| `penguteams.command.claims.admin.extra_force_load_chunks.add` | op |
| `penguteams.command.claims.admin.extra_force_load_chunks.get` | op |
| `penguteams.command.claims.admin.extra_force_load_chunks.set` | op |
| `penguteams.command.claims.admin.open_claim_gui_as` | op |
| `penguteams.command.claims.admin.playtime` | op |
| `penguteams.command.claims.admin.playtime.add` | op |
| `penguteams.command.claims.admin.playtime.get` | op |
| `penguteams.command.claims.admin.playtime.set` | op |
| `penguteams.command.claims.admin.transfer_claim` | op |
| `penguteams.command.claims.admin.unclaim_as` | op |
| `penguteams.command.claims.admin.unclaim_dimension` | op |
| `penguteams.command.claims.admin.unclaim_everything` | op |
| `penguteams.command.claims.admin.unload_everything` | op |
| `penguteams.command.claims.admin.view_loaded_chunks` | op |
| `penguteams.command.claims.admin.view_loaded_chunks.reset` | op |
| `penguteams.command.claims.ignoreclaims` | op |

### Teams and parties

| Node | Default |
|---|---|
| `penguteams.command.team` | everyone |
| `penguteams.command.team.allychat` | everyone |
| `penguteams.command.team.info` | everyone |
| `penguteams.command.team.list` | everyone |
| `penguteams.command.team.list.parties` | everyone |
| `penguteams.command.team.list.players` | everyone |
| `penguteams.command.team.list.server_teams` | everyone |
| `penguteams.command.team.msg` | everyone |
| `penguteams.command.team.party` | everyone |
| `penguteams.command.team.party.alliance` | everyone |
| `penguteams.command.team.party.alliance.accept` | everyone |
| `penguteams.command.team.party.alliance.decline` | everyone |
| `penguteams.command.team.party.alliance.end` | everyone |
| `penguteams.command.team.party.alliance.list` | everyone |
| `penguteams.command.team.party.alliance.request` | everyone |
| `penguteams.command.team.party.allies` | everyone |
| `penguteams.command.team.party.allies.add` | everyone |
| `penguteams.command.team.party.allies.list` | everyone |
| `penguteams.command.team.party.allies.remove` | everyone |
| `penguteams.command.team.party.create` | everyone |
| `penguteams.command.team.party.decline` | everyone |
| `penguteams.command.team.party.invite` | everyone |
| `penguteams.command.team.party.join` | everyone |
| `penguteams.command.team.party.kick` | everyone |
| `penguteams.command.team.party.leave` | everyone |
| `penguteams.command.team.party.settings` | everyone |
| `penguteams.command.team.party.transfer_ownership` | everyone |
| `penguteams.command.team.party.war` | everyone |
| `penguteams.command.team.party.war.accept` | everyone |
| `penguteams.command.team.party.war.declare` | everyone |
| `penguteams.command.team.party.war.decline` | everyone |
| `penguteams.command.team.party.war.status` | everyone |
| `penguteams.command.team.redirect_chat` | everyone |

### Team admin

| Node | Default |
|---|---|
| `penguteams.command.team.force_add` | op |
| `penguteams.command.team.force_disband` | op |
| `penguteams.command.team.force_remove` | op |
| `penguteams.command.team.party.settings_for` | op |
| `penguteams.command.team.party.transfer_ownership_for` | op |
| `penguteams.command.team.server` | op |
| `penguteams.command.team.server.create` | op |
| `penguteams.command.team.server.delete` | op |
| `penguteams.command.team.server.endwar` | op |
| `penguteams.command.team.server.settings` | op |
| `penguteams.command.team.teamstage` | op |
| `penguteams.command.team.teamstage.add` | op |
| `penguteams.command.team.teamstage.list` | op |
| `penguteams.command.team.teamstage.remove` | op |

### Web panel and other

| Node | Default |
|---|---|
| `penguteams.command.permissions` | op |
| `penguteams.command.web` | everyone |
| `penguteams.command.web.logout` | everyone |
