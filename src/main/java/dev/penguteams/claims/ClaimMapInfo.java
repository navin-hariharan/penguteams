package dev.penguteams.claims;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.ClaimMapInfoPayload;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Tells clients (for JourneyMap) the names of each team's claims and how the team relates to them (own, ally, other).
 * Changes are batched and sent once a second; a player gets everything at login.
 * <p>
 * Each claim is identified by one of its chunks (the one with the smallest x, then z): claims are connected areas, so
 * the client finds the claim of a drawn area by looking for that chunk.
 */
public final class ClaimMapInfo {
    public static final ClaimMapInfo INSTANCE = new ClaimMapInfo();

    private final Set<UUID> dirtyTeams = new LinkedHashSet<>();
    private final Set<UUID> dirtyPlayers = new HashSet<>();
    private boolean allDirty;
    private int tick;

    private ClaimMapInfo() {
    }

    public void teamChanged(UUID teamId) {
        dirtyTeams.add(teamId);
    }

    public void allChanged() {
        allDirty = true;
    }

    public void playerJoined(UUID playerId) {
        dirtyPlayers.add(playerId);
    }

    public void tick(MinecraftServer server) {
        if (++tick % 20 != 0 || (!allDirty && dirtyTeams.isEmpty() && dirtyPlayers.isEmpty())) {
            return;
        }
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null || !TeamsAPI.api().isManagerLoaded()) {
            return;
        }
        try {
            if (allDirty) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    sendAll(m, p);
                }
            } else {
                for (UUID teamId : dirtyTeams) {
                    Team team = TeamsAPI.api().getManager().getTeamByID(teamId).orElse(null);
                    ChunkTeamDataImpl data = team == null ? null : m.getDataIfLoaded(teamId);
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        if (dirtyPlayers.contains(p.getUUID())) {
                            continue;
                        }
                        send(p, teamId, data);
                    }
                }
                for (UUID id : dirtyPlayers) {
                    ServerPlayer p = server.getPlayerList().getPlayer(id);
                    if (p != null) {
                        sendAll(m, p);
                    }
                }
            }
        } catch (RuntimeException ex) {
            ClaimsModule.LOGGER.warn("Could not send claim names to players", ex);
        } finally {
            allDirty = false;
            dirtyTeams.clear();
            dirtyPlayers.clear();
        }
    }

    private void sendAll(ClaimedChunkManagerImpl m, ServerPlayer p) {
        for (Team team : TeamsAPI.api().getManager().getTeams()) {
            ChunkTeamDataImpl data = m.getDataIfLoaded(team.getId());
            if (data != null && !data.getClaimedChunks().isEmpty()) {
                send(p, team.getId(), data);
            }
        }
    }

    /** {@code data} null or without claims (or hidden from {@code p}) clears what the client knows about the team. */
    private static void send(ServerPlayer p, UUID teamId, ChunkTeamDataImpl data) {
        JsonObject o = new JsonObject();
        o.addProperty("team", teamId.toString());
        JsonArray claims = new JsonArray();
        if (data != null && data.canPlayerUse(p, ChunkProperties.CLAIM_VISIBILITY)) {
            o.addProperty("relation", relation(data.getTeam(), p));
            for (ClaimRegion r : data.getRegions()) {
                ClaimedChunkImpl first = null;
                for (ClaimedChunkImpl c : r.getChunks()) {
                    if (first == null || c.getPos().x() < first.getPos().x() || (c.getPos().x() == first.getPos().x() && c.getPos().z() < first.getPos().z())) {
                        first = c;
                    }
                }
                if (first == null) {
                    continue;
                }
                JsonObject c = new JsonObject();
                c.addProperty("dim", r.getDimension().location().toString());
                c.addProperty("x", first.getPos().x());
                c.addProperty("z", first.getPos().z());
                c.addProperty("name", r.getName());
                if (r.hasColor()) {
                    // own colour: the client needs every chunk of the claim to paint it
                    c.addProperty("color", r.getColor());
                    JsonArray cells = new JsonArray();
                    for (ClaimedChunkImpl ch : r.getChunks()) {
                        cells.add(ch.getPos().x());
                        cells.add(ch.getPos().z());
                    }
                    c.add("chunks", cells);
                }
                claims.add(c);
            }
        } else {
            o.addProperty("relation", "other");
        }
        o.add("claims", claims);
        NetworkHelper.sendTo(p, new ClaimMapInfoPayload(o.toString()));
    }

    private static String relation(Team team, ServerPlayer p) {
        UUID id = p.getUUID();
        if (team.isMember(id)) {
            return "own";
        }
        Team mine = TeamsAPI.api().getManager().getTeamForPlayer(p).orElse(null);
        if (team.isPlayerTeam() && mine != null && mine.isMember(team.getId())) {
            return "own"; // a party member's personal claims
        }
        if (team.getRankForPlayer(id) == TeamRank.ALLY) {
            return "ally";
        }
        return "other";
    }
}
