# Claims module: API reference

Package `dev.penguteams.claims`: chunk claiming, protection, force loading, the world map, minimap,
waypoints and the JourneyMap overlay. Entry: `ClaimsModule.init(IEventBus, ModContainer, Dist)`.
The namespace for ids, tags, properties and translation keys is **`penguteams`** (`ClaimsAPI.MOD_ID`,
`ClaimsAPI.rl(path)`). Payload ids live under `penguteams:claims/<name>`.

## 1. Public API (`dev.penguteams.claims.api`)

### `ClaimsAPI` (static accessor)
| Member | Meaning |
|---|---|
| `MOD_ID = "penguteams"`, `MOD_NAME = "Pengu's Teams Claims"` | |
| `API api()` | server-side API (always set after mod construction) |
| `ClaimsClientAPI clientApi()` | client API; set by the client half via `_initClient` (null on a dedicated server) |
| `ResourceLocation rl(String path)` | `penguteams:<path>` |
| `_init(API)`, `_initClient(ClaimsClientAPI)` | internal, one-shot |

`ClaimsAPI.API`:
- `boolean isManagerLoaded()` - a server is running and claim data exists
- `ClaimedChunkManager getManager()` - throws if not loaded
- `ClaimResult claimAsPlayer(ServerPlayer, ResourceKey<Level>, ChunkPos, boolean checkOnly)`
- `boolean isChunkForceLoaded(ChunkDimPos)`

### `ClaimedChunkManager`
`getOrCreateData(Team)`, `@Nullable getOrCreateData(ServerPlayer)`, `@Nullable getPersonalData(UUID playerId)`,
`@Nullable ClaimedChunk getChunk(ChunkDimPos)`, `Collection<? extends ClaimedChunk> getAllClaimedChunks()`,
`Map<UUID, Collection<ClaimedChunk>> getClaimedChunksByTeam(Predicate<ClaimedChunk>)`,
`getBypassProtection(UUID)`, `setBypassProtection(UUID, boolean)` (stored in the personal team's extra data, key `BypassClaimProtection`),
`shouldPreventInteraction(@Nullable Entity actor, InteractionHand, BlockPos, Protection, @Nullable Entity target)` (also notifies the player),
`Map<ResourceKey<Level>, Long2ObjectMap<UUID>> getForceLoadedChunks()`, `Long2ObjectMap<UUID> getForceLoadedChunks(ResourceKey<Level>)` (packed chunk pos → team id; only chunks *actually* loaded),
`isChunkForceLoaded(ChunkDimPos)`.

### `ChunkTeamData`
`getManager()`, `getTeamManager()`, `getTeam()`, `getClaimedChunks()`, `getForceLoadedChunks()`,
`ClaimResult claim(CommandSourceStack, ChunkDimPos, boolean checkOnly)`,
`unclaim / forceLoad / unForceLoad(CommandSourceStack, ChunkDimPos, boolean checkOnly[, boolean adminOverride])` (3-arg defaults: no override),
`isTeamMember(UUID)`, `isAlly(UUID)` (honours `ally_mode`), `canPlayerUse(ServerPlayer, PrivacyProperty)` (incl. fake-player rules),
`@Nullable TrustLevel getTrustLevel(UUID)` (O(1) map lookup), `@Nullable getPlayerTrust(ServerPlayer)` (null for fake players), `hasTrust(ServerPlayer, TrustLevel)`,
`Map<UUID, TrustedPlayer> getTrustedPlayers()` (read-only), `@Nullable TrustedPlayer setTrust(UUID, String name, @Nullable TrustLevel)` (null removes; returns the previous entry),
`getExtraClaimChunks/setExtraClaimChunks`, `getExtraForceLoadChunks/setExtraForceLoadChunks`, `getMaxClaimChunks()`, `getMaxForceLoadChunks()`,
`shouldHideClaims()`, `canDoOfflineForceLoading()`, `canExplosionsDamageTerrain()`, `allowMobGriefing()`, `allowPVP()`,
`getLastLoginTime()`, `checkMemberForceLoading(UUID)`.

### `ClaimedChunk extends ClaimResult` (a successful result *is* the chunk)
`getTeamData()`, `getPos()`, `getTimeClaimed()`, `getForceLoadedTime()` (0 = not), `isForceLoaded()`, `isActuallyForceLoaded()` (force-loaded *and* team may load now),
`unclaim(CommandSourceStack, boolean sync)`, `unload(CommandSourceStack)`, `getForceLoadExpiryTime()` (0 = never), `setForceLoadExpiryTime(long)`, `hasForceLoadExpired(long now)`.

### `ClaimResult`
`String getResultId()`, `default boolean isSuccess()`, `default MutableComponent getMessage()` (translatable of the id),
`static customProblem(String translationKey)`, `static success()`.
`ClaimResult.StandardProblem` (ids `penguteams.claims.claim_result.<name>`): `NOT_OWNER, NOT_ENOUGH_POWER, ALREADY_CLAIMED, DIMENSION_FORBIDDEN, NOT_CLAIMED, ALREADY_LOADED, NOT_LOADED`; `NAME_MAP`, `forName(String)`.

### `Protection` / `ProtectionPolicy`
`Protection` is a functional interface `ProtectionPolicy getProtectionPolicy(ServerPlayer, BlockPos, InteractionHand, @Nullable ClaimedChunk, @Nullable Entity)`.
Constants: `EDIT_BLOCK, INTERACT_BLOCK, RIGHT_CLICK_ITEM, EDIT_FLUID, INTERACT_ENTITY, ATTACK_NONLIVING_ENTITY`; helpers `isFood(ItemStack)`, `isBeneficialPotion(ItemStack)`,
`allows(ServerPlayer, ClaimedChunk, PrivacyProperty, TrustLevel)` (property allows the player, or the player has that trust).
Inside a claim each constant allows the action when the team property allows the player **or** the player has enough trust:
`EDIT_BLOCK`, `EDIT_FLUID`, `ATTACK_NONLIVING_ENTITY` need `BUILD`; `INTERACT_ENTITY` and blacklisted `RIGHT_CLICK_ITEM` items need `CONTAINER`;
`INTERACT_BLOCK` needs `TrustLevel.requiredToUseBlock(level, pos)` (the block entity is only inspected for players below `BUILD`).
`ProtectionPolicy { CHECK, DENY, ALLOW }`, `isOverride()`, `shouldPreventInteraction()`.

### `ChunkProperties` (team properties, ids `penguteams:<name>`)
`ALLOW_ALL_FAKE_PLAYERS` (`allow_fake_players`), `ALLOW_NAMED_FAKE_PLAYERS`, `ALLOW_FAKE_PLAYERS_BY_ID`, `ENTITY_INTERACT_MODE`, `NONLIVING_ENTITY_ATTACK_MODE`,
`ALLOW_EXPLOSIONS`, `ALLOW_MOB_GRIEFING`, `CLAIM_VISIBILITY`, `LOCATION_MODE`, `ALLOW_PVP`, `BLOCK_EDIT_MODE`, `BLOCK_INTERACT_MODE`.
Defaults come from `penguteams-claims.snbt` `team_prop_defaults`.

### `TrustLevel` / `TrustedPlayer` (per-player trust, GriefPrevention style)
`TrustLevel { ACCESS, CONTAINER, BUILD, MANAGER }`, each including the ones before it (`isAtLeast(TrustLevel)`), `getSerializedName()`
(`access`, `container`, `build`, `manager`), `getDisplayName()` (`penguteams.claims.trust_level.<id>`), `@Nullable byName(String)`,
`requiredToUseBlock(Level, BlockPos)` (`ACCESS` for blocks without a block entity or with a plain one such as beds, `CONTAINER` for a
block entity that is a `Container` or `MenuProvider`, `BUILD` for signs).
- `ACCESS`: doors, trapdoors, gates, buttons, levers, beds and other blocks without an inventory.
- `CONTAINER`: also containers and menu blocks, right-clicking entities (animals, villagers, item frames, armor stands), blacklisted right-click items.
- `BUILD`: also breaking / placing blocks, buckets, hitting non-living entities.
- `MANAGER`: also the trust commands for that team, granting at most `BUILD`; cannot change other managers.

`record TrustedPlayer(UUID id, String name, TrustLevel level)` - `name` is the last known name, for display.
Trust is per team, covers all of its claims and only adds rights on top of the team's privacy properties. Fake players never
inherit trust. Bypass (`/ignoreclaims`), `disable_protection` and the fake-player rules are unchanged. Stored in the team's
claim file under `trusted{<uuid>:{name, level}}` (missing = empty); removed with the team (a deleted server team also releases its claims).

### `ClaimsTags`
`Blocks.EDIT_WHITELIST_TAG` (`penguteams:edit_whitelist`), `Blocks.INTERACT_WHITELIST_TAG`, `Items.RIGHT_CLICK_BLACKLIST_TAG`, `Items.RIGHT_CLICK_WHITELIST_TAG`,
`Entities.ENTITY_INTERACT_WHITELIST_TAG`, `Entities.NONLIVING_ENTITY_ATTACK_WHITELIST_TAG`, `Entities.ENTITY_MOB_GRIEFING_BLACKLIST_TAG`.

### `LevelMinYCalculator`
`OptionalInt getLevelMinY(Level, BlockPos)` - custom lowest Y for map scanning.

### Events (`api.event`, all on `NeoForge.EVENT_BUS`)
- `ClaimedChunkEvent` (`getSource()`, `getChunk()`):
  - `Before` (`ICancellableEvent`; `setProblem(ClaimResult)` cancels; `getProblem()`, `getResult()`; cancelling without a problem gives `penguteams.claims.claim_result.other`): `BeforeClaim`, `BeforeUnclaim`, `BeforeLoad`, `BeforeUnload`
  - `After`: `AfterClaim`, `AfterUnclaim`, `AfterLoad`, `AfterUnload`
- `TrustChangedEvent` (`getTeamData()`): after a team's trust list changed (`setTrust` / removals, from commands, the web panel, the API or automatically); not posted on load.
- `CustomMinYEvent` (posted once during common setup): `getRegistry()`, `register(LevelMinYCalculator)`.

### Client API (`api.client`, implemented by the client half)
- `ClaimsClientAPI`: `getWaypointManager()`, `getWaypointManager(ResourceKey<Level>)`, `requestMinimapIconRefresh()`, `registerMinimapComponent(MinimapInfoComponent)`, `isMinimapComponentEnabled`, `setMinimapComponentEnabled`, `ImmutableList<MinimapInfoComponent> getMinimapComponents()`, `default float getMinimapFontScale()` (1F).
- `icon.MapType {LARGE_MAP, MINIMAP, WORLD_ICON}`; `icon.MapIcon` (+ `MapIcon.SimpleMapIcon`); `icon.WaypointIcon` (`getAlpha/setAlpha/getColor`).
- `waypoint.Waypoint`, `waypoint.WaypointManager` (list, add and remove waypoints of a dimension).
- `minimap.MinimapInfoComponent`, `minimap.TranslatedOption`, `minimap.MinimapContext(Minecraft, LocalPlayer, MapDimensionView, XZ mapChunksPos, Vec3 playerPos, Map<String,String> infoSettings)`, `minimap.MapDimensionView` (`dimension()`, `Optional<Team> getChunkOwner(XZ)`): a read-only view of the map dimension.
- `event.ClaimsUpdatedFromServerEvent`, `event.MapIconEvent.Minimap / LargeMap`, `event.WaypointManagerEvent.Available` (posted by the client).

### JourneyMap integration (`client.integration.journeymap`, client only)
- `PenguJourneyMapPlugin` (`@JourneyMapPlugin(apiVersion = "2.0.0")`, `IClientPlugin`, mod id `penguteams`) is discovered and instantiated by JourneyMap only; nothing else references the package, so no JourneyMap class loads without JourneyMap. API: `info.journeymap:journeymap-api-neoforge:2.0.0-1.21.1` (compileOnly).
- `ClaimOverlayManager` mirrors claims from `ClaimsUpdatedFromServerEvent`, and once per client tick rebuilds the changed (dimension, team) pairs into merged `PolygonOverlay`s (`PolygonHelper.createChunksPolygon`). Claimed area: team colour fill at 25% with an outline. Force-loaded chunks: a darker layer on top. Hover title: team name (plus "Force-loaded"). Overlays are redrawn on `ClientTeamPropertiesChangedEvent` (colour or name change) and on JourneyMap `MAPPING_STARTED`, and cleared on logout. They respect `claimed_chunks_on_map` and JourneyMap's per-mod polygon toggle.
- `ClaimModeHandler` adds the "Claim Mode" toggle to the fullscreen toolbar (`addThemeToggleButton`, icon `penguteams:textures/gui/journeymap/claim_mode.png`). While it is on, left click / drag claims and right click / drag releases; Shift held when the button goes down turns these into force-load / stop force-loading (`ChunkChangeOp.create(left, shift)`). JourneyMap's click and drag events are cancelled (no panning, no context menu) and only report the block under the cursor; the gesture itself is driven by polling the mouse buttons each frame, because right-button drags are not reported on every JourneyMap version. Covered chunks (straight lines between fast-moving samples, at most 1024) are previewed as a polygon (green claim, red release, orange force-load, grey stop) and sent as one `RequestChunkChangePayload` on release. With Claim Mode off, the fullscreen right-click menu gets a "Pengu's Teams" sub-menu (claim, release, force-load, stop force-loading the chunk under the cursor, open the claim manager). Requests for another dimension than the player's are refused client-side. The server's reply is shown as a toast, because the action bar is hidden behind JourneyMap's screen.

## 2. Payloads

All are records in `dev.penguteams.claims.net`, registered by `ClaimsNet.register()`. S2C handlers call `ClaimsClientHooks` on the client main thread.

| Payload (id `penguteams:claims/…`) | Dir | Fields | Server side |
|---|---|---|---|
| `RequestChunkChangePayload` (`request_chunk_change`) | C2S | `ChunkChangeOp action {CLAIM,UNCLAIM,LOAD,UNLOAD}`, `Set<XZ> chunks` (chunk coords, sender's dimension), `boolean tryAdminChanges`, `Optional<UUID> teamId` | applies each op, replies `ChunkChangeResponsePayload` + `SendGeneralDataPayload`. `ChunkChangeOp.create(leftMouse, shift)` |
| `TeleportFromMapPayload` (`teleport_from_map`) | C2S | `BlockPos pos`, `boolean unknownY`, `ResourceKey<Level> dimension` | op level 2; finds a safe Y when unknown |
| `UpdateForceLoadExpiryPayload` (`update_force_load_expiry`) | C2S | `ChunkDimPos pos`, `long relativeExpiryTime` (ms from now, 0 = never). `of(pos, @Nullable Date)` | sets the expiry of a force-loaded chunk whose team the sender belongs to, then re-sends that chunk |
| `SyncTXPayload` (`sync_tx`) | C2S | `RegionSyncKey key`, `int offset`, `int total`, `byte[] data` | relayed as `SyncRXPayload` to the sender's online allies. Split with `PartialPackets.REGION_TX.write(key, bytes)` |
| `ShareWaypointPayload` (`share_waypoint`) | C2S | `String name`, `GlobalPos position`, `ShareType {SERVER, PARTY, PLAYER}`, `List<UUID> targets` | checks `waypoint_sharing_*`, sends a clickable chat line (`penguteams.claims.waypoint.shared`) that runs `/penguteams claims waypoint add …` |
| `LoginDataPayload` (`login_data`) | S2C | `UUID serverId` (team manager id) | → `onLoginData` |
| `SendGeneralDataPayload` (`send_general_data`) | S2C | `GeneralChunkData(int claimed, int loaded, int maxClaimChunks, int maxForceLoadChunks)` | → `onGeneralData` |
| `SendChunkPayload` (`send_chunk`) | S2C | `ResourceKey<Level> dimension`, `UUID teamId`, `ChunkSyncInfo chunk` | → `onChunksUpdated(dim, teamId, List.of(chunk))` |
| `SendManyChunksPayload` (`send_many_chunks`) | S2C | `ResourceKey<Level> dimension`, `UUID teamId` (NIL = unclaimed/hidden), `List<ChunkSyncInfo> chunks` | → `onChunksUpdated` |
| `LoadedChunkViewPayload` (`loaded_chunk_view`) | S2C | `ResourceKey<Level> dimension`, `Long2IntMap chunks` (`LOADED = 1`, `FORCE_LOADED = 2`) | → `onLoadedChunkView` |
| `PlayerDeathPayload` (`player_death`) | S2C | `GlobalPos pos`, `int number` | → `onPlayerDeath` |
| `PlayerVisibilityPayload` (`player_visibility`) | S2C | `List<UUID> uuids` | → `onPlayerVisibility`; server helpers `syncToLevel/syncToAll/syncToPlayers` |
| `SendPlayerPositionPayload` (`send_player_position`) | S2C | `ResolvableProfile profile`, `Optional<BlockPos> pos` (empty = stop) | → `onTrackedPlayerPosition` |
| `SyncRXPayload` (`sync_rx`) | S2C | `RegionSyncKey key`, `int offset`, `int total`, `byte[] data` | reassembled by `PartialPackets.REGION_RX` → `onRegionDataReceived` |
| `AddWaypointPayload` (`add_waypoint`) | S2C | `String name`, `GlobalPos position`, `int color` (RGB), `boolean useGui` | → `onAddWaypoint` |
| `ChunkChangeResponsePayload` (`chunk_change_response`) | S2C | `int totalChunks`, `int changedChunks`, `Map<String,Integer> problems` (result id → count) | → `onChunkChangeResponse` |
| `OpenClaimGuiPayload` (`open_claim_gui`) | S2C | `UUID teamId` | → `onOpenClaimGui` |

Shared data types: `data.ChunkSyncInfo(int x, int z, boolean claimed, int relativeTimeClaimed, boolean forceLoaded, int relativeTimeForceLoaded, boolean expires, int relativeForceLoadExpiryTime)` (times in seconds relative to "now"; `getDateInfo(isClaimed, now)` → `ChunkSyncInfo.DateInfo(claimed, forceLoaded, expiry)`, `DateInfo.NONE`); `net.RegionSyncKey(ResourceKey<Level> dim, int x, int z, int random)`; `net.PartialPackets` (`MAX_PART = 30000`, `REGION_TX`, `REGION_RX`, `write/read/clear`).

## 3. `dev.penguteams.claims.client.ClaimsClientHooks` (static bridge from payloads to the client)

| Method | Meaning |
|---|---|
| `onLoginData(UUID serverId)` | login: choose the map cache folder `local/penguteams/data/<serverId>/`, reset client claim/map state |
| `onGeneralData(GeneralChunkData)` | the local team's claimed / force-loaded counts and limits |
| `onChunksUpdated(ResourceKey<Level>, UUID teamId, List<ChunkSyncInfo>)` | claim state of chunks in a dimension (`teamId` NIL = unclaimed or hidden); update the map, then post `ClaimsUpdatedFromServerEvent` |
| `onLoadedChunkView(ResourceKey<Level>, Long2IntMap)` | admin loaded-chunk overlay; an empty map clears it |
| `onPlayerDeath(GlobalPos, int deathNumber)` | create a death waypoint if enabled |
| `onPlayerVisibility(List<UUID>)` | replaces the set of players the local player may see on the map |
| `onTrackedPlayerPosition(GameProfile, @Nullable BlockPos)` | long-range tracked player position; null = stop tracking |
| `onRegionDataReceived(RegionSyncKey, byte[])` | a complete map region shared by an ally |
| `onAddWaypoint(String, GlobalPos, int color, boolean useGui)` | add a waypoint, or open the add-waypoint screen prefilled when `useGui` |
| `onChunkChangeResponse(int total, int changed, Map<String,Integer>)` | result of a claim-screen request (problem ids are translation keys) |
| `onOpenClaimGui(UUID teamId)` | open the claim screen acting as that team (`penguteams.teams.team_not_found` if unknown) |
| `boolean skipBlockForMapHeight(BlockState)` | map height scan: treat this non-air block as transparent (may run on the map worker thread); default false |

`ClaimsClient.init(IEventBus modBus)` is the client entry: it registers the client config (`config/penguteams-map-client.snbt`), key mappings, screens and renderers, and calls `ClaimsAPI._initClient`. The hook bodies live in `ClientHooksImpl`, so `ClaimsClientHooks` itself never touches client-only classes.

## 4. Server behaviour summary

- Data: `<world>/penguteams/claims/<teamUUID>.snbt` (`max_claim_chunks`, `max_force_load_chunks`, `extra_*`, `last_login_time`, `chunks`, `member_data`, `prevented_access`, `trusted`); client map and waypoint cache under `local/penguteams/data/<server id>/`.
- Config: `<world>/serverconfig/penguteams-claims.snbt` (`ClaimsWorldConfig`; defaults in `config/penguteams-claims.snbt`), group prefix `penguteams.claims.config.server`.
- Permission nodes: `penguteams.claims.max_claimed`, `penguteams.claims.max_force_loaded`, `penguteams.claims.chunk_load_offline`, `penguteams.claims.no_wilderness`. Game stage `penguteams_mapping`.
- Force loading: a NeoForge `TicketController` (`ForceLoading`), tickets owned by the team UUID, always ticking.
- Commands: `/penguteams claims …` (`ClaimsCommands`; full table in the README), including the trust commands in `TrustCommands`
  (`trust`, `containertrust`, `accesstrust`, `permissiontrust`, `untrust <player>|all`, `trustlist`, `abandonallclaims [confirm]`,
  `claimslist [<team>]`, `ignoreclaims`). With the server config `short_commands` (default true) the same commands, plus `/claim`
  (= `claims claim`) and `/abandonclaim` (= `claims unclaim`), also exist at top level; they are registered behind a requirement on
  that setting (commands are registered before the per-world config loads, and a config change resends the command trees) and
  skipped when another mod already owns the name. Trust commands act on the team owning the chunk the player stands in, else the
  player's own team; allowed for its owner / officers, `MANAGER`-trusted players and ops. The rules and the actions themselves are
  in `ClaimActions` (`authority`, `checkGrant`, `checkManage`, `grant`, `revoke`, `revokeAll`, `canViewTrust`, `abandonAll`,
  `claimCounts`), shared with the web panel's `TrustApi`.
- Mixins (`penguteams-claims.mixins.json`): `ChunkMapMixin` (spawning in force-loaded claims), `FireBlockMixin`, `FlowingFluidMixin`, `PistonBaseBlockMixin` (border protections), `ItemFrameMixin`, `ArmorStandMixin`, `VehicleEntityMixin` (entity damage), plus client mixins. Access transformer lines: `at-parts/claims.cfg`.
