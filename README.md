<p align="center">
  <img src="docs/images/banner.png" alt="Pengu's Teams: teams, chunk claims, maps and a web control panel in one NeoForge mod" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-2.0.0-2f9e6e?style=for-the-badge" alt="Version">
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
- [Claim colours](#claim-colours)
- [Named claims](#named-claims)
- [Party wars](#party-wars)
- [Claim market](#claim-market)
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
      offline. Each team decides who may edit blocks, use doors and chests, interact with entities.
      PvP is never blocked: the mod protects against griefing and mobs only. Explosion, mob-griefing, fire, fluid and piston protection, per-dimension rules and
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
such as `/trust` and `/claim`. *Op* means permission level 2. Every command word has a permission
node for LuckPerms, so each command can be given or taken away; see [Permissions](docs/PERMISSIONS.md).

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
| `team party alliance request <party>` | officers | ask another party to become allies (accepts at once if they already asked you) |
| `team party alliance accept <party>` / `decline <party>` | officers | answer an alliance request (decline also withdraws your own request) |
| `team party alliance end <party>` | officers | end an alliance |
| `team party alliance list` | members | allied parties and pending requests |
| `/allychat <message>` | members | message everyone online in your party and its allied parties |
| `team party war` (short form `/war`) | members | your party's war and open declarations |
| `team party war declare <party> <minutes>` | officers | declare war (the other party's officers must accept) |
| `team party war accept <party>` / `decline <party>` | officers | answer a war declaration |
| `team server endwar <party>` | op | end a party's war |
| `team party settings <key> [<value>]` | owner | show or change a team setting, e.g. `penguteams:allow_explosions false` |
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
| `claims claimname [<name>]` | `/claimname` | owner, officers, ops | name the claim you stand in (no name clears it) |
| `claims claiminfo` | `/claiminfo` | everyone | name, owner, size, settings and trust of the claim you stand in |
| `claims myclaims [<team>]` | `/myclaims` | everyone | your personal and team claims with ids and positions, and your allowance; ops may name a team |
| `claims claimmode [personal\|team]` | `/claimmode` | party members | whether new claims (commands, map, JourneyMap, web) are personal or for the party |
| `claims claimcolor` | `/claimcolor` | everyone | show the colour of your personal and party claims on the maps |
| `claims claimcolor personal <colour>` | `/claimcolor` | everyone | colour of your personal claims on every map: a name (`red`, `light_blue`…), `#RRGGBB` or `random` |
| `claims claimcolor team <colour>` | `/claimcolor` | owner, officers, ops | colour of your party's claims on every map |
| `claims claimcolor claim <colour>` / `claim reset` | `/claimcolor` | owner, officers, ops | own colour for only the claim you stand in, or back to the owner's colour |
| `claims claimsell <price> [<item>]` / `claimrent …` / `claimunlist` | `/claimsell` … | owner, officers | put the claim you stand in on the market (see [Claim market](#claim-market)) |
| `claims claimbuy` | `/claimbuy` | everyone | buy or rent the claim you stand in |
| `claims claimmarket [list\|collect\|deals\|confirm <deal>\|cancel <deal>]` | `/claimmarket` | everyone | the market screen, or its chat forms |
| `claims claimmenu` | `/claimmenu` | everyone | opens the claim settings screen for the claim you stand in (needs the mod on the client) |
| `claims claimflag <explosions\|mob_griefing\|messages> <allow\|deny\|default>` | `/claimflag` | owner, officers, ops | override a team setting in the claim you stand in |
| `claims claimpublic <none\|access\|container\|build>` | `/claimpublic` | owner, officers, ops | give everyone that trust in the claim you stand in |
| `claims abandonwholeclaim` | `/abandonwholeclaim` | owner, officers, ops | asks for confirmation, then releases every chunk of the claim you stand in |
| `claims ignoreclaims` | `/ignoreclaims` | op | toggle ignoring claim protection (same as `admin bypass_protection`) |
| `claims admin bypass_protection` | | op | toggle ignoring claim protection |
| `claims admin allowance <player> [get]` | | op | a player's claim allowance: starting chunks, playtime chunks, bonus, use |
| `claims admin allowance <player> give <n>` / `take <n>` | | op | add or remove bonus claim chunks (works for offline players) |
| `claims admin allowance <player> set <n>` / `set_bonus <n>` | | op | set the total allowance (by changing the bonus) or the bonus itself |
| `claims admin playtime <player> [get]` / `set <hours>` / `add <hours>` | | op | a player's counted active playtime |
| `claims admin color <team> <colour>` | | op | change any team's or player's claim colour |
| `claims admin transfer_claim <team>` | | op | move the claim you stand in, with its name and trust, to another team or player |
| `claims admin extra_claim_chunks <player> get` / `set <n>` / `add <n>` | | op | per-player bonus claims (same bonus as `allowance`) |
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

### Other

| Command | Who | What |
|---|---|---|
| `permissions [<filter>]` | op | list every command permission node and its default |

## Claim colours

Claims are drawn in their owner's colour on every map: the in-game map, JourneyMap, BlueMap and the web panel.
Each player has a colour for their personal claims and each party has one for its claims. A single claim can also
get its own colour; claims without one use their owner's.

- In game: `/claimcolor personal <colour>` and `/claimcolor team <colour>` (owner and officers). A colour is a dye
  name (`red`, `light_blue`, `lime`…), a code like `#3080FF`, or `random`. The **Colour** button in the claim
  settings screen (`/claimmenu`) opens a colour picker, for this claim only or for all your claims.
  `/claimcolor claim <colour>` colours only the claim you stand in (owner, officers, ops); `/claimcolor claim reset` undoes it.
- On the web panel: **My claims › Colour on the maps**, or the team colour in the party's settings. One claim:
  **Manage** on that claim › **Colour on the maps**.
- Operators can change anyone's colour with `/penguteams claims admin color <team> <colour>`.

## Named claims

Chunks of one owner that touch side by side, in the same dimension, form one **claim**, as in
GriefPrevention. A chunk claimed next to a claim joins it; a chunk that links two claims merges them,
and the older claim's name, trust and settings win. When releasing a chunk splits a claim, the
biggest piece keeps the name and id; the other pieces get the same trust and settings and the name
with " (2)", " (3)" added. Claims made before this version are grouped this way on the first start.

- `/claimname <name>` names the claim you stand in (up to 48 characters). The name shows on the action
  bar when someone walks in, in `/claiminfo` and `/myclaims`, and on BlueMap.
- `/claimflag explosions|mob_griefing|messages allow|deny|default` overrides the team's setting in that claim only.
- `/claimpublic access|container|build|none` gives everyone that level of trust in that claim (for
  shops, farms or a public portal room).
- Renaming, settings and abandoning a whole claim are for the owner (the player, for personal claims),
  the party's officers and ops. Trust in one claim can also be managed by players with Permission trust there.

### Personal claims

Party members can keep claims of their own next to the party's. `/claimmode personal` sends new
claims (from commands, the claim map, JourneyMap and the web panel) to you personally;
`/claimmode team` sends them to the party again. Releasing and force-loading work on your own
personal chunks in either mode. Personal claims stay yours when you join or leave a party, and
other party members need trust to use them. (Set `personal_claims.move_claims_to_party_on_join: true`
for the old behaviour where claims move into the party.)

### Claim allowance and playtime

Everyone starts with `playtime_claims.starting_chunks` (9) and earns `chunks_per_hour` (2) more per
hour of active play, up to `max_chunks` (200). Time a player spends without moving or looking
around for `afk_minutes` (5) doesn't count. With `credit_existing_playtime` on, players are credited
once with the playtime Minecraft already recorded for them. Bonus chunks from
`claims admin allowance … give` come on top of the cap. Nobody loses claims when their allowance is
lower than what they hold; they just can't claim more until it grows.

### Team claim pool

Every party member chips in. A member's allowance pays for their personal claims first, and
everything left over goes into the team pool automatically. The party may claim as many chunks as
the pool holds: with Alice (9 chunks, no personal claims) and Bob (40 chunks, 2 personal) the party
gets 9 + 38 = 47. When a member earns more playtime, gets a bonus or releases a personal claim, the
pool grows at once; when they make a personal claim, it shrinks by one. `hard_team_claim_limit` still
caps the pool. `/myclaims` and the web panel's **My claims** page show each member's share, and a
player gets a chat message whenever they earn more chunks.

Turn `claiming.pool_member_chunks` off to use `claiming.party_limit_mode` (largest, sum, owner or
average share) instead.

## Allied parties

Two parties can ally as whole teams. An officer runs `/penguteams team party alliance request <party>`
(or uses **Allies** on the web panel); an officer of the other party clicks **[Accept]** in chat or on
the web panel. From then on every member of each party counts as an ally of the other: allies get the
rights your team settings give allies (block editing, interaction, seeing claims and positions on maps),
and see each other's claims as allied on the maps and BlueMap. A party can have up to `max_alliances` (3) allies. `/allychat <message>` reaches everyone online in both parties. Either
side can end the alliance at any time. Allied single players (`team party allies add`) keep working
alongside alliances.

## Party wars

An officer declares war on another party with `/war declare <party> <minutes>` (or **Allies › War** on the web
panel). An officer of that party has 10 minutes to accept (`/war accept <party>`, the **[Accept war]** button in chat,
or the web panel) or decline. While the war lasts:

- they can break, place and open things in each other's claims: team claims and the personal claims of members;
- TNT and similar explosions they set off can damage the enemy's claims.

Everyone else stays protected. A boss bar counts down; the server announces when a war starts and ends. A party
can only be in one war at a time, allied parties can't go to war, and the same two parties must wait
`war_cooldown_hours` before another war. `/war` shows your party's war and open declarations. Operators can stop a
war with `/penguteams team server endwar <party>`.

## Claim market

Stand in your claim and run `/claimsell <price> [item]` to sell it, or `/claimrent <price> <days> [max periods] [item]`
to rent it out (price per period; renters may pay up to *max periods* ahead, 4 by default). The item defaults to the one
in your hand, so any item works, modded ones too. `/claimunlist` takes the offer back (a running rental continues until
its paid time ends).

The easiest way is the market screen: run `/claimmarket` (or press **Market** in the claim settings screen) to browse
every offer, buy or rent from anywhere, put your own claims up for sale or rent, confirm web deals and collect your
earnings, all with buttons. Buyers can also stand in the claim and run `/claimbuy` (or `/claimbuy <periods>` for
rent) to see the offer, then click **[Buy]** / **[Rent]**. Payment is taken from the inventory: plain items of that
type only (nothing renamed, enchanted, damaged or holding contents). A bought claim moves to the
buyer (to their party when their claim mode is *my party*) and must fit their claim allowance. A renter gets build
trust in the claim until the paid time ends, is warned a day before, and can extend with `/claimbuy` again. Rented land
can't be unclaimed by its owner. Sellers collect their earnings in the market screen or with `/claimmarket collect`; `/claimmarket list` lists every
offer. On the web panel the **Market** page shows offers, your rentals, earnings and recent activity, and each claim's
**Manage** dialog has **Sell or rent**.

**Deals on the web.** Players can accept a deal on the web at any time, even while away. Nothing is paid then: the
next time they are in the game they get **[Confirm and pay]** / **[Cancel]** in chat (and in the market screen's
**Web deals** tab), and only confirming takes the items. While the deal waits, the claim is reserved for them for
`claiming.market_hold_hours` (24 by default). If the claim is sold to someone else, taken off the market, repriced
or changes size first, the deal falls through without paying anything. Collecting earnings happens in game, since the
items go to your inventory.

## Claim settings screen and JourneyMap

Right-click a claim on JourneyMap's full-screen map and pick **Pengu's Teams › Claim settings…**, or run
`/claimmenu` where you stand, to open the claim settings screen: rename the claim, switch explosions
and mob griefing, choose what everyone may do there, trust players in just that claim, or abandon it. It
also shows the owner, your trust there and your claim allowance. JourneyMap's toolbar has a **New claims:
just me / my party** toggle next to the claim mode button, for party members with personal claims.

On JourneyMap, hovering a claim shows its name and owner; claims of allied parties and players have a blue outline.
Walking into a claim shows "Entering *name* (*team*)" above the hotbar, with hints when the land is for sale
or you are at war with the owner. Owners can turn this off per claim (**Entry messages**).

## Trust

Trust lets single players into claims without making them allies. It only ever adds rights on top
of the team's own settings. Each level includes the ones before it:

| Level | Command | Allows |
|---|---|---|
| Access | `/accesstrust <player>` | doors, trapdoors, gates, buttons, levers, pressure plates, beds and other blocks without an inventory |
| Container | `/containertrust <player>` | also chests, furnaces and other blocks with an inventory or menu; right-clicking animals, villagers, item frames and armor stands |
| Build | `/trust <player>` | also breaking and placing blocks, editing signs, buckets, and hitting non-living entities such as item frames, paintings, armor stands and boats |
| Permission | `/permissiontrust <player>` | also managing the team's trust list, giving at most Build trust |

- Standing in a claim, `/trust <player>` (and the other trust commands, `/untrust` and `/trustlist`)
  act on **that claim only**. Add `all` (`/trust <player> all`, `/untrust <player> all`) to act on every
  claim of the team that owns it. Outside claims they act on every claim of your own team.
  Trust given before named claims existed counts in every claim. `/abandonallclaims` and
  `/claimslist` always use your own team.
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
| `penguteams.claims.max_claimed` | meta (number) | the player's starting chunks (replaces `playtime_claims.starting_chunks`; with playtime off, replaces `claiming.max_claimed_chunks`) |
| `penguteams.claims.max_force_loaded` | meta (number) | chunks the player may force-load; replaces `force_loading.max_force_loaded_chunks` |
| `penguteams.claims.chunk_load_offline` | permission | with `force_load_mode: default`, the team's force-loads stay active while this member is offline |
| `penguteams.claims.no_wilderness` | permission | `true`: the player may only build inside claims; `false`: exempt from `no_wilderness`; unset: the config decides |
| `penguteams.web.admin` | permission | admin rights in the web panel, whatever the op level |
| `penguteams.admin` | permission | admin rights in the mod (edit any claim, trust and colour) and on the web panel; `false` takes them from an op |
| `penguteams.command.<command path>` | permission | one per command word: `false` takes the command away, `true` gives an op command without op. See [docs/PERMISSIONS.md](docs/PERMISSIONS.md) |

Number values are LuckPerms *meta*:

```
/lp group vip meta set penguteams.claims.max_claimed 1000
/lp group vip meta set penguteams.claims.max_force_loaded 50
/lp group vip permission set penguteams.claims.chunk_load_offline true
```

Each player's limit is the node (or config) value, plus playtime chunks, plus their bonus from
`claims admin allowance` / `extra_*`. A
party's claim limit is the pool of its members' unused chunks (see [Team claim pool](#team-claim-pool));
force-load limits are combined according to `claiming.party_limit_mode`, both capped by
`hard_team_claim_limit` / `hard_team_force_limit`; server teams have no limit. Creating parties, inviting and adding allies (in game and on
the web panel) also check the command nodes `penguteams.command.team.party.create`,
`penguteams.command.team.party.invite` and `penguteams.command.team.party.allies.add`, so taking those
commands away also takes the buttons away.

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
| `max_alliances` | `3` | most other parties a party may be allied with; 0 = unlimited |
| `wars_enabled` | `true` | parties may agree to wars (see [Party wars](#party-wars)) |
| `min_war_minutes` / `max_war_minutes` | `30` / `120` | shortest and longest war a party may declare |
| `war_cooldown_hours` | `24` | wait before the same two parties can go to war again |

</details>

<details>
<summary><b><code>penguteams-claims.snbt</code></b></summary>

| Key | Default | Meaning |
|---|---|---|
| `disable_protection` | `false` | turn off all claim protection (claims then only force-load and show on maps) |
| `ally_mode` | `default` | `default` uses ally lists, `forced_all` treats everyone as allied, `forced_none` nobody |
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
| `claiming.max_claimed_chunks` | `500` | chunks per player when `playtime_claims.enabled` is off (LuckPerms: `penguteams.claims.max_claimed`) |
| `claiming.claim_dimension_blacklist` | `[]` | dimensions without claiming; `"somemod:*"` matches a whole mod |
| `claiming.claim_dimension_whitelist` | `[]` | if set, claiming only in these dimensions |
| `claiming.max_idle_days_before_unclaim` | `0` | release a team's claims after this many days without a login; 0 = never |
| `claiming.hard_team_claim_limit` | `0` | cap per team regardless of members; 0 = none |
| `claiming.pool_member_chunks` | `true` | a party may claim the total of its members' unused chunks (team claim pool) |
| `claiming.market_enabled` | `true` | players may sell and rent out claims (see [Claim market](#claim-market)) |
| `claiming.market_hold_hours` | `24` | hours a claim stays reserved for a player who accepted a deal on the web, while they log in to confirm it (0 = not reserved) |
| `claiming.entry_messages` | `true` | "Entering *claim* (*team*)" above the hotbar; owners can turn it off per claim |
| `claiming.party_limit_mode` | `largest` | party force-load limit (and claim limit when the pool is off): `largest`, `sum`, `owner` or `average` of the members' limits |
| `playtime_claims.enabled` | `true` | grow each player's allowance with active playtime |
| `playtime_claims.starting_chunks` | `9` | chunks every player starts with (LuckPerms: `penguteams.claims.max_claimed`) |
| `playtime_claims.chunks_per_hour` | `2` | chunks earned per hour of active play |
| `playtime_claims.max_chunks` | `200` | starting + earned chunks stop growing here; 0 = no cap; admin bonus comes on top |
| `playtime_claims.afk_minutes` | `5` | minutes without moving or looking around before playtime stops counting |
| `playtime_claims.credit_existing_playtime` | `true` | count the playtime Minecraft already recorded, once per player |
| `playtime_claims.notify_on_earn` | `true` | tell players when they earn chunks |
| `personal_claims.enabled` | `true` | party members can keep personal claims (`/claimmode`) |
| `personal_claims.move_claims_to_party_on_join` | `false` | move a player's claims into a party they join (old behaviour) |
| `force_loading.force_load_mode` | `default` | `never` (only while a member is online), `always`, or `default` (offline only with `penguteams.claims.chunk_load_offline`) |
| `force_loading.max_force_loaded_chunks` | `25` | force-loads per player (LuckPerms: `penguteams.claims.max_force_loaded`) |
| `force_loading.max_idle_days_before_unforce` | `0` | stop a team's force-loads after this many days without a login; 0 = never |
| `force_loading.hard_team_force_limit` | `0` | cap per team; 0 = none |
| `waypoint_sharing.waypoint_sharing_server` / `_party` / `_players` | `true` | allow sharing waypoints with everyone, the party, or chosen players |
| `team_prop_defaults.*` | | starting values of the team settings below for new teams: `def_block_edit`, `def_block_interact`, `def_entity_interact`, `def_entity_attack` (all `allies`), `def_claim_visibility` (`public`), `def_player_visibility` (`allies`), `def_allow_explosions`, `def_mob_griefing` (`false`), `def_fake_players` (`false`), `def_fake_player_ids` (`true`), `def_named_fake_players` (`[]`) |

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
claims or your location; explosions; mob griefing; fake players) are changed in the team screen,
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
| My claims | your personal and team claims with names; open one to rename it, change its explosions / mob griefing / entry messages / public access, trust players in just that claim or abandon it; your allowance, where new claims go, and the team pool |
| Trust | the [trust list](#trust): add players with a level, change levels, remove one or all |
| Live map | BlueMap, when it is installed |
| Players | everyone the server knows, with team and online status |
| Admin | all teams, server teams, claim allowance and playtime per player, per-player bonus limits, active wars (end a war), whole-world unclaim / unload, read-only configs; on a party's page, add or remove members and set the owner |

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
./gradlew build        # build/libs/penguteams-<version>-dev.jar
./gradlew runClient    # development client
./gradlew runServer    # development server
```

Releases (versions, GitHub releases and CurseForge uploads) are made by GitHub Actions: see
[docs/RELEASING.md](docs/RELEASING.md).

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
- [Permissions](docs/PERMISSIONS.md): LuckPerms nodes for every command, with examples
- [Releasing](docs/RELEASING.md): automatic versions, GitHub releases and CurseForge uploads
- [Web API](docs/WEB_API.md): the panel's HTTP interface
- [Migration](docs/MIGRATION.md): importing existing teams and claims
- [Marketplaces](docs/MARKETPLACES.md): Modrinth and CurseForge listing texts

## License

Pengu's Teams is licensed under **[Creative Commons Attribution-NonCommercial 4.0 International
(CC BY-NC 4.0)](LICENSE.md)**. You may share and adapt it, including in modpacks, with credit and not
for commercial purposes. The logo, artwork and textures were made for this project and fall under
the same license.
