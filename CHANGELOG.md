# Changelog

## 1.0.0 (build 2026-12-10.1)

Fixes after the first server run.

- The mod checks its own jar at startup against checksums made at build time. A damaged or altered jar is
  named in the log (`penguteams-1.0.0.jar IS DAMAGED: ...`) instead of failing later with a confusing error.
- A failure in the FTB migration, or a config file that can't be written, no longer stops the server.
- A one-shot migration request (`rerun_on_next_start`, `force_on_next_start`) that can't be switched off again
  is skipped, so it can't replace the data again on every start.
- Unreadable team, claim and config files are copied to `<file>.broken-<date>-<time>` before fresh data
  replaces them. A team file that fails halfway is no longer half-loaded and saved over the original.
- Config files are written atomically from the in-game editor too.
- Team commands accept a team's display name (as `/penguteams team list` shows it) or its UUID, not only
  `Name#1234abcd`.
- Team chat messages from the client are limited to 512 characters (as in the web panel); party names to 64.

## 1.0.0

First release, for Minecraft 1.21.1 and NeoForge 21.1.90 or newer. Install on the server and on every
client.

### Teams

- Personal player teams, parties and operator-made server teams.
- Owner, officer and member ranks; invitations, kicks, ownership transfer and allies.
- Team chat with history, and `/penguteams team redirect_chat` to send normal chat to the team.
- Optional shared party lives (`limited_lives`) and a party size cap (`max_party_size`).
- Team stages, also usable through Game Stages.
- My Team screen, invitation and ally screens.

### Claims and protection

- Claim and release chunks in the claim manager (drag, right-drag, Shift for force-loading) or with
  `/penguteams claims claim|unclaim [radius]`.
- Force-loading with `never`, `always` or permission-based offline modes, optional expiry per chunk
  and after a team has been idle.
- Per-team settings for block editing, block use, entity interaction, hitting non-living entities,
  explosions, mob griefing, PvP, claim and location visibility, and fake players.
- Piston, fluid, fire and explosion protection at claim borders; dimension black- and whitelists;
  no-wilderness mode; release of abandoned claims.
- Limits per player from the config or LuckPerms, combined per party (`largest`, `sum`, `owner`,
  `average`), hard team caps and per-player bonuses.
- Operator tools: claim or release as another team, clear a dimension or the whole server, show
  loaded chunks on the map, open the claim manager as another team, bypass protection.

### Trust

- Per-player trust in all claims of a team, on four levels: Access, Container, Build and Permission.
- `/trust`, `/containertrust`, `/accesstrust`, `/permissiontrust`, `/untrust <player>|all` and
  `/trustlist`, acting on the claim you stand in.
- `/claim`, `/abandonclaim`, `/abandonallclaims` (with confirmation), `/claimslist` and
  `/ignoreclaims`.
- Every short form also exists under `/penguteams claims`; `short_commands: false` turns the short
  forms off, and names another mod already uses are left to it.

### Maps and waypoints

- Full-screen world map and minimap drawn while exploring, with claims, players and mobs.
- Minimap info lines (position, biome, claim owner, FPS, game time, real time) in a configurable
  order.
- Waypoints shown as beacons in the world and on both maps, shareable with the server, the party or
  chosen players; automatic death waypoints.
- Allies can share explored map regions.

### Web control panel

- Embedded HTTP server, no external software or internet access needed; one-time login links from
  `/penguteams web`.
- Dashboard, My team, Friends, Team chat, Claims map (drag to claim over server-rendered terrain,
  claims summary per dimension, abandon all claims), Trust, Live map (BlueMap), Players and Admin.
- Live updates through server-sent events, light and dark themes, phone layout.

### Integrations

- BlueMap: team claims as 3D and flat markers, labelled with the team name.
- JourneyMap: team claims on the full-screen map and minimap; Claim Mode toolbar button and a
  right-click menu to claim, release and force-load from JourneyMap's map.
- LuckPerms: `penguteams.claims.max_claimed`, `penguteams.claims.max_force_loaded`,
  `penguteams.claims.chunk_load_offline`, `penguteams.claims.no_wilderness`, `penguteams.web.admin`.
- JEI, REI and EMI keep their item lists clear of the sidebar buttons.

### Migration

- On the first start, existing team, claim, config, map and waypoint data from the mods Pengu's Teams
  replaces is imported automatically. After a run without errors the old files are backed up into
  zips and removed. See [docs/MIGRATION.md](docs/MIGRATION.md).
