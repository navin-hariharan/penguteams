# Changelog

All notable changes to Pengu's Teams are listed here. The project uses [Semantic Versioning](https://semver.org/).

Write upcoming changes under **[Unreleased]**. Alpha and beta builds (`2.0.0-beta.2`) take their release notes from
it and leave it in place; a full release (`2.0.0`) moves it into that version's section. If it is empty, the release
workflow writes the notes from the commit messages instead. See [docs/RELEASING.md](docs/RELEASING.md).

## [Unreleased]

## [3.0.0] - 2026-12-14

### Releases

- **Automatic versions and releases.** The version comes from `mod_version` plus the release channel: alpha
  (`2.0.0-alpha.N`), beta (`2.0.0-beta.N`) or release (`2.0.0`). On GitHub, **Actions -> Release -> Run workflow**
  asks which channel to publish, then builds the jar, tags it, makes a GitHub release and uploads it to CurseForge.
  The server log shows the version and the commit the jar was built from. See [docs/RELEASING.md](docs/RELEASING.md).

### Build 2026-12-14.7

- **A colour for each single claim.** Any claim can get its own colour on every map (in-game map, JourneyMap,
  BlueMap, web panel); claims without one keep their player's or party's colour. In game:
  `/claimcolor claim <colour>` (or `reset`) in the claim, or the **Colour** button in `/claimmenu`, which now lets
  you choose between this claim and all your claims. On the web: **Manage** on a claim › **Colour on the maps**.
  Owners, officers and ops can change it. The colour is kept when claims merge or split.

### Build 2026-12-14.6

Claim colours, PvP left alone, more on the web, and permission nodes for every command.

- **Claim colours.** Players choose the colour of their personal claims and parties the colour of theirs. It shows
  on every map: the in-game map, JourneyMap, BlueMap and the web panel. In game with `/claimcolor personal <colour>` /
  `/claimcolor team <colour>` (dye names, `#RRGGBB` or `random`) or the new **Colour** button in the claim settings
  screen; on the web under **My claims › Colour on the maps**. Admins: `/penguteams claims admin color <team> <colour>`.
- **PvP is never touched.** The mod only protects against griefing and mobs. Removed: the PvP protection in claims,
  the "PvP" entry message, the per-claim and team PvP settings, and ally and party friendly-fire settings. The
  config options `pvp_mode`, `def_pvp`, `alliance_friendly_fire` and `party_friendly_fire` are gone (old values
  in config files are ignored). Wars now only open each other's claims for raiding.
- **Permission nodes for every command.** Each command word has a node `penguteams.command.<path>` (short forms use
  their long form's node). Not set: works as before. `false`: the command is taken away. `true`: an op command is
  given without op. New `penguteams.admin` node for admin rights in the mod and on the web panel.
  `/penguteams permissions [filter]` lists every node. Guide with LuckPerms examples: [docs/PERMISSIONS.md](docs/PERMISSIONS.md).
- **More on the web panel.** Admin › **Wars & world**: active wars with **End war**, and unclaim a dimension,
  unclaim everything or unload everything (each asks you to type CONFIRM). On a party's page admins get an
  **Admin: members** card to add or remove members and set the owner.
- Fix: with LuckPerms installed, a player who disconnected while still joining could crash the server when the mod
  checked their permissions. Such checks now fall back to the defaults.

### Build 2026-12-14.5

Buying, renting and selling claims with buttons in game, and deals accepted on the web.

- **In-game market screen.** `/claimmarket` (also the **Market** button in the claim settings screen and
  **Claim market** in JourneyMap's map menu) opens a screen with four tabs: **Buy & rent** (every offer, buy or rent
  from anywhere, pay more rent), **Sell my land** (put any claim you may manage up for sale or rent, change the price,
  take it off the market), **Web deals** (confirm or cancel deals you accepted on the web) and **Earnings** (collect,
  plus recent market activity). Every payment asks for confirmation first and states the exact price.
  `/claimmarket list` shows the old chat list. Players without the mod on their client still get the chat version.
- **Deals on the web, confirmed in game.** On the web panel players accept a deal at any time, even while away. Nothing
  is paid then: the next time they are in the game (right away if they are online) they get **[Confirm and pay]** /
  **[Cancel]**, and only confirming takes the items and completes the deal. While a deal waits, the claim is
  reserved for that player (new config `claiming.market_hold_hours`, default 24, 0 = no reserving). A player can't
  keep a claim reserved forever by accepting again. Unconfirmed deals run out without paying anything. Deals fall
  through, with a message, if the claim is sold to someone else, taken off the market, repriced, or changes size.
- **Market activity log.** Sellers and renters see what happened while they were away (sold, rented, rent ending,
  deals accepted or expired) at login, in the Earnings tab and on the web Market page.
- Safety fixes:
  - Paying now only takes *plain* items: nothing renamed, enchanted, damaged or holding contents (a filled
    shulker box could be taken as payment before).
  - Collecting earnings never drops items on the ground; what doesn't fit stays saved.
  - Buying is refused if the price or the claim's size changed after the buyer saw the offer (in game, on the
    web and with the chat buttons).
  - Inactive-claim expiry no longer releases a claim while someone is renting it.

### Build 2026-12-14.4

Party wars, a claim market, ally chat on the web, and JourneyMap claim names.

- **Party wars.** An officer declares war (`/war declare <party> <minutes>`, or **Allies › War** on the web panel); an
  officer of the other party accepts within 10 minutes. While the war lasts, members of the two parties can fight in
  claims and break, place and open things in each other's claims (team claims and members' personal claims; TNT they
  light damages enemy claims too). A boss bar shows the time left; the whole server hears when a war starts and ends.
  New teams config: `wars_enabled`, `min_war_minutes` (30), `max_war_minutes` (120), `war_cooldown_hours` (24).
  Operators can end a war with `/penguteams team server endwar <party>`. Allied parties can't fight a war.
- **Claim market.** Owners sell (`/claimsell <price> [item]`) or rent out (`/claimrent <price> <days> [max periods] [item]`)
  a claim for any item they choose (the held item by default). Buyers stand in the claim and use `/claimbuy`
  (`/claimmarket` lists every offer). Renters get build trust until their paid time ends, can pay ahead and are
  warned before it runs out; rented land can't be unclaimed by its owner. Payments wait until collected
  (`/claimmarket collect`). New web page **Market**, and **Sell or rent** in each claim's Manage dialog.
  Config: `claiming.market_enabled`.
- **Entry messages.** "Entering Wolf Den (Wolves)" above the hotbar when walking into a claim, with PvP, war and
  for-sale hints. New per-claim setting **Entry messages** and config `claiming.entry_messages`.
- **Expiry warnings.** When `max_idle_days_before_unclaim` is set, players who come back are told how close their
  claims were to being released, My claims on the web shows the release date of inactive claims, and the admin
  team list shows when each inactive team's claims expire.
- **Ally chat on the web.** The Chat page has Team and Allies tabs; `/allychat` and the web share one history.
- **JourneyMap:** claims show their name and owner on hover, and allied claims have a blue outline.
- Defaults changed (you can still change them in the config): allied parties can hurt each other
  (`alliance_friendly_fire: true`), at most 3 alliances per party (`max_alliances: 3`).
- Web panel: dashboard shows wars and war declarations, quick actions show their full text, Market link,
  for-sale/rented badges on claims, tidier card spacing.
- The in-game claim settings screen has the new Entry messages switch (trusted list shows 3 per page).

### Build 2026-12-14.3

Allied parties, a claim settings screen for JourneyMap, and a web panel refresh.

- **Allied parties.** Parties can ally as whole teams (`/penguteams team party alliance request|accept|decline|end|list`
  or the web panel's **Allies** page). Members of allied parties count as allies of each other in claims and on maps.
  Allied single players keep working. New teams config: `max_alliances`, `alliance_friendly_fire` (off: allies can't
  hurt each other), `party_friendly_fire`. `/allychat <message>` talks to every allied party at once.
- **Claim settings screen.** Right-click a claim on JourneyMap's map (**Claim settings…**) or run `/claimmenu` to rename
  it, set PvP / explosions / mob griefing and public access, trust players in that claim or abandon it.
- **JourneyMap toolbar:** a **New claims: just me / my party** toggle for personal claims.
- **Web panel:** grouped navigation (Team, Land, Server); "Friends" is now **Allies** with allied parties and requests;
  quick actions only show what you can do; technical setting ids only show for admins; My claims shows your
  allowance first on phones.
- `/claiminfo` now says when you are an ally of the claim's team (allies get the team's ally rights).
- A new party always starts with new claims going to the party (claim mode resets when you leave a party).
- Fixed: opening the web panel in a new tab or reloading it quickly could stop live updates ("too many event streams").
- The claim settings screen is rate-limited per player.

### Build 2026-12-14.2

Team claim pool, and every claims feature on the web panel.

- **Team claim pool.** Each party member's unused chunks (allowance minus personal claims) are added to
  the party's claim limit automatically. New option `claiming.pool_member_chunks` (on by default);
  `party_limit_mode` now only decides force-load limits unless the pool is turned off.
- **Web panel: My claims page.** Lists your personal and team claims, your allowance (start, playtime,
  bonus, next chunk), where new claims go (Just me / My party) and each member's share of the team pool.
- **Web panel: claim dialog.** Rename a claim, set PvP / explosions / mob griefing and public access,
  trust players in just that claim, show it on the map, or abandon it. Admins can move a claim to
  another player or team.
- **Web panel: Admin › Claim allowance.** Give, take or set a player's chunks and their counted
  playtime, for online and offline players.
- The claims map shows claim names in its tooltip and list, and treats your personal claims as yours
  (claim, release and force-load them from the map).
- Fixed: chat messages with numbers (like "3 chunks claimed") showed a raw `%d` in game.
- Fixed: taking chunks from a player could push their allowance below zero.
- Clearer messages for personal claims and claim settings.

### Build 2026-12-14.1

Named claims, personal claims and a playtime-based claim allowance.

- **Named claims.** Side-by-side chunks of one owner form a claim with an id and an optional name
  (`/claimname`). Claims merge when a new chunk links them and split when a released chunk cuts them
  apart. Existing claims are grouped automatically on the first start.
- **Per-claim trust.** Standing in a claim, `/trust`, `/containertrust`, `/accesstrust`,
  `/permissiontrust`, `/untrust` and `/trustlist` act on that claim only; add `all` for every claim of
  the team. Existing trust keeps working in every claim.
- **Per-claim settings.** `/claimflag pvp|explosions|mob_griefing allow|deny|default` and
  `/claimpublic access|container|build|none`. `/claiminfo` shows everything about the claim you stand in;
  `/abandonwholeclaim` releases a whole claim.
- **Personal claims.** Party members choose with `/claimmode personal|team` where new claims go (commands,
  claim map, JourneyMap, web panel). Claims now stay personal when a player joins a party
  (`personal_claims.move_claims_to_party_on_join` restores the old behaviour).
- **Playtime allowance.** Players start with 9 chunks and earn 2 per hour of active play up to 200
  (`playtime_claims` in the claims config). Earlier playtime is credited once. Personal claims are paid
  from the player's own allowance; the rest counts towards the party.
- **Admin tools.** `claims admin allowance <player> get|give|take|set|set_bonus`,
  `claims admin playtime <player> get|set|add`, `claims admin transfer_claim <team>`, and
  `/myclaims <team>` with click-to-teleport positions for ops. Offline players work too.
- Claim names show on the action bar when entering a claim and on BlueMap markers.

## [1.0.0]

### Build 2026-12-10.1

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

### First release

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
