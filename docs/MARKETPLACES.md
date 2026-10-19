# Marketplace listings

Listing texts for Modrinth and CurseForge. The shared metadata comes first, then one description per
site, each ready to paste.

The images are in [`docs/images/`](images/). Neither site resolves relative paths: upload them first
(Modrinth: *Gallery*, CurseForge: *Images*) and replace every `images/<file>` in the description with
the uploaded URL. Animated GIFs work on both sites.

## Shared metadata

| Field | Value |
|---|---|
| Name | Pengu's Teams |
| Slug | `penguteams` |
| Summary (max. 256 characters) | Teams and parties, chunk claims with protection, trust and force-loading, a world map, minimap and waypoints, and a built-in web control panel. One mod for NeoForge 1.21.1. |
| Icon | `docs/images/logo.png` (512 x 512) |
| Loader | NeoForge, 21.1.90 or newer |
| Game version | 1.21.1 |
| Environment | required on both client and server |
| License | CC BY-NC 4.0 (SPDX `CC-BY-NC-4.0`) |
| Modrinth categories | Management, Social, Utility |
| CurseForge categories | Server Utility (main), Map and Information, Player Transport, Miscellaneous |
| Required dependencies | none besides NeoForge |
| Optional dependencies | LuckPerms, BlueMap, JourneyMap, JEI, REI, EMI, Game Stages |
| Links | source code and issue tracker of the repository; the license page is <https://creativecommons.org/licenses/by-nc/4.0/> |

### Gallery

Upload in this order. Keep the word *Illustration* in the title of every drawn mock-up so nobody
takes it for a screenshot.

| File | Title | Description |
|---|---|---|
| `social-card.png` | Pengu's Teams | Teams, chunk claims, maps and a web control panel in one NeoForge mod. |
| `feature-teams.png` | Teams and parties | Ranks, invitations, allies, team chat and shared lives. |
| `feature-claims.png` | Claims and protection | Claim chunks, force-load farms and decide what allies and strangers may do. |
| `feature-trust.png` | Trust | Access, Container, Build and Permission trust for single players. |
| `feature-maps.png` | World map and minimap | Drawn as you explore, with claims, players and mobs. |
| `feature-waypoints.png` | Waypoints | Beacons in the world and on both maps, shareable in chat. |
| `feature-web.png` | Web control panel | Team, chat, claims and trust from any browser. |
| `web-claims-drag.gif` | Claiming on the web map | Screen recording of the web panel's claims map. |
| `web-trust.png` | Web panel: Trust | Screenshot of the Trust page. |
| `web-dashboard.png` | Web panel: Dashboard | Screenshot of the dashboard. |
| `web-phone.png` | Web panel on a phone | Screenshot at phone width. |
| `feature-integrations.png` | BlueMap and JourneyMap | Claims on BlueMap's 3D map and in JourneyMap. |
| `feature-journeymap.png` | Claim Mode in JourneyMap (illustration) | Drag on JourneyMap's full-screen map to claim, release or force-load. |
| `commands.png` | Commands | Every command on one card. |
| `ingame-minimap.png` | Minimap (illustration) | The minimap with claims and info lines. |
| `ingame-claims.png` | Claim manager (illustration) | Dragging over chunks to claim them. |
| `ingame-team.png` | My Team screen (illustration) | Members, ranks and allies. |

## Modrinth description

Modrinth takes Markdown.

````markdown
![Pengu's Teams](images/banner.png)

**Pengu's Teams** gives a multiplayer world what a group needs to share it: **teams and parties**,
**chunk claims with protection, trust and force-loading**, a **world map, minimap and waypoints**, and
a **web control panel** that runs inside the server. Claims also show up on **BlueMap** and
**JourneyMap**, and **LuckPerms** can set limits per player.

Install it on the **server and every client** (NeoForge 1.21.1). Everything else is optional.

## Teams and parties

![Teams and parties](images/feature-teams.png)

- Every player has a personal team; a **party** shares claims, chat and allies.
- **Owner, officer and member** ranks, invitations, **allies**, team chat with history.
- Optional **shared lives**, team stages, and operator-made **server teams** for spawn or a market.

## Claims and protection

![Claims and protection](images/feature-claims.png)

- Claim chunks by dragging on the map, or with `/claim` and `/penguteams claims claim <radius>`.
- **Force-load** farms, even while everyone is offline if the server allows it.
- Each team decides who may **edit blocks, use doors and chests, interact with entities and fight**
  (allies, everyone or nobody).
- Explosion, mob-griefing, fire, fluid and piston protection, per-dimension rules, release of
  abandoned claims.

## Trust

![Trust](images/feature-trust.png)

Let single players into your claims without making them allies:

- `/accesstrust`: doors, buttons, levers, beds
- `/containertrust`: also chests, furnaces, animals and villagers
- `/trust`: also building
- `/permissiontrust`: also managing the trust list

`/untrust`, `/trustlist`, `/claimslist` and `/abandonallclaims` complete the set. The web panel has
a Trust page for the same list.

## World map, minimap and waypoints

![World map and minimap](images/feature-maps.png)

![Waypoints](images/feature-waypoints.png)

- A full-screen map and a configurable minimap that fill in as you explore.
- Claims, teammates, other players and mobs; allies can **share explored map regions**.
- Waypoints as beacons in the world and on both maps, **shareable** with your party, chosen players
  or the server. Death points included.

## Web control panel

![Web control panel](images/feature-web.png)

Built into the server, no extra software. Players type `/penguteams web` and click the link:

- **Dashboard**, **My team**, **Friends** and **Team chat** (the same chat as in game)
- **Claims map**: claim, release and force-load by dragging over real terrain, with a claims summary
- **Trust**: add, change and remove trusted players
- **Live map** with BlueMap, and an **Admin** area for operators
- Light and dark themes, works on phones, loads nothing from the internet

![Claiming chunks on the web map](images/web-claims-drag.gif)

*Screen recording of the web panel.*

## BlueMap and JourneyMap

![BlueMap and JourneyMap](images/feature-integrations.png)

- **BlueMap**: every team's claims as coloured, labelled areas on the 3D web map.
- **JourneyMap**: team claims as regions on the full-screen map and minimap. Turn on **Claim Mode**
  on the full-screen map to claim by dragging (right-drag releases, Shift force-loads), or use the
  *Pengu's Teams* entry in the right-click menu.

![Claim Mode in JourneyMap (illustration)](images/feature-journeymap.png)

*Illustration of Claim Mode on JourneyMap's full-screen map.*

## In game

![Minimap (illustration)](images/ingame-minimap.png)
*Illustration of the minimap.*

![Claim manager (illustration)](images/ingame-claims.png)
*Illustration of the claim manager.*

![Team screen (illustration)](images/ingame-team.png)
*Illustration of the My Team screen.*

## Commands

![Commands](images/commands.png)

Everything is under `/penguteams` (`team`, `claims`, `web`). The claim and trust commands also have
short forms such as `/trust` and `/claim`, which a server can turn off.

## For server owners

- **LuckPerms**: `penguteams.claims.max_claimed` and `penguteams.claims.max_force_loaded` (meta
  values), `penguteams.claims.chunk_load_offline`, `penguteams.claims.no_wilderness` and
  `penguteams.web.admin`.
- **Configs** in `<world>/serverconfig/`: `penguteams-teams.snbt`, `penguteams-claims.snbt`,
  `penguteams-web.snbt`, `penguteams-bluemap.snbt`. Operators can edit the claims settings in game;
  the web panel shows all of them.
- **Web panel** on port 8095 by default; set `public_url` when it runs behind a proxy.
- **Moving an existing world over?** Teams, claims, settings, maps and waypoints from the mods Pengu's
  Teams replaces are imported on the first start. The old files are backed up into zips before they
  are removed.

Optional integrations: LuckPerms, BlueMap, JourneyMap, JEI, REI, EMI, Game Stages.

## License

[CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). Free to use in modpacks with credit,
not for commercial use.
````

## CurseForge description

Set the description format to *Markdown*. The text sticks to simple Markdown plus `<p align="center">`
blocks, which CurseForge accepts in both Markdown and HTML mode. CurseForge strips images from hosts
it doesn't know, so use its own image URLs.

````markdown
<p align="center"><img src="images/banner.png" alt="Pengu's Teams" width="100%"></p>

**Pengu's Teams** gives a multiplayer world what a group needs to share it: **teams and parties**,
**chunk claims with protection, trust and force-loading**, a **world map, minimap and waypoints**, and
a **web control panel** that runs inside the server. Claims also appear on **BlueMap** and
**JourneyMap**, and **LuckPerms** can set limits per player.

**Requires:** NeoForge for Minecraft 1.21.1, installed on the **server and every client**.
**Optional:** LuckPerms, BlueMap, JourneyMap, JEI / REI / EMI, Game Stages.

---

## Teams and parties

<p align="center"><img src="images/feature-teams.png" alt="Teams and parties" width="760"></p>

- Every player has a personal team; a **party** shares claims, chat and allies
- **Owner, officer and member** ranks, invitations, **allies**, team chat with history
- Optional **shared lives**, team stages, and operator-made **server teams**

## Claims and protection

<p align="center"><img src="images/feature-claims.png" alt="Claims and protection" width="760"></p>

- Claim chunks by dragging on a map, or with `/claim`
- **Force-load** farms, even while everyone is offline if the server allows it
- Per-team rules for **block editing, doors and chests, entities and PvP** (allies, everyone or nobody)
- Explosion, mob-griefing, fire, fluid and piston protection; per-dimension rules; release of abandoned claims

## Trust

<p align="center"><img src="images/feature-trust.png" alt="Trust" width="760"></p>

- Let single players into your claims without making them allies
- Four levels: `/accesstrust`, `/containertrust`, `/trust` (build) and `/permissiontrust` (manage the list)
- `/untrust`, `/trustlist`, `/claimslist`, `/abandonallclaims`, and a Trust page on the web panel

## World map, minimap and waypoints

<p align="center"><img src="images/feature-maps.png" alt="World map and minimap" width="760"></p>
<p align="center"><img src="images/feature-waypoints.png" alt="Waypoints" width="760"></p>

- Full-screen map and minimap that fill in as you explore, with claims, players and mobs
- Allies can **share explored map regions**
- Waypoints shown as beacons and on both maps, **shareable** in chat; automatic death points

## Web control panel

<p align="center"><img src="images/feature-web.png" alt="Web control panel" width="760"></p>

Built into the server, no extra software. Run `/penguteams web` and click the link to open:

- **Dashboard, My team, Friends, Team chat** (the same chat as in game)
- **Claims map**: claim, release and force-load by dragging over real terrain
- **Trust** page, **Live map** (BlueMap) and an **Admin** area for operators
- Light and dark themes, phone friendly, no internet needed

<p align="center"><img src="images/web-claims-drag.gif" alt="Claiming chunks on the web map" width="720"><br><em>Screen recording of the web panel.</em></p>

## BlueMap and JourneyMap

<p align="center"><img src="images/feature-integrations.png" alt="BlueMap and JourneyMap" width="760"></p>

- **BlueMap:** every team's claims as coloured, labelled areas on the 3D web map
- **JourneyMap:** team claims as regions on the full-screen map and minimap, a **Claim Mode** button to claim, release and force-load by dragging, and a right-click menu for single chunks

<p align="center"><img src="images/feature-journeymap.png" alt="Claim Mode in JourneyMap (illustration)" width="760"><br><em>Illustration of Claim Mode on JourneyMap's full-screen map.</em></p>

## In game

<p align="center"><img src="images/ingame-minimap.png" alt="Minimap (illustration)" width="640"><br><em>Illustration of the minimap.</em></p>
<p align="center"><img src="images/ingame-claims.png" alt="Claim manager (illustration)" width="640"><br><em>Illustration of the claim manager.</em></p>
<p align="center"><img src="images/ingame-team.png" alt="Team screen (illustration)" width="640"><br><em>Illustration of the My Team screen.</em></p>

## Commands

<p align="center"><img src="images/commands.png" alt="Command reference" width="900"></p>

---

## For server owners

| | |
|---|---|
| **Commands** | everything under `/penguteams` (`team`, `claims`, `web`), plus short forms such as `/trust` and `/claim` |
| **LuckPerms** | `penguteams.claims.max_claimed`, `penguteams.claims.max_force_loaded` (meta), `penguteams.claims.chunk_load_offline`, `penguteams.claims.no_wilderness`, `penguteams.web.admin` |
| **Configs** | `<world>/serverconfig/penguteams-teams.snbt`, `penguteams-claims.snbt`, `penguteams-web.snbt`, `penguteams-bluemap.snbt` |
| **Web panel** | port 8095 by default; set `public_url` when behind a proxy |
| **Existing worlds** | data from the mods Pengu's Teams replaces is imported on first start; the old files are backed up into zips, then removed |

## Modpacks

You may include Pengu's Teams in modpacks, with credit, for non-commercial use.

**License:** [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/)
````
