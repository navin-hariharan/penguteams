<p align="center">
  <img src="docs/images/banner.png" alt="Pengu's Teams: teams, chunk claims, maps and a web control panel in one NeoForge mod" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-62b47a?style=for-the-badge" alt="Minecraft 1.21.1">
  <img src="https://img.shields.io/badge/NeoForge-21.1-f16436?style=for-the-badge" alt="NeoForge 21.1">
  <img src="https://img.shields.io/badge/side-client%20%2B%20server-3a8fd8?style=for-the-badge" alt="Client and server">
  <a href="LICENSE.md"><img src="https://img.shields.io/badge/license-CC%20BY--NC%204.0-lightgrey?style=for-the-badge" alt="License: CC BY-NC 4.0"></a>
</p>

**Pengu's Teams** is a NeoForge mod for multiplayer servers that covers what a group needs to share a
world: **teams and parties**, **chunk claims with protection, per-player trust and force-loading**, a
**world map, minimap and waypoints**, and a **web control panel** that runs inside the server. Claims
also show up on **BlueMap** and **JourneyMap** (where you can claim from the map as well), and
**LuckPerms** can set limits per player.

<p align="center">
  <img src="docs/images/demo.gif" alt="Animated illustration: claiming chunks, force-loading, allies claiming next door and dropping a waypoint" width="720"><br>
  <sub><i>Illustration: claiming, force-loading and waypoints at a glance.</i></sub>
</p>

## Contents

- [Features](#features)
- [Installation](#installation)
- [Getting started](#getting-started)
- [Commands](#commands)
- [Trust](#trust)
- [Permissions and LuckPerms](#permissions-and-luckperms)
- [Configuration](#configuration)
- [Web panel](#web-panel)
- [BlueMap and JourneyMap](#bluemap-and-journeymap)
- [Migrating from FTB mods](#migrating-from-ftb-mods)
- [Building from source](#building-from-source)
- [Documentation](#documentation)
- [License](#license)

## Features

<table>
  <tr>
    <td width="50%"><img src="docs/images/feature-teams.png" alt="Teams and parties"></td>
    <td width="50%"><img src="docs/images/feature-claims.png" alt="Claims and protection"></td>
  </tr>
  <tr>
    <td valign="top">
      <b>Teams and parties</b><br>
      Every player has a personal team; a party shares claims, chat and allies. Owner, officer and
      member ranks, invitations, allies ("friends"), team chat with history, optional shared lives,
      team stages, and server teams that operators create for spawn or a market.
    </td>
    <td valign="top">
      <b>Claims and protection</b><br>
      Claim chunks from the map or with commands and force-load farms, optionally while everyone is
      offline. Each team decides who may edit blocks, use doors and chests, interact with entities
      or fight. Explosion, mob-griefing, fire, fluid and piston protection, per-dimension rules and
      expiry of abandoned claims.
    </td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/feature-trust.png" alt="Trust levels and trusted players"></td>
    <td width="50%"><img src="docs/images/feature-maps.png" alt="World map and minimap"></td>
  </tr>
  <tr>
    <td valign="top">
      <b>Trust</b><br>
      Let single players into your claims without making them allies, on four levels: Access,
      Container, Build and Permission. Managed with <code>/trust</code> and friends or on the web
      panel's Trust page.
    </td>
    <td valign="top">
      <b>World map and minimap</b><br>
      A full-screen map and a configurable minimap, drawn as you explore, with claims, team
      members, other players and mobs. Allies can share explored map regions with each other.
    </td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/feature-waypoints.png" alt="Waypoints"></td>
    <td width="50%"><img src="docs/images/feature-web.png" alt="Web control panel"></td>
  </tr>
  <tr>
    <td valign="top">
      <b>Waypoints</b><br>
      Place waypoints from the map, a key or a command; see them as beacons in the world and on both
      maps; share them with your party, chosen players or the whole server. Death points are added
      for you.
    </td>
    <td valign="top">
      <b>Web control panel</b><br>
      Built into the server: manage your team, allies and trust, chat with your team and claim
      chunks on a terrain map from a phone or PC. Operators get an admin area.
    </td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/feature-integrations.png" alt="BlueMap and JourneyMap"></td>
    <td width="50%"><img src="docs/images/feature-journeymap.png" alt="Illustration: Claim Mode on JourneyMap's full-screen map"></td>
  </tr>
  <tr>
    <td valign="top">
      <b>BlueMap and JourneyMap</b><br>
      Claims appear as team-coloured areas on BlueMap's 3D web map and as team regions on
      JourneyMap's full-screen map and minimap. Both integrations are optional.
    </td>
    <td valign="top">
      <b>Claim Mode for JourneyMap</b><br>
      A toolbar button on JourneyMap's full-screen map: drag to claim, right-drag to release, hold
      Shift to force-load. <i>Illustration.</i>
    </td>
  </tr>
</table>

Also included: sidebar buttons in the inventory screen (My Team, Party Lives, World Map, Manage
Claims, settings) that you can rearrange, an in-game editor for every config file, Game Stages
support, and JEI / REI / EMI compatibility (their item lists stay clear of the sidebar).

### In game

These pictures are **illustrations** (drawn mock-ups), not screenshots. They show the idea of each
screen; the in-game look differs in detail.

| | |
|---|---|
| ![Illustration of the minimap](docs/images/ingame-minimap.png)<br><sub>*Illustration:* minimap with claims, waypoints and the info lines below it.</sub> | ![Illustration of the world map](docs/images/ingame-worldmap.png)<br><sub>*Illustration:* full-screen world map with claims, players and waypoints.</sub> |
| ![Illustration of the claim manager](docs/images/ingame-claims.png)<br><sub>*Illustration:* claim manager, dragging over chunks to claim them.</sub> | ![Illustration of the team screen](docs/images/ingame-team.png)<br><sub>*Illustration:* the My Team screen with members, ranks and allies.</sub> |

## Installation

1. Install [NeoForge](https://neoforged.net/) for Minecraft **1.21.1** (21.1.90 or newer).
2. Put `penguteams-<version>.jar` into the `mods` folder of the **server and every client**. The mod
   has its own network messages and screens, so both sides need it.
3. Optional: LuckPerms, BlueMap, JourneyMap, JEI / REI / EMI and Game Stages are picked up when they
   are installed. None of them is required.

## Getting started

| Action | How |
|---|---|
| Open your team screen | the *Open My Team* key (unbound by default) or the My Team sidebar button; `/penguteams team info` prints the same in chat |
| Create a party | team screen, web panel, or `/penguteams team party create <name>` |
| Invite a friend | `/penguteams team party invite <player>`; they accept in chat, on the team screen or in the web panel |
| Open the world map | **M** |
| Claim chunks | press **C** on the map to open the claim manager, then drag with the left mouse button; right-drag releases; hold Shift to force-load |
| Claim the chunk you stand in | `/claim` (release it with `/abandonclaim`) |
| Let a friend build in your claims | `/trust <player>` while standing in one of your claims |
| Open the web panel | `/penguteams web` and click the link |

All keys are under *Controls → Pengu's Teams: Map & Claims* (world map, claim manager, waypoint
list, place waypoint here, show/hide minimap, minimap zoom) and *Pengu's Teams: Teams* (Open My
Team).

## Commands

Everything is registered under **`/penguteams`**; the claim and trust commands also have short forms
such as `/trust` and `/claim`. *Op* means permission level 2.

<p align="center">
  <img src="docs/images/commands.png" alt="Command reference card" width="100%">
</p>

### Teams: `/penguteams team …`

| Command | Who | What |
|---|---|---|
| `team info [<team>]` | everyone | show your team, or another team |
| `team list [parties\|server_teams\|players]` | everyone | list teams |
| `team msg <text>` | everyone | write in your team's chat |
| `team redirect_chat` | everyone | toggle sending your normal chat to your team |
| `team party create [<name>]` | players not in a party | create a party |
| `team party join <team>` | invited players | accept an invitation |
| `team party decline <team>` | invited players | decline an invitation |
| `team party leave` | members | leave your party |
| `team party invite <players>` | officers | invite players |
| `team party kick <players>` | officers | remove players |
| `team party allies add <player>` / `remove <player>` | officers | manage allies |
| `team party allies list` | members | list allies |
| `team party settings <key> [<value>]` | owner | show or change a team setting, e.g. `penguteams:allow_pvp false` |
| `team party transfer_ownership <player>` | owner | hand the party over |
| `team party settings_for <team> <key> [<value>]` | op¹ | change another party's setting |
| `team party transfer_ownership_for <team> <player>` | op¹ | change another party's owner |
| `team server create <name>` | op¹ | create a server team |
| `team server delete <team>` | op¹ | delete a server team |
| `team server settings <team> <key> [<value>]` | op¹ | change a server team's setting |
| `team force-add <team> <players>` | op¹ | add players to a party |
| `team force-remove <team> <players>` | op¹ | remove players from a party |
| `team force-disband <team>` | op | disband a party |
| `team teamstage <player> add <stage>` / `remove <stage>` / `list` | op¹ | manage the stages of the player's team |

¹ Also available to everyone in single player.

### Claims: `/penguteams claims …`

| Command | Short form | Who | What |
|---|---|---|---|
| `claims claim [<radius_in_blocks>]` | `/claim` | everyone | claim the chunk you stand in, or every chunk within the radius (0–512 blocks) |
| `claims unclaim [<radius_in_blocks>]` | `/abandonclaim` | everyone | release them |
| `claims load [<radius_in_blocks>]` | | everyone | force-load your team's claimed chunks |
| `claims unload [<radius_in_blocks>]` | | everyone | stop force-loading them |
| `claims unclaim_all [<team>]` | | everyone | release all of your team's claims; ops may name a team |
| `claims unload_all [<team>]` | | everyone | stop all of your team's force-loads; ops may name a team |
| `claims abandonallclaims` | `/abandonallclaims` | everyone | asks for confirmation, then `… confirm` releases all of your team's claims |
| `claims claimslist [<team>]` | `/claimslist` | everyone | claims and force-loads per dimension against your limits; ops may name a team |
| `claims info [<x> <z> [<dimension>]]` | | everyone | who owns the chunk at your position or at block x/z |
| `claims waypoint add <name> <position> [<dimension> [<color> [<gui>]]]` | | everyone | add a waypoint for yourself (`gui true` opens the editor) |
| `claims trust <player>` | `/trust` | see [Trust](#trust) | give Build trust |
| `claims containertrust <player>` | `/containertrust` | see [Trust](#trust) | give Container trust |
| `claims accesstrust <player>` | `/accesstrust` | see [Trust](#trust) | give Access trust |
| `claims permissiontrust <player>` | `/permissiontrust` | see [Trust](#trust) | give Permission trust |
| `claims untrust <player>` / `untrust all` | `/untrust` | see [Trust](#trust) | remove trust |
| `claims trustlist` | `/trustlist` | members, trusted players, ops | list the trusted players |
| `claims ignoreclaims` | `/ignoreclaims` | op | toggle ignoring claim protection (same as `admin bypass_protection`) |
| `claims admin bypass_protection` | | op | toggle ignoring claim protection |
| `claims admin extra_claim_chunks <player> get` / `set <n>` / `add <n>` | | op | per-player bonus claims |
| `claims admin extra_force_load_chunks <player> get` / `set <n>` / `add <n>` | | op | per-player bonus force-loads |
| `claims admin claim_as <team> [<radius> [<anchor> [<dimension>]]]` | | op | claim for another team (anchor: x z column) |
| `claims admin unclaim_as <team> [<radius> [<anchor> [<dimension>]]]` | | op | release for another team |
| `claims admin unclaim_everything` | | op | release every claim on the server |
| `claims admin unload_everything` | | op | stop every force-load on the server |
| `claims admin unclaim_dimension [<dimension>]` | | op | release every claim in one dimension |
| `claims admin view_loaded_chunks [<dimension>]` | | op | show the loaded chunks on your map |
| `claims admin view_loaded_chunks reset [<dimension>]` | | op | hide them again |
| `claims admin open_claim_gui_as <team>` | | op | open the claim manager as another team |

For an op, `unclaim`, `load` and `unload` (and `/abandonclaim`) also act on other teams' chunks within the
radius.

Short forms are on by default; set `short_commands: false` in `penguteams-claims.snbt` to keep only
the `/penguteams claims …` forms. A short form whose name another mod already registers is left to
that mod.

### Web panel: `/penguteams web …`

| Command | Who | What |
|---|---|---|
| `web` | everyone | get a one-time login link for the web panel |
| `web logout` | everyone | end all your web sessions |

## Trust

Trust lets single players into a team's claims without making them allies. It covers every claim of
the team in every dimension, and it only ever adds rights on top of the team's own settings. Each
level includes the ones before it:

| Level | Command | Allows |
|---|---|---|
| Access | `/accesstrust <player>` | doors, trapdoors, gates, buttons, levers, pressure plates, beds and other blocks without an inventory |
| Container | `/containertrust <player>` | also chests, furnaces and other blocks with an inventory or menu; right-clicking animals, villagers, item frames and armor stands |
| Build | `/trust <player>` | also breaking and placing blocks, editing signs, buckets, and hitting non-living entities such as item frames, paintings, armor stands and boats |
| Permission | `/permissiontrust <player>` | also managing the team's trust list, giving at most Build trust |

- The trust commands act on the team that owns the chunk you stand in, or on your own team when you
  stand outside claims. `/abandonallclaims` and `/claimslist` always use your own team.
- The team owner, its officers, players with Permission trust and ops may change trust. Only the
  owner, officers and ops can give or take away Permission trust, so a Permission-trusted player
  cannot remove another one (`/untrust all` keeps them).
- Members, trusted players and ops can see the list with `/trustlist`. Team members never need trust.
- Player names tab-complete and may be offline players the server has seen. Fake players (machines)
  never inherit trust; they follow the team's fake-player settings.
- The web panel's **Trust** page manages the same list. `/ignoreclaims` has no web counterpart: it
  only changes what your own character may do in game.

## Permissions and LuckPerms

Without a permission mod, limits come from the server config and op levels decide admin rights.
With **LuckPerms** installed, these nodes are read per player:

| Node | Type | Meaning |
|---|---|---|
| `penguteams.claims.max_claimed` | meta (number) | chunks the player may claim; replaces `claiming.max_claimed_chunks` |
| `penguteams.claims.max_force_loaded` | meta (number) | chunks the player may force-load; replaces `force_loading.max_force_loaded_chunks` |
| `penguteams.claims.chunk_load_offline` | permission | with `force_load_mode: default`, the team's force-loads stay active while this member is offline |
| `penguteams.claims.no_wilderness` | permission | `true`: the player may only build inside claims; `false`: exempt from `no_wilderness`; unset: the config decides |
| `penguteams.web.admin` | permission | admin rights in the web panel, whatever the op level |

Number values are LuckPerms *meta*:

```
/lp group vip meta set penguteams.claims.max_claimed 1000
/lp group vip meta set penguteams.claims.max_force_loaded 50
/lp group vip permission set penguteams.claims.chunk_load_offline true
```

Each player's limit is the node (or config) value plus their bonus from `claims admin extra_*`. A
party combines its members' limits according to `claiming.party_limit_mode`, capped by
`hard_team_claim_limit` / `hard_team_force_limit`; server teams have no limit. Creating parties, inviting and adding allies (in game and on
the web panel) also check the command nodes `penguteams.team.party.create`,
`penguteams.team.party.invite` and `penguteams.team.party.allies.add`, so a permission mod that
controls commands can restrict them.

## Configuration

Server configs live per world in `<world>/serverconfig/`; a copy in `config/` is the default for new
worlds and is what a modpack ships. Operators can edit the claims config in game (the server
settings button on the map, or **Ctrl + S**); every file can also be edited by hand while the server
is stopped. The web panel's admin area shows the current values. Enum values are written in lower
case (`force_load_mode: "always"`).

| File | Side | Contents |
|---|---|---|
| `penguteams-teams.snbt` | server, per world | party size and shared lives |
| `penguteams-claims.snbt` | server, per world | claim and force-load limits, protection, trust short commands, defaults for new teams |
| `penguteams-web.snbt` | server, per world | web panel address, sessions, permissions |
| `penguteams-bluemap.snbt` | server, per world | BlueMap markers |
| `config/penguteams-client.snbt` | client | sidebar |
| `config/penguteams-map-client.snbt` | client | map, minimap and waypoints |
| `config/penguteams-migration.snbt` | both | automatic data import (see [MIGRATION.md](docs/MIGRATION.md)) |

<details>
<summary><b><code>penguteams-teams.snbt</code></b></summary>

| Key | Default | Meaning |
|---|---|---|
| `limited_lives` | `0` | above 0, every party shares this many lives; a member dying with none left is removed from the party |
| `max_party_size` | `0` | most members a party may have; 0 = unlimited |

</details>

<details>
<summary><b><code>penguteams-claims.snbt</code></b></summary>

| Key | Default | Meaning |
|---|---|---|
| `disable_protection` | `false` | turn off all claim protection (claims then only force-load and show on maps) |
| `ally_mode` | `default` | `default` uses ally lists, `forced_all` treats everyone as allied, `forced_none` nobody |
| `pvp_mode` | `always` | PvP in claims: `always`, `never` or `per_team` (the team's Allow PvP setting) |
| `no_wilderness` | `false` | blocks can only be edited or used inside claims |
| `no_wilderness_dimensions` | `[]` | dimensions where `no_wilderness` always applies |
| `force_disable_minimap` | `false` | turn the minimap off for everyone |
| `long_range_tracker_interval` | `20` | ticks between far-away player updates for the map; 0 = off |
| `protect_unknown_explosions` | `true` | also block explosions without a known source (ghast fireballs) |
| `require_game_stage` | `false` | the map and minimap need the game stage `penguteams_mapping` |
| `location_mode_override` | `false` | show every player on the map, whatever their team's setting |
| `piston_protection` | `true` | pistons can't push blocks across claim borders of different teams |
| `flowing_fluid_protection` | `false` | fluids can't flow into another team's claim (costs performance) |
| `fire_spread_protection` | `false` | fire can't spread into another team's claim (costs performance) |
| `short_commands` | `true` | register `/trust`, `/claim`, `/abandonclaim` and the other short forms |
| `fake_players.fake_players` | `check` | fake players: `check` the team settings, always `deny` or always `allow` |
| `fake_players.max_prevented_log_age` | `7` | days to keep blocked fake-player attempts |
| `claiming.max_claimed_chunks` | `500` | chunks per player (LuckPerms: `penguteams.claims.max_claimed`) |
| `claiming.claim_dimension_blacklist` | `[]` | dimensions without claiming; `"somemod:*"` matches a whole mod |
| `claiming.claim_dimension_whitelist` | `[]` | if set, claiming only in these dimensions |
| `claiming.max_idle_days_before_unclaim` | `0` | release a team's claims after this many days without a login; 0 = never |
| `claiming.hard_team_claim_limit` | `0` | cap per team regardless of members; 0 = none |
| `claiming.party_limit_mode` | `largest` | party limit: `largest`, `sum`, `owner` or `average` of the members' limits |
| `force_loading.force_load_mode` | `default` | `never` (only while a member is online), `always`, or `default` (offline only with `penguteams.claims.chunk_load_offline`) |
| `force_loading.max_force_loaded_chunks` | `25` | force-loads per player (LuckPerms: `penguteams.claims.max_force_loaded`) |
| `force_loading.max_idle_days_before_unforce` | `0` | stop a team's force-loads after this many days without a login; 0 = never |
| `force_loading.hard_team_force_limit` | `0` | cap per team; 0 = none |
| `waypoint_sharing.waypoint_sharing_server` / `_party` / `_players` | `true` | allow sharing waypoints with everyone, the party, or chosen players |
| `team_prop_defaults.*` | | starting values of the team settings below for new teams: `def_block_edit`, `def_block_interact`, `def_entity_interact`, `def_entity_attack` (all `allies`), `def_claim_visibility` (`public`), `def_player_visibility` (`allies`), `def_allow_explosions`, `def_mob_griefing` (`false`), `def_pvp` (`true`), `def_fake_players` (`false`), `def_fake_player_ids` (`true`), `def_named_fake_players` (`[]`) |

</details>

<details>
<summary><b><code>penguteams-web.snbt</code></b></summary>

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `true` | run the web server |
| `bind_address` | `"0.0.0.0"` | listen address; `127.0.0.1` behind a reverse proxy |
| `port` | `8095` | TCP port |
| `public_url` | `""` | address players open, e.g. `https://panel.example.com`; empty = `http://<server-ip>:<port>` |
| `token_ttl_minutes` | `10` | how long a login link stays valid (each works once) |
| `session_hours` | `24` | how long a browser stays logged in |
| `bluemap_url` | `""` | BlueMap address for the Live map page; empty = same host, BlueMap's port |
| `allow_non_op_claim_editing` | `true` | `false` makes the claims map view-only for non-admins |
| `admin_permission_level` | `2` | op level for panel admin rights (or the `penguteams.web.admin` node) |
| `render_map_tiles` | `true` | render terrain for the claims map into `<world>/penguteams/webmap/` |

</details>

<details>
<summary><b><code>penguteams-bluemap.snbt</code></b></summary>

| Key | Default | Meaning |
|---|---|---|
| `showClaims` | `true` | draw claims on every BlueMap map |
| `claimUpdateIntervalMs` | `60000` | full marker refresh interval (changes show right away regardless) |
| `startupDelayMs` | `3000` | wait after server start before placing the first markers |
| `enableLogs` | `false` | log informational marker messages |

</details>

<details>
<summary><b>Client configs</b></summary>

`config/penguteams-client.snbt`: `sidebar.enabled` (`true`), `sidebar.position` (`top_left`) and the
button layout, which you change by right-clicking the sidebar and dragging buttons.

`config/penguteams-map-client.snbt` has four groups, all editable from the map's settings button
(**S**):

- `appearance`: map colours and shading, `chunk_grid`, `claimed_chunks_on_map`,
  `own_claimed_chunks_on_map`, `map_mode`, `biome_blend`, and `claim_mode` (rectangle or circle
  selection in the claim manager).
- `waypoints`: `in_world_waypoints`, `death_waypoints`, `death_waypoint_autoremove_distance`, fade
  and focus distances.
- `minimap`: `enabled` (off by default when JourneyMap, VoxelMap, Antique Atlas or Xaero's Minimap is
  installed), `position`, `scale`, `zoom`, `locked_north`, `square`, what is shown (waypoints, player
  heads, entities), the info lines below it and their order.
- `advanced`: debug info and memory settings for map regions.

Copy either file to `local/` to keep personal settings across modpack updates.

</details>

Each team's own settings (who may edit blocks, use blocks, interact with or hit entities, see your
claims or your location; explosions; mob griefing; PvP; fake players) are changed in the team screen,
on the web panel, or with `/penguteams team party settings`.

## Web panel

<p align="center">
  <img src="docs/images/web-dashboard.png" alt="Web panel dashboard (screenshot)" width="100%"><br>
  <sub>Screenshot: the dashboard.</sub>
</p>

1. Start the server. The panel listens on `0.0.0.0:8095`; set `bind_address`, `port` and
   `public_url` in `penguteams-web.snbt` when the server sits behind a proxy or a domain name. In
   single player and on LAN worlds a wildcard address is narrowed to `127.0.0.1`.
2. In game, run **`/penguteams web`** and click the link. Each link works once and expires after
   `token_ttl_minutes`; the session lasts `session_hours`. The link is only sent to you and never
   logged.
3. Operators (level `admin_permission_level`, or the `penguteams.web.admin` node) also see the
   **Admin** page.

| Page | What it does |
|---|---|
| Dashboard | your team, limits, invitations, quick actions |
| My team | members and ranks, invitations, team settings, leave or disband |
| Friends | the team's allies |
| Team chat | the same chat as in game |
| Claims map | claim, release, force-load and unload by dragging over server-rendered terrain; a claims summary per dimension (like `/claimslist`) with an *Abandon all claims* button |
| Trust | the [trust list](#trust): add players with a level, change levels, remove one or all |
| Live map | BlueMap, when it is installed |
| Players | everyone the server knows, with team and online status |
| Admin | all teams, server teams, per-player bonus limits, read-only configs |

Changes made in game show up live. The panel has light and dark themes, works on phones and loads
nothing from the internet, so it also works on LAN servers.

<p align="center">
  <img src="docs/images/web-claims-drag.gif" alt="Claiming chunks by dragging on the web claim map (screen recording)" width="720"><br>
  <sub>Screen recording: claiming chunks by dragging on the claims map.</sub>
</p>

| | | |
|---|---|---|
| ![My team](docs/images/web-team.png)<br><sub>My team</sub> | ![Team chat](docs/images/web-chat.png)<br><sub>Team chat</sub> | ![Claims map](docs/images/web-claims.png)<br><sub>Claims map</sub> |
| ![Trust](docs/images/web-trust.png)<br><sub>Trust</sub> | ![Friends](docs/images/web-friends.png)<br><sub>Friends</sub> | ![Admin](docs/images/web-admin.png)<br><sub>Admin</sub> |
| ![Light theme](docs/images/web-light.png)<br><sub>Light theme</sub> | ![The panel on a phone](docs/images/web-phone.png)<br><sub>Phone</sub> | |

**Security.** Put the panel behind HTTPS (a reverse proxy) if it is reachable from the internet, and
set `public_url` to the HTTPS address. Every change goes through the same checks as the in-game
commands. Set `allow_non_op_claim_editing: false` to make the claims map view-only for players.
`/penguteams web logout` ends every session of your account.

Developers can run the panel without Minecraft: `python3 tools/web_mock.py`, then open
`http://localhost:8095/auth?token=Kestrel`. The HTTP API is described in
[docs/WEB_API.md](docs/WEB_API.md).

## BlueMap and JourneyMap

**BlueMap** (server side). Every team's claims are drawn as team-coloured areas with outlines,
merged into regions and labelled with the team name, on a 3D marker set (shown) and a flat one
(hidden by default). Markers follow claim changes right away, with a full refresh every
`claimUpdateIntervalMs`, and are rebuilt when BlueMap starts or reloads. The web panel adds a
**Live map** page and an *Open in BlueMap* button on the claims map; set `bluemap_url` if BlueMap is
served from another address. A copy of what the map shows is kept in
`<world>/penguteams/bluemap/claim_data.json`.

**JourneyMap** (client side). Claims you are allowed to see are drawn as team-coloured regions on
JourneyMap's full-screen map and minimap, force-loaded chunks in a darker shade, with the team name
on hover. The overlay follows the `claimed_chunks_on_map` client option and JourneyMap's own overlay
toggle for the mod. Pengu's Teams' own minimap starts switched off when JourneyMap is installed.

<p align="center">
  <img src="docs/images/feature-journeymap.png" alt="Illustration: Claim Mode on JourneyMap's full-screen map, with the drag preview, the gesture legend and the right-click menu" width="720"><br>
  <sub><i>Illustration:</i> Claim Mode on JourneyMap's full-screen map, and the right-click menu used when it is off.</sub>
</p>

You can change claims from JourneyMap's full-screen map:

- **Claim Mode.** Turn it on with the button on the full-screen toolbar. Left click or drag claims,
  right click or drag releases, and holding Shift when you press the button force-loads or stops
  force-loading instead. The chunks you drag over are previewed (green claim, red release, orange
  force-load, grey stop) and sent when you let go; one drag covers up to 1024 chunks. While Claim
  Mode is on, the map doesn't pan with those buttons.
- **Right-click menu.** With Claim Mode off, right-click the map and open **Pengu's Teams** to claim,
  release, force-load or stop force-loading the chunk under the cursor, or to open the claim manager.

Changes apply to the dimension you are in; on a map of another dimension they are refused with a
message. The result appears as a toast.

## Migrating from FTB mods

Coming from FTB Teams, FTB Chunks and FTB Library? Pengu's Teams imports teams, parties, claims,
force-loads, team settings, server configs, the client map and waypoints automatically
the first time a world starts with it. After a migration without errors the FTB files are packed into
backup zips (`<world>/penguteams/ftb-backup-<time>.zip`, `config/penguteams-ftb-backup-<time>.zip`,
`local/penguteams/ftb-backup-<time>.zip`) and deleted; if anything fails, or an FTB mod is still
installed, they are kept. `delete_ftb_files` and `backup_before_delete` in
`config/penguteams-migration.snbt` change that, and `rerun_on_next_start` / `force_on_next_start` run
it again. A summary is written to `<world>/penguteams/migrated_from_ftb.txt`. See
**[docs/MIGRATION.md](docs/MIGRATION.md)** for the file mapping, the deletion rules and what you have to
update yourself (permission nodes, data pack tags, commands in scripts).

## Building from source

Requirements: JDK 21 and internet access (Gradle downloads NeoForge, Minecraft and the optional
integration APIs).

```
./gradlew build        # build/libs/penguteams-<version>.jar
./gradlew runClient    # development client
./gradlew runServer    # development server
```

Tools:

- `python3 tools/check.py` checks the Java sources offline (syntax and project references).
- `python3 tools/merge_resources.py` merges `lang-src/*.json` into `en_us.json` and `at-parts/*.cfg`
  into the access transformer. Edit the sources, then run it.
- `bash tools/webtest/run.sh`, `bash tools/bluemaptest/run.sh` and `bash tools/migrationtest/run.sh`
  test the web server (and, against the mock, the panel pages in headless Chromium when Playwright is
  installed), the BlueMap marker logic and the migration.
- `tools/textures/*.py` regenerate the textures; `tools/branding/*.py` regenerate the art and
  screenshots in `docs/images/` (see [docs/images/README.md](docs/images/README.md)).

## Documentation

- [Changelog](CHANGELOG.md)
- [Architecture](docs/ARCHITECTURE.md): modules, data files, networking
- [Core API](docs/CORE_API.md), [Teams API](docs/TEAMS_API.md), [Claims API](docs/CLAIMS_API.md): for addon authors
- [Web API](docs/WEB_API.md): the panel's HTTP interface
- [Migration](docs/MIGRATION.md): importing existing teams and claims
- [Marketplaces](docs/MARKETPLACES.md): Modrinth and CurseForge listing texts

## License

Pengu's Teams is licensed under **[Creative Commons Attribution-NonCommercial 4.0 International
(CC BY-NC 4.0)](LICENSE.md)**. You may share and adapt it, including in modpacks, with credit and not
for commercial purposes. The logo, artwork and textures were made for this project and fall under
the same license.
