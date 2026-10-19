# Pengu's Teams: architecture

Pengu's Teams is one NeoForge 1.21.1 mod (`modid = penguteams`, root package `dev.penguteams`,
official Mojang mappings, built with ModDevGradle). It is split into modules that live in one jar
and are started in dependency order from `dev.penguteams.PenguTeams`.

| Module | Package | What it does |
|---|---|---|
| Migration | `dev.penguteams.migration` | Imports data from other team/claim mods on first start (see [MIGRATION.md](MIGRATION.md)) |
| Core | `dev.penguteams.core` | SNBT, config system and screens, GUI toolkit, icons, sidebar buttons, permissions, stages, JEI / REI / EMI support ([CORE_API.md](CORE_API.md)) |
| Teams | `dev.penguteams.teams` | Player, party and server teams, ranks, invites, allies, team chat, lives, team stages ([TEAMS_API.md](TEAMS_API.md)) |
| Claims | `dev.penguteams.claims` | Claiming, protection, per-player trust, force loading, world map, minimap, waypoints, JourneyMap overlay and Claim Mode ([CLAIMS_API.md](CLAIMS_API.md)) |
| Web | `dev.penguteams.web` | Embedded HTTP server and single page control panel ([WEB_API.md](WEB_API.md)) |
| BlueMap | `dev.penguteams.bluemap` | Claim outlines and markers on BlueMap (only started when BlueMap is installed) |

```java
// dev.penguteams.PenguTeams
MigrationModule.init(modBus, container, dist);   // first: imports old data before anything loads it
CoreModule.init(modBus, container, dist);
TeamsModule.init(modBus, container, dist);
ClaimsModule.init(modBus, container, dist);
WebModule.init(modBus, container, dist);
if (ModList.get().isLoaded("bluemap")) BlueMapModule.init(modBus, container, dist);
```

Each `XxxModule` is a `public final class` with
`public static void init(IEventBus modBus, ModContainer container, Dist dist)`. It registers its
listeners on the mod bus and on `NeoForge.EVENT_BUS`, its network payloads and its configs, and
when `dist.isClient()` calls `XxxClient.init(modBus)` in its `client` package.
`PenguTeams.MOD_ID = "penguteams"`, `PenguTeams.id(path)` returns a `ResourceLocation`.

## Source layout

```
build.gradle, settings.gradle, gradle.properties     ModDevGradle, NeoForge 21.1.x
src/main/java/dev/penguteams/PenguTeams.java         @Mod entry point
src/main/java/dev/penguteams/PenguCommands.java      registers every command under /penguteams
src/main/java/dev/penguteams/<module>/...            module code; client-only code in <module>/client
src/main/resources/META-INF/neoforge.mods.toml       mod metadata
src/main/resources/penguteams-<module>.mixins.json   one mixin config per module
src/main/resources/assets/penguteams/...             lang, textures, sidebar buttons
src/main/resources/data/penguteams/...               tags
src/main/resources/web/...                           web panel (index.html, app.js, styles.css, logo.svg)
lang-src/<module>.json                               English strings, merged into assets/penguteams/lang/en_us.json
at-parts/<module>.cfg                                access transformer lines, merged into META-INF/accesstransformer.cfg
tools/                                               build helpers, generators and test harnesses (below)
docs/                                                this documentation and docs/images
```

Mixins live in `dev.penguteams.<module>.mixin` (config `penguteams-<module>.mixins.json`,
`compatibilityLevel` `JAVA_21`).

## Commands

All commands hang off one root, `/penguteams`. `PenguCommands.register(dispatcher, literal("team")...)`
adds a sub-tree; Brigadier merges sub-trees that share a name. The sub-trees are `team`
(`TeamsCommands`), `claims` (`ClaimsCommands`, with the trust commands from `TrustCommands`) and `web`
(`WebCommands`). The BlueMap and migration modules have no commands: they run on their own (see
[MIGRATION.md](MIGRATION.md) for re-running the migration). The README has the full table.

The claims module also registers short top-level forms (`/trust`, `/untrust`, `/claim`,
`/abandonclaim`, ...). Commands are registered before the per-world config is read, so the short forms
are always added to the tree but hidden behind a requirement on the `short_commands` setting; changing
the setting resends the command trees. A short name that another mod registered first is skipped.
The trust rules and actions live in `dev.penguteams.claims.ClaimActions`, which the commands and the
web panel share.

## Networking

NeoForge payloads only. Every module registers its payloads on `RegisterPayloadHandlersEvent`
(protocol version `"1"`; client and server must both have the mod). Payload ids are
`penguteams:<module>/<name>`, for example `penguteams:teams/sync_teams`. Each payload is a `record`
implementing `CustomPacketPayload` with a `TYPE` and a `StreamCodec<RegistryFriendlyByteBuf, ...>`.
`dev.penguteams.core.net.NetworkHelper` wraps registration and sending.

## Events and public API

Each module exposes a small API package, `dev.penguteams.<module>.api`, with a static accessor
(`TeamsAPI`, `ClaimsAPI`, ...). Events are NeoForge `Event` subclasses posted on
`NeoForge.EVENT_BUS`; cancellable ones implement `ICancellableEvent`. Classes outside the `api`
packages are implementation details and may change.

## Configs and data

The core module provides SNBT (a readable, commented NBT text format) and a typed config system
on top of it. Configs:

| File | Side | Contents |
|---|---|---|
| `config/penguteams-client.snbt` | client | sidebar layout, GUI options |
| `config/penguteams-map-client.snbt` | client | minimap, world map and waypoint options |
| `config/penguteams-migration.snbt` | client and server | automatic import on first start |
| `penguteams-teams.snbt` | server, per world | party size, limited lives, ... |
| `penguteams-claims.snbt` | server, per world | claim and force-load limits, protection, short commands, defaults for new teams, ... |
| `penguteams-web.snbt` | server, per world | web server address, port, sessions, admin level, map tiles |
| `penguteams-bluemap.snbt` | server, per world | BlueMap marker options |

Server configs are read from `<world>/serverconfig/`; a copy in `config/` serves as the default for
new worlds. World data:

```
<world>/penguteams/teams/teams.snbt                     team manager
<world>/penguteams/teams/{player,party,server}/*.snbt   one file per team (deleted teams in deleted/)
<world>/penguteams/claims/<team uuid>.snbt              claims, force-loads and trusted players of one team
<world>/penguteams/bluemap/claim_data.json              copy of what BlueMap shows
<world>/penguteams/webmap/                              terrain tiles for the web claim map
<world>/penguteams/web_sessions.json                    web panel sessions (hashed ids only)
local/penguteams/data/<server id>/                      client-side map regions and waypoints
```

## Client/server safety

Anything that touches `net.minecraft.client.*` is in a `client` sub-package and is only reached from
client-only entry points (`Dist.CLIENT` checks, `@EventBusSubscriber(value = Dist.CLIENT)`, or
payload handlers that delegate to a client class). The mod loads on a dedicated server.

## Optional integrations

All third-party APIs are `compileOnly` in `build.gradle`; the mod runs without any of them. Every
integration class is only touched after a `ModList.get().isLoaded(id)` check.

| Mod | Used for |
|---|---|
| LuckPerms | per-player claim and force-load limits, offline force-loading, web admin rights |
| BlueMap | claim markers on the 3D web map; "Live map" page in the web panel |
| JourneyMap | team claims drawn as polygons on JourneyMap's maps; Claim Mode and a right-click menu on its full-screen map |
| JEI, REI, EMI | keep their item list clear of the sidebar buttons; JEI also looks up items under the cursor in the mod's screens |
| Game Stages | stage checks such as `penguteams_mapping` (`require_game_stage`); without it, entity tags are used |

## The web panel

`WebModule` starts a `com.sun.net.httpserver.HttpServer` when the server starts. Static files are
served from the classpath (`/web/`); the JSON API is described in [WEB_API.md](WEB_API.md). Game
state is only read and changed on the server thread. Sessions start from one-time links created by
`/penguteams web`. Live updates use server-sent events, with polling as a fallback. The claim map's
terrain tiles are rendered from loaded chunks into `<world>/penguteams/webmap/`. The Trust page and
the claims summary go through `ClaimActions`, so they follow the same rules as the commands.

## Tools

| Tool | Purpose |
|---|---|
| `python3 tools/check.py [path-regex]` | offline syntax and cross-reference check of the Java sources |
| `python3 tools/merge_resources.py` | merges `lang-src/*.json` and `at-parts/*.cfg` |
| `python3 tools/web_mock.py` | runs the web panel against an in-memory mock backend |
| `tools/webtest/run.sh` | HTTP tests of the web server core; trust and claim endpoints and pages against the mock |
| `tools/bluemaptest/run.sh` | tests of the claim outline and marker logic |
| `tools/migrationtest/run.sh` | tests of the migration and the cleanup of old files |
| `tools/textures/*.py` | regenerate the mod's textures |
| `tools/branding/*.py` | regenerate the logo, banner, feature art and screenshots in `docs/images/` |
