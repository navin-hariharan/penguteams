# Teams module: public API (`dev.penguteams.teams.api`)

Player, party and server teams, ranks, invitations, allies, team chat, team stages and limited lives.
The namespace for ids, properties and translation keys is `penguteams` (`TeamsAPI.MOD_ID`). All events are plain NeoForge `Event`s posted on **`NeoForge.EVENT_BUS`**
(none are cancellable). Server-side objects live only while a server runs (`ServerAboutToStart` → `ServerStopped`).

Imports used below: `Color4I` = `dev.penguteams.core.icon.Color4I`; `ConfigGroup`/`ConfigValue` =
`dev.penguteams.core.client.config.*` (only touched when building a client GUI).

## Entry point: `TeamsAPI`

```java
public final class TeamsAPI {
    public static final String MOD_ID = "penguteams";
    public static final String MOD_NAME = "Pengu's Teams";
    public static API api();                         // throws IllegalStateException before module init
    public static ResourceLocation rl(String path);  // penguteams:<path>

    public interface API {
        boolean isManagerLoaded();                   // server running and teams loaded
        TeamManager getManager();                    // server side; check isManagerLoaded() first
        boolean isClientManagerLoaded();
        ClientTeamManager getClientManager();        // client side, after first sync
        void addPartyCreationValidator(PartyCreationValidator validator);
        PartyCreationValidator.CreationResult validatePartyCreation(ServerPlayer player);
        TeamMessage createMessage(UUID sender, Component text);
    }
}
```

## `TeamManager` (server)

```java
MinecraftServer getServer();
UUID getId();                                   // world's team-data id (clients name their map folder after it)
Collection<Team> getTeams();                    // every live player, party and server team
Optional<Team> getTeamForPlayerID(UUID uuid);   // effective team (party if in one, else player team)
Optional<Team> getTeamForPlayer(ServerPlayer player);
Optional<Team> getPlayerTeamForPlayerID(UUID uuid); // personal team regardless of party
Optional<Team> getTeamByName(String teamName);  // Team#getShortName()
Optional<Team> getTeamByID(UUID teamId);
boolean arePlayersInSameTeam(UUID id1, UUID id2);
Map<UUID, ? extends Team> getKnownPlayerTeams(); // player uuid -> personal team, all players ever seen
CompoundTag getExtraData();  void markDirty();   // saved in teams.snbt
Team createPartyTeam(ServerPlayer player, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException;
Team createServerTeam(CommandSourceStack source, String name, @Nullable String description, @Nullable Color4I color, @Nullable UUID teamUUID) throws CommandSyntaxException;
default Team createServerTeam(CommandSourceStack source, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException;
void setChatRedirected(ServerPlayer player, boolean redirected);
boolean isChatRedirected(ServerPlayer player);
// helpers:
Component getPlayerName(@Nullable UUID id);      // styled; "System" for nil, "Unknown" if never seen
Optional<String> getPlayerNameString(UUID id);
boolean isPlayerOnline(UUID id);
void saveNow();                                  // writes dirty team files immediately
```

## `Team`

```java
UUID getId();  UUID getTeamId();                 // getTeamId: party id if a player team's player is in a party
String getShortName();                           // "<sanitised name>#<first 8 id chars>", unique
UUID getOwner();                                 // Util.NIL_UUID for player and server teams
TeamPropertyCollection getProperties();
<T> T getProperty(TeamProperty<T> property);
<T> void setProperty(TeamProperty<T> property, T value);   // marks dirty; no event, no sync
default boolean isPlayerTeam(); isPartyTeam(); isServerTeam(); isClientTeam();
List<TeamMessage> getMessageHistory();
TeamRank getRankForPlayer(UUID playerId);
Component getName();  Component getColoredName();          // click runs /penguteams team info <short name>
void sendMessage(UUID senderId, String message);           // URLs become links; posts TeamMessageEvent
void sendMessage(UUID senderId, Component message);
List<Component> getTeamInfo();
Map<UUID, TeamRank> getPlayersByRank(TeamRank minRank);
Set<UUID> getMembers();                                    // rank MEMBER or better
String getTypeTranslationKey();                            // penguteams.teams.team_type.<player|party|server>
CompoundTag getExtraData();  void markDirty();
Collection<ServerPlayer> getOnlineMembers();
boolean isValid();                                         // false once disbanded/deleted
Team createParty(String description, @Nullable Color4I color); // player teams only (server)
<T> void syncOnePropertyToAll(MinecraftServer server, TeamProperty<T> property, T value); // only if syncToAll()
<T> void syncOnePropertyToTeam(TeamProperty<T> property, T value);
// convenience defaults:
boolean isMember(UUID); isAllyOrBetter(UUID); isOfficerOrBetter(UUID); isInvited(UUID);
String getDisplayName(); String getDescription(); Color4I getColor(); boolean isFreeToJoin();
```

## `TeamRank`, `TeamMessage`, `PartyCreationValidator`, `TeamStagesHelper`

```java
enum TeamRank implements StringRepresentable { ENEMY(-100), NONE(0), ALLY(50), INVITED(75), MEMBER(100), OFFICER(500), OWNER(1000);
    NameMap<TeamRank> NAME_MAP; int getPower(); boolean isAtLeast(TeamRank);
    isEnemyOrWorse(); isNoneOrBetter(); isAllyOrBetter(); isInvitedOrBetter(); isMemberOrBetter(); isOfficerOrBetter(); isOwner();
    Component getDisplayName(); }        // icons: client-only TeamsClient.getRankIcon(TeamRank) -> Optional<Icon>

interface TeamMessage { UUID sender(); long date(); Component text(); }   // sender NIL = system

interface PartyCreationValidator {
    CreationResult SUCCESS, PASS;
    CreationResult validatePartyCreation(ServerPlayer player);
    record CreationResult(ResultStatus status, Component reason) { static CreationResult fail(Component); boolean isSuccess(); }
    enum ResultStatus { SUCCESS, PASS, FAILURE }
}

final class TeamStagesHelper {          // stages = hidden property penguteams:team_stages, synced to members
    static boolean addTeamStage(Team, String);      static int addTeamStages(Team, Collection<String>);
    static boolean removeTeamStage(Team, String);   static int removeTeamStages(Team, Collection<String>);
    static boolean hasTeamStage(Team, String);      static boolean hasTeamStage(Player, String); // either side
    static Collection<String> getStages(Team);
}
```

## Client (`api.client`)

```java
interface ClientTeamManager {
    UUID getManagerId(); boolean isValid();
    Collection<KnownClientPlayer> knownClientPlayers();
    Collection<Team> getTeams(); Optional<Team> getTeamByID(UUID); Optional<Team> getTeamForPlayer(Player);
    Team selfTeam(); KnownClientPlayer self();      // self() may be null if the server sent no entry
    Optional<KnownClientPlayer> getKnownPlayer(UUID); Component formatName(@Nullable UUID);
}
record KnownClientPlayer(UUID id, String name, boolean online, UUID teamId, GameProfile profile, CompoundTag extraData)
        implements Comparable<KnownClientPlayer> { boolean isInternalTeam(); boolean isOnlineAndNotInParty(); } // equality by id
```
Client teams carry only `syncToAll()` properties, except the local player's own team (all properties).

## Properties (`api.property`)

`TeamProperties` (all `penguteams:` ids):

| constant | type | default | flags |
|---|---|---|---|
| `DISPLAY_NAME` | `StringProperty` | "" (pattern `.{3,}`) | syncToAll |
| `DESCRIPTION` | `StringProperty` | "" | |
| `COLOR` | `ColorProperty` | white | syncToAll |
| `FREE_TO_JOIN` | `BooleanProperty` | false | |
| `MAX_MSG_HISTORY_SIZE` | `IntProperty` | 1000 | |
| `TEAM_STAGES` | `StringSetProperty` | empty | hidden, notPlayerEditable |
| `LIVES_REMAINING` | `IntProperty` | 0 (0..MAX) | hidden, notPlayerEditable |

Register your own via `TeamCollectPropertiesEvent#add(TeamProperty<?>)`.

```java
abstract class TeamProperty<T> {
    protected TeamProperty(ResourceLocation id, Supplier<T> def);  protected TeamProperty(ResourceLocation id, T def);
    abstract TeamPropertyType<T> getType(); ResourceLocation getId(); T getDefaultValue(); // fresh copy
    boolean isPlayerEditable(); TeamProperty<T> notPlayerEditable(); boolean isHidden(); TeamProperty<T> hidden();
    boolean shouldSyncToAll(); TeamProperty<T> syncToAll(); String getTranslationKey(String prefix);
    abstract Optional<T> fromString(String); abstract void write(RegistryFriendlyByteBuf);
    String toString(T); T copyValue(T); void writeValue(RegistryFriendlyByteBuf, T); T readValue(RegistryFriendlyByteBuf);
    Tag toNBT(T); Optional<T> fromNBT(Tag);
    @Nullable ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<T> value);   // client GUI only
    TeamPropertyValue<T> createDefaultValue(); createValueFromNetwork(RegistryFriendlyByteBuf); createValueFromNBT(Tag);
}
interface TeamPropertyCollection {
    <T> void forEach(BiConsumer<TeamProperty<T>, TeamPropertyValue<T>>); TeamPropertyCollection copy();
    TeamPropertyCollection copyIf(Predicate<TeamProperty<?>>); void updateFrom(TeamPropertyCollection);
    <T> T get(TeamProperty<T>); <T> void set(TeamProperty<T>, T); int size();
}
final class TeamPropertyValue<T> { TeamProperty<T> getProperty(); T getValue(); void setValue(T); TeamPropertyValue<T> copy(); }
```
Concrete types (constructors `(ResourceLocation id, <T or Supplier<T>> def[, extra])`): `BooleanProperty`, `IntProperty(.., min, max)`,
`DoubleProperty(.., min, max)`, `StringProperty(.., @Nullable Pattern)`, `ColorProperty`, `EnumProperty(id, def, List<String> values, Map<String,Component> names)` / `EnumProperty(id, NameMap<T>)`,
`PrivacyProperty` (`PrivacyMode` ALLIES/PRIVATE/PUBLIC), `BigIntegerProperty`, `StringListProperty`, `StringSetProperty`,
`StringMapProperty.ToInteger/ToBoolean/ToString(id, Map<String,X> def)`. `TeamPropertyType.register(ResourceLocation, FromNet<Y>)` adds a network type.

## Events (`api.event`, all on `NeoForge.EVENT_BUS`)

| event | getters | fired |
|---|---|---|
| `TeamManagerEvent.Created/Loaded/Saved/Destroyed` | `getManager()`, `getExtraData()` | manager lifecycle |
| `TeamEvent.Loaded/Saved/Deleted` | `getTeam()` | per team file |
| `TeamEvent.Updated` | `getTeam()` | after every team sync to clients (any change) |
| `TeamCreatedEvent` | `getTeam()`, `@Nullable getCreator()`, `getCreatorId()` | party/server team created |
| `TeamCollectPropertiesEvent` | `add(TeamProperty<?>)` | property collection |
| `TeamPropertiesChangedEvent` | `getTeam()`, `getPreviousProperties()` | server property change |
| `ClientTeamPropertiesChangedEvent` | `getTeam()`, `getOldProperties()` | client copy updated |
| `PlayerChangedTeamEvent` | `getTeam()`, `getPreviousTeam(): Optional<Team>`, `getPlayerId()`, `@Nullable getPlayer()` | join/leave/kick |
| `PlayerJoinedPartyTeamEvent` | `getTeam()`, `getPreviousTeam()`, `getPlayer()` | |
| `PlayerLeftPartyTeamEvent` | `getTeam()`, `getPlayerTeam()`, `getPlayerId()`, `@Nullable getPlayer()`, `getTeamDeleted()` | |
| `PlayerTransferredTeamOwnershipEvent` | `getTeam()`, `@Nullable getFrom()`, `@Nullable getTo()`, `getToProfile()` | |
| `PlayerLoggedInAfterTeamEvent` | `getTeam()`, `getPlayer()` | after login sync |
| `TeamAllyEvent.Add/.Remove` (base concrete) | `getTeam()`, `getPlayers()`, `isAdding()` | |
| `TeamInfoEvent` | `getTeam()`, `getSource()`, `add(Component)` | `/penguteams team info` |
| `TeamMessageEvent` | `getTeam()`, `getMessage(): TeamMessage` | every team chat line |

## Implementation hooks useful to other modules (`dev.penguteams.teams.data`, not stable API)

- `TeamManagerImpl.INSTANCE` (null when no server); `getTeamMap(): Map<UUID, AbstractTeam>`; `getPersonalTeamForPlayerID(UUID): PlayerTeam`; `syncToAll(Team...)`;
  `createParty(UUID playerId, @Nullable ServerPlayer player, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException`.
- `PartyTeam` actor-by-UUID overloads (for offline/web actors), all `throws CommandSyntaxException` except ally ones:
  `invite(UUID inviterId, Component inviterName, Collection<GameProfile>)`, `kick(UUID, Collection<GameProfile>)`, `promote(UUID, …)`, `demote(UUID, …)`,
  `addAlly(UUID, …)`, `removeAlly(UUID, …)`, `leave(UUID playerId)`, `join(@Nullable ServerPlayer, GameProfile)`, `isOwner(UUID)`.
- `AbstractTeam#settings(CommandSourceStack, TeamProperty<T>, String)`, `#declineInvitation(UUID, @Nullable CommandSourceStack)`, `#updatePropertiesFrom(TeamPropertyCollection)`.
- Server config `TeamsServerConfig.limitedLives(): OptionalInt`, `isPartyFull(int)`; file `penguteams-teams.snbt`, keys `limited_lives`, `max_party_size`.
- Data: `<world>/penguteams/teams/teams.snbt` and `<world>/penguteams/teams/{player,party,server}/<uuid>.snbt`.

## Ids
Command argument types `penguteams:team` and `penguteams:team_property`; payloads `penguteams:teams/*`; sidebar buttons
`penguteams:teams/my_team` and `penguteams:teams/team_lives`; custom click id `penguteams:open_gui` opens the My Team screen.
