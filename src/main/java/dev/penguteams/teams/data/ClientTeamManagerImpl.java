package dev.penguteams.teams.data;

import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.client.ClientTeamManager;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Client-side team manager. It contains no client classes itself (the local player id is passed in by the
 * client package), but only the client creates instances.
 */
public class ClientTeamManagerImpl implements ClientTeamManager {
    @Nullable
    private static volatile ClientTeamManagerImpl INSTANCE;

    private final UUID managerId;
    private final Map<UUID, ClientTeam> teamMap = new LinkedHashMap<>();
    private final Map<UUID, KnownClientPlayer> knownPlayers = new LinkedHashMap<>();
    private boolean valid = true;
    @Nullable
    private ClientTeam selfTeam;
    @Nullable
    private KnownClientPlayer selfKnownPlayer;

    private ClientTeamManagerImpl(UUID managerId) {
        this.managerId = managerId;
    }

    @Nullable
    public static ClientTeamManagerImpl getInstance() {
        return INSTANCE;
    }

    public static void ifPresent(Consumer<ClientTeamManagerImpl> action) {
        ClientTeamManagerImpl mgr = INSTANCE;
        if (mgr != null) {
            action.accept(mgr);
        }
    }

    /** Client disconnected: forget everything. */
    public static void reset() {
        ClientTeamManagerImpl mgr = INSTANCE;
        if (mgr != null) {
            mgr.invalidate();
        }
        INSTANCE = null;
    }

    /**
     * Applies a team sync. A full sync replaces the whole manager; a delta sync inserts, replaces or
     * removes the contained teams in the existing one.
     */
    public static void syncFromServer(UUID managerId, List<ClientTeam> teams, List<KnownClientPlayer> players, UUID selfTeamId, boolean fullSync, UUID localPlayerId) {
        ClientTeamManagerImpl current = INSTANCE;
        if (fullSync || current == null) {
            ClientTeamManagerImpl fresh = new ClientTeamManagerImpl(managerId);
            for (ClientTeam t : teams) {
                if (!t.toBeRemoved()) {
                    fresh.teamMap.put(t.getId(), t);
                }
            }
            players.forEach(p -> fresh.knownPlayers.put(p.id(), p));
            fresh.initSelfDetails(selfTeamId, localPlayerId);
            if (current != null) {
                current.invalidate();
            }
            INSTANCE = fresh;
            if (!fullSync) {
                TeamsModule.LOGGER.warn("Received a partial team sync before the full one");
            }
        } else {
            for (ClientTeam t : teams) {
                if (t.toBeRemoved()) {
                    current.teamMap.remove(t.getId());
                } else {
                    ClientTeam existing = current.teamMap.get(t.getId());
                    if (existing != null && existing != t) {
                        // keep the chat history the client already has for its own team
                        t.setMessageHistory(existing.getMessageHistory());
                    }
                    current.teamMap.put(t.getId(), t);
                }
            }
            players.forEach(p -> current.knownPlayers.put(p.id(), p));
            current.initSelfDetails(selfTeamId, localPlayerId);
        }
    }

    private void initSelfDetails(UUID selfTeamId, UUID localPlayerId) {
        selfTeam = teamMap.get(selfTeamId);
        selfKnownPlayer = knownPlayers.get(localPlayerId);
        if (selfKnownPlayer == null) {
            TeamsModule.LOGGER.error("Local player {} missing from the synced player list ({} entries); team features will not work properly",
                    localPlayerId, knownPlayers.size());
        }
    }

    private void invalidate() {
        teamMap.clear();
        valid = false;
    }

    @Override
    public UUID getManagerId() {
        return managerId;
    }

    @Override
    public boolean isValid() {
        return valid;
    }

    @Override
    public Collection<KnownClientPlayer> knownClientPlayers() {
        return Collections.unmodifiableCollection(knownPlayers.values());
    }

    @Override
    public Collection<Team> getTeams() {
        return Collections.unmodifiableCollection(teamMap.values());
    }

    @Override
    public Optional<Team> getTeamByID(UUID teamId) {
        return Optional.ofNullable(teamMap.get(teamId));
    }

    public Optional<ClientTeam> getTeam(UUID teamId) {
        return Optional.ofNullable(teamMap.get(teamId));
    }

    @Override
    public Optional<Team> getTeamForPlayer(Player player) {
        return getKnownPlayer(player.getUUID()).flatMap(kcp -> getTeamByID(kcp.teamId()));
    }

    @Override
    public ClientTeam selfTeam() {
        return selfTeam;
    }

    @Override
    public KnownClientPlayer self() {
        return selfKnownPlayer;
    }

    @Override
    public Optional<KnownClientPlayer> getKnownPlayer(UUID playerId) {
        return Optional.ofNullable(knownPlayers.get(playerId));
    }

    @Override
    public Component formatName(@Nullable UUID playerId) {
        if (playerId == null || playerId.equals(Util.NIL_UUID)) {
            return Component.literal("System").withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        KnownClientPlayer p = knownPlayers.get(playerId);
        return Component.literal(p == null ? "Unknown" : p.name()).withStyle(ChatFormatting.YELLOW);
    }

    /** Presence update (login/logout/rename/team change) of one player. */
    public void updatePresence(KnownClientPlayer player, UUID localPlayerId) {
        knownPlayers.put(player.id(), player);
        if (player.id().equals(localPlayerId)) {
            selfKnownPlayer = player;
        }
    }
}
