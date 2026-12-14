package dev.penguteams.teams.data;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.api.event.PlayerLoggedInAfterTeamEvent;
import dev.penguteams.teams.api.event.TeamEvent;
import dev.penguteams.teams.api.event.TeamManagerEvent;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.net.SyncMessageHistoryPayload;
import dev.penguteams.teams.net.SyncTeamsPayload;
import dev.penguteams.teams.net.ToggleChatResponsePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Server team registry. Data layout:
 * <pre>
 * &lt;world&gt;/penguteams/teams/teams.snbt            {id, extra, chat_redirected:[uuid...]}
 * &lt;world&gt;/penguteams/teams/{player,party,server}/&lt;team uuid&gt;.snbt
 * &lt;world&gt;/penguteams/teams/deleted/&lt;team uuid&gt;.snbt  (files of disbanded/deleted teams)
 * </pre>
 */
public class TeamManagerImpl implements TeamManager {
    public static final LevelResource FOLDER_NAME = new LevelResource("penguteams/teams");

    @Nullable
    public static TeamManagerImpl INSTANCE;

    private final MinecraftServer server;
    private UUID id;
    private boolean shouldSave;
    private final Map<UUID, PlayerTeam> knownPlayers = new LinkedHashMap<>();
    private final Map<UUID, AbstractTeam> teamMap = new LinkedHashMap<>();
    private final Set<UUID> chatRedirected = new LinkedHashSet<>();
    @Nullable
    private Map<String, Team> nameMap;
    private CompoundTag extraData = new CompoundTag();

    public TeamManagerImpl(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public MinecraftServer getServer() {
        return server;
    }

    @Override
    public UUID getId() {
        if (id == null) {
            id = UUID.randomUUID();
            shouldSave = true;
        }
        return id;
    }

    @Override
    public Map<UUID, ? extends Team> getKnownPlayerTeams() {
        return Collections.unmodifiableMap(knownPlayers);
    }

    @Override
    public Collection<Team> getTeams() {
        return Collections.unmodifiableCollection(teamMap.values());
    }

    void invalidateNameMap() {
        nameMap = null;
    }

    public Map<String, Team> getTeamNameMap() {
        Map<String, Team> map = nameMap;
        if (map == null) {
            map = new HashMap<>();
            for (AbstractTeam team : teamMap.values()) {
                map.put(team.getShortName(), team);
            }
            nameMap = map;
        }
        return map;
    }

    @Override
    public Optional<Team> getTeamByID(UUID teamId) {
        return Optional.ofNullable(teamMap.get(teamId));
    }

    @Override
    public Optional<Team> getTeamByName(String name) {
        return Optional.ofNullable(getTeamNameMap().get(name));
    }

    @Override
    public Optional<Team> getPlayerTeamForPlayerID(UUID uuid) {
        return Optional.ofNullable(knownPlayers.get(uuid));
    }

    @Nullable
    public PlayerTeam getPersonalTeamForPlayerID(UUID uuid) {
        return knownPlayers.get(uuid);
    }

    @Override
    public Optional<Team> getTeamForPlayerID(UUID uuid) {
        PlayerTeam t = knownPlayers.get(uuid);
        return t == null ? Optional.empty() : Optional.of(t.getEffectiveTeam());
    }

    @Override
    public Optional<Team> getTeamForPlayer(ServerPlayer player) {
        return getTeamForPlayerID(player.getUUID());
    }

    @Override
    public boolean arePlayersInSameTeam(UUID id1, UUID id2) {
        Optional<Team> a = getTeamForPlayerID(id1);
        Optional<Team> b = getTeamForPlayerID(id2);
        return a.isPresent() && b.isPresent() && a.get().getId().equals(b.get().getId());
    }

    @Override
    public CompoundTag getExtraData() {
        return extraData;
    }

    @Override
    public void markDirty() {
        shouldSave = true;
        nameMap = null;
    }

    // ---------------------------------------------------------------- persistence

    public void load() {
        id = null;
        Path dir = server.getWorldPath(FOLDER_NAME);
        if (!Files.isDirectory(dir)) {
            return;
        }
        SNBTCompoundTag main = SNBT.read(dir.resolve("teams.snbt"));
        if (main != null) {
            if (main.contains("id")) {
                try {
                    id = UUID.fromString(main.getString("id"));
                } catch (IllegalArgumentException ex) {
                    TeamsModule.LOGGER.error("Invalid team manager id '{}' in teams.snbt", main.getString("id"));
                }
            }
            extraData = main.getCompound("extra");
            NeoForge.EVENT_BUS.post(new TeamManagerEvent.Loaded(this));
            chatRedirected.clear();
            for (Tag t : main.getList("chat_redirected", Tag.TAG_STRING)) {
                try {
                    chatRedirected.add(UUID.fromString(t.getAsString()));
                } catch (IllegalArgumentException ex) {
                    TeamsModule.LOGGER.error("Ignoring invalid uuid '{}' in chat_redirected", t.getAsString());
                }
            }
        }
        for (TeamType type : TeamType.values()) {
            Path typeDir = dir.resolve(type.getSerializedName());
            if (!Files.isDirectory(typeDir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(typeDir)) {
                files.filter(p -> p.getFileName().toString().endsWith(".snbt")).sorted().forEach(file -> loadTeamFile(type, file));
            } catch (IOException ex) {
                TeamsModule.LOGGER.error("Could not list {}: {}", typeDir, ex.getMessage());
            }
        }
        for (AbstractTeam team : teamMap.values()) {
            if (team instanceof PlayerTeam pt) {
                knownPlayers.put(pt.getId(), pt);
            }
        }
        for (AbstractTeam team : teamMap.values()) {
            if (team instanceof PartyTeam party) {
                for (UUID member : party.getMembers()) {
                    PlayerTeam pt = knownPlayers.get(member);
                    if (pt != null) {
                        pt.setEffectiveTeam(party);
                    }
                }
            }
        }
        TeamsModule.LOGGER.info("Loaded team data: {} known players, {} teams in total", knownPlayers.size(), teamMap.size());
    }

    private void loadTeamFile(TeamType type, Path file) {
        SNBTCompoundTag tag = SNBT.read(file);
        if (tag == null) {
            return;
        }
        UUID teamId = null;
        try {
            teamId = UUID.fromString(tag.getString("id"));
            AbstractTeam team = type.createTeam(this, teamId);
            teamMap.put(teamId, team);
            team.deserializeNBT(tag, server.registryAccess());
        } catch (RuntimeException ex) {
            // a half-read team would be saved over its file: drop it and keep the file for fixing by hand
            if (teamId != null) {
                teamMap.remove(teamId);
            }
            TeamsModule.LOGGER.error("Could not load team file {}", file, ex);
            SNBT.keepBrokenCopy(file);
        }
    }

    @Override
    public void saveNow() {
        Path dir = server.getWorldPath(FOLDER_NAME);
        if (!Files.exists(dir)) {
            tryCreateDir(dir);
            for (TeamType type : TeamType.values()) {
                tryCreateDir(dir.resolve(type.getSerializedName()));
            }
        }
        if (shouldSave) {
            shouldSave = false;
            NeoForge.EVENT_BUS.post(new TeamManagerEvent.Saved(this));
            if (!SNBT.write(dir.resolve("teams.snbt"), serializeNBT())) {
                shouldSave = true; // try again on the next save instead of dropping the changes
            }
        }
        for (AbstractTeam team : teamMap.values()) {
            team.saveIfNeeded(dir, server.registryAccess());
        }
    }

    private static void tryCreateDir(Path path) {
        try {
            Files.createDirectories(path);
        } catch (IOException ex) {
            TeamsModule.LOGGER.error("Could not create {}: {}", path, ex.getMessage());
        }
    }

    public SNBTCompoundTag serializeNBT() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        tag.putString("id", getId().toString());
        tag.put("extra", extraData);
        ListTag redirected = new ListTag();
        chatRedirected.forEach(u -> redirected.add(StringTag.valueOf(u.toString())));
        tag.put("chat_redirected", redirected);
        return tag;
    }

    void deleteTeam(AbstractTeam team) {
        if (team instanceof PartyTeam deleted) {
            PartyWars.forget(deleted);
        }
        teamMap.remove(team.getId());
        for (Team t : teamMap.values()) {
            if (t instanceof PartyTeam party) {
                party.forgetTeam(team.getId());
            }
        }
        markDirty();
        saveNow();
        moveToDeleted(team.getId() + ".snbt", team.getType().getSerializedName());
    }

    private void moveToDeleted(String fileName, String subFolder) {
        Path root = server.getWorldPath(FOLDER_NAME);
        Path deletedDir = root.resolve("deleted");
        Path file = root.resolve(subFolder).resolve(fileName);
        try {
            Files.createDirectories(deletedDir);
            Files.move(file, deletedDir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            TeamsModule.LOGGER.error("Could not move {} to {}: {}", file, deletedDir, ex.getMessage());
            try {
                Files.deleteIfExists(file);
            } catch (IOException ex2) {
                TeamsModule.LOGGER.error("Could not delete {}: {}", file, ex2.getMessage());
            }
        }
    }

    // ---------------------------------------------------------------- players

    private PlayerTeam createPlayerTeam(UUID playerId, String playerName) {
        PlayerTeam team = new PlayerTeam(this, playerId);
        team.setPlayerName(playerName);
        team.setProperty(TeamProperties.DISPLAY_NAME, playerName);
        team.setProperty(TeamProperties.COLOR, TeamUtils.randomColor());
        team.addMember(playerId, TeamRank.OWNER);
        return team;
    }

    /** Called when a player logs in. */
    public void playerLoggedIn(@Nullable ServerPlayer player, UUID playerId, String name) {
        PlayerTeam team = knownPlayers.get(playerId);
        boolean syncToAll = false;
        if (team == null) {
            TeamsModule.LOGGER.debug("Creating player team for {} ({})", name, playerId);
            team = createPlayerTeam(playerId, name);
            teamMap.put(playerId, team);
            knownPlayers.put(playerId, team);
            team.onCreated(player, playerId);
            syncToAll = true;
            team.onPlayerChangeTeam(null, playerId, player, false);
        } else if (!team.getPlayerName().equals(name)) {
            TeamsModule.LOGGER.debug("Player {} renamed: {} -> {}", playerId, team.getPlayerName(), name);
            team.setPlayerName(name);
            team.markDirty();
            markDirty();
            syncToAll = true;
        }
        team.setOnline(true);
        if (player != null) {
            syncAllToPlayer(player, team.getEffectiveTeam());
        }
        if (syncToAll) {
            syncToAll(team.getEffectiveTeam());
        }
        team.updatePresence();
        if (player != null) {
            NeoForge.EVENT_BUS.post(new PlayerLoggedInAfterTeamEvent(team.getEffectiveTeam(), player));
        }
    }

    public void playerLoggedOut(ServerPlayer player) {
        PlayerTeam team = knownPlayers.get(player.getUUID());
        if (team != null) {
            team.setOnline(false);
            team.updatePresence();
        }
    }

    @Override
    public Component getPlayerName(@Nullable UUID playerId) {
        if (playerId == null || playerId.equals(Util.NIL_UUID)) {
            return Component.literal("System").withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        PlayerTeam team = knownPlayers.get(playerId);
        return Component.literal(team == null ? "Unknown" : team.getPlayerName()).withStyle(ChatFormatting.YELLOW);
    }

    @Override
    public Optional<String> getPlayerNameString(UUID playerId) {
        PlayerTeam team = knownPlayers.get(playerId);
        return team == null ? Optional.empty() : Optional.of(team.getPlayerName());
    }

    @Override
    public boolean isPlayerOnline(UUID playerId) {
        PlayerTeam team = knownPlayers.get(playerId);
        return team != null && team.isOnline();
    }

    // ---------------------------------------------------------------- syncing

    /** Full sync on login: every team (own team with all properties), all known players, history, chat toggle. */
    public void syncAllToPlayer(ServerPlayer player, AbstractTeam selfTeam) {
        NetworkHelper.sendTo(player, buildSync(teamMap.values(), selfTeam.getId(), true));
        NetworkHelper.sendTo(player, SyncMessageHistoryPayload.forTeam(selfTeam));
        NetworkHelper.sendTo(player, new ToggleChatResponsePayload(isChatRedirected(player)));
        server.getPlayerList().sendPlayerPermissionLevel(player);
    }

    /**
     * Delta sync of the given teams to every online player. Teams no longer registered are sent as
     * removals. When more than one team is involved (a player changed team) message history is resent.
     */
    public void syncToAll(Team... teams) {
        if (teams.length == 0) {
            return;
        }
        List<AbstractTeam> list = new ArrayList<>();
        for (Team t : teams) {
            if (t instanceof AbstractTeam at) {
                list.add(at);
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Optional<Team> self = getTeamForPlayer(player);
            if (self.isPresent()) {
                NetworkHelper.sendTo(player, buildSync(list, self.get().getId(), false));
                if (teams.length > 1) {
                    NetworkHelper.sendTo(player, SyncMessageHistoryPayload.forTeam(self.get()));
                }
            }
        }
        for (AbstractTeam t : list) {
            NeoForge.EVENT_BUS.post(new TeamEvent.Updated(t));
        }
    }

    private SyncTeamsPayload buildSync(Collection<AbstractTeam> teams, UUID selfTeamId, boolean full) {
        List<ClientTeam> clientTeams = new ArrayList<>(teams.size());
        List<KnownClientPlayer> players = new ArrayList<>();
        for (AbstractTeam team : teams) {
            if (teamMap.containsKey(team.getId())) {
                clientTeams.add(ClientTeam.snapshot(team, team.getId().equals(selfTeamId)));
            } else {
                clientTeams.add(ClientTeam.removal(team));
            }
            if (team instanceof PlayerTeam pt) {
                players.add(pt.createClientPlayer());
            }
        }
        return new SyncTeamsPayload(getId(), clientTeams, players, selfTeamId, full);
    }

    // ---------------------------------------------------------------- creation

    @Override
    public Team createPartyTeam(ServerPlayer player, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException {
        return createParty(player.getUUID(), player, name, description, color);
    }

    public PartyTeam createParty(ServerPlayer player, String name) throws CommandSyntaxException {
        return createParty(player.getUUID(), player, name, null, null);
    }

    /** Creates a party owned by {@code playerId} (who must be in their player team). */
    public PartyTeam createParty(UUID playerId, @Nullable ServerPlayer player, String name, @Nullable String description, @Nullable Color4I color) throws CommandSyntaxException {
        if (player != null && !TeamUtils.canPlayerUseCommand(player, "penguteams.team.party.create")) {
            throw TeamArgument.NO_PERMISSION.create();
        }
        Team oldTeam = getTeamForPlayerID(playerId).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(playerId));
        if (!(oldTeam instanceof PlayerTeam playerTeam)) {
            throw TeamArgument.ALREADY_IN_PARTY.create();
        }
        PartyTeam party = new PartyTeam(this, UUID.randomUUID());
        party.owner = playerId;
        teamMap.put(party.getId(), party);
        party.setProperty(TeamProperties.DISPLAY_NAME, name.isBlank() ? TeamUtils.getDefaultPartyName(server, playerId, player) : name);
        party.setProperty(TeamProperties.COLOR, TeamUtils.randomColor());
        party.onCreated(player, playerId);
        if (description != null) {
            party.setProperty(TeamProperties.DESCRIPTION, description);
        }
        if (color != null) {
            party.setProperty(TeamProperties.COLOR, color);
        }
        party.copyExtraData(playerTeam);
        playerTeam.setEffectiveTeam(party);
        Component playerName = player != null ? player.getName() : Component.literal(getPlayerNameString(playerId).orElse(playerId.toString()));
        party.addMember(playerId, TeamRank.OWNER);
        party.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.message.joined", playerName).withStyle(ChatFormatting.YELLOW));
        party.markDirty();
        TeamsServerConfig.limitedLives().ifPresent(lives -> {
            party.setProperty(TeamProperties.LIVES_REMAINING, lives);
            party.sendMessage(Util.NIL_UUID, Component.translatable("penguteams.teams.message.limited_lives", lives, lives).withStyle(ChatFormatting.GOLD));
        });
        playerTeam.removeMember(playerId);
        playerTeam.markDirty();
        playerTeam.updatePresence();
        syncToAll(party, playerTeam);
        party.onPlayerChangeTeam(playerTeam, playerId, player, false);
        return party;
    }

    @Override
    public Team createServerTeam(CommandSourceStack source, String name, @Nullable String description, @Nullable Color4I color, @Nullable UUID teamUUID) throws CommandSyntaxException {
        if (name.length() < 3) {
            throw TeamArgument.NAME_TOO_SHORT.create();
        }
        if (teamUUID != null && teamMap.containsKey(teamUUID)) {
            throw TeamArgument.TEAM_ALREADY_EXISTS.create(teamUUID.toString());
        }
        ServerPlayer player = source.getPlayer();
        UUID creatorId = player == null ? Util.NIL_UUID : player.getUUID();
        ServerTeam team = new ServerTeam(this, Objects.requireNonNullElseGet(teamUUID, UUID::randomUUID));
        teamMap.put(team.getId(), team);
        team.setProperty(TeamProperties.DISPLAY_NAME, name);
        if (description != null) {
            team.setProperty(TeamProperties.DESCRIPTION, description);
        }
        if (color != null) {
            team.setProperty(TeamProperties.COLOR, color);
        }
        team.onCreated(player, creatorId);
        Component teamName = team.getName();
        source.sendSuccess(() -> Component.translatable("penguteams.teams.message.created_server_team", teamName), true);
        syncToAll(team);
        return team;
    }

    // ---------------------------------------------------------------- chat redirection

    @Override
    public void setChatRedirected(ServerPlayer player, boolean redirect) {
        boolean changed = redirect ? chatRedirected.add(player.getUUID()) : chatRedirected.remove(player.getUUID());
        if (changed) {
            NetworkHelper.sendTo(player, new ToggleChatResponsePayload(redirect));
            shouldSave = true;
        }
    }

    @Override
    public boolean isChatRedirected(ServerPlayer player) {
        return chatRedirected.contains(player.getUUID());
    }
}
