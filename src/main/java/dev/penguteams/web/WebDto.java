package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.property.PrivacyMode;
import dev.penguteams.teams.api.property.PrivacyProperty;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.web.server.Json;
import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Builds the JSON shapes of docs/WEB_API.md. Server thread only. */
final class WebDto {
    private WebDto() {
    }

    static String type(Team t) {
        return t.isPartyTeam() ? "party" : t.isServerTeam() ? "server" : "player";
    }

    static String color(Team t) {
        return PropertyCodec.hex(t.getColor());
    }

    static String name(Team t) {
        String n = t.getDisplayName();
        return n == null || n.isEmpty() ? t.getShortName() : n;
    }

    /** {@code PlayerDTO}. */
    static JsonObject player(TeamManagerImpl tm, UUID id) {
        Team team = tm.getTeamForPlayerID(id).orElse(null);
        return Json.obj("uuid", id, "name", WebGame.playerName(id), "online", tm.isPlayerOnline(id),
                "teamId", team == null ? null : team.getId(),
                "teamName", team == null ? null : name(team),
                "teamColor", team == null ? null : color(team));
    }

    /** {@code TeamRefDTO}. */
    static JsonObject teamRef(Team t) {
        return Json.obj("id", t.getId(), "name", name(t), "color", color(t), "type", type(t), "memberCount", t.getMembers().size());
    }

    static JsonObject person(TeamManagerImpl tm, UUID id) {
        return Json.obj("uuid", id, "name", WebGame.playerName(id), "online", tm.isPlayerOnline(id));
    }

    /** May the viewer edit this team's settings (officer or better, or a panel admin)? */
    static boolean canEditProperties(Team t, WebActor viewer) {
        return viewer.admin() || t.getRankForPlayer(viewer.id()).isOfficerOrBetter();
    }

    /** {@code TeamDTO}. */
    static JsonObject team(Team t, WebActor viewer) {
        TeamManagerImpl tm = WebGame.teams();
        UUID owner = t.isPlayerTeam() ? t.getId() : t.getOwner();
        TeamRank myRank = t.getRankForPlayer(viewer.id());

        JsonArray members = new JsonArray();
        JsonArray allies = new JsonArray();
        JsonArray invited = new JsonArray();
        List<Map.Entry<UUID, TeamRank>> ranks = new ArrayList<>(t.getPlayersByRank(TeamRank.NONE).entrySet());
        ranks.sort(Comparator.comparingInt((Map.Entry<UUID, TeamRank> e) -> -e.getValue().getPower())
                .thenComparing(e -> WebGame.playerName(e.getKey()).toLowerCase(Locale.ROOT)));
        for (Map.Entry<UUID, TeamRank> e : ranks) {
            TeamRank r = t.getRankForPlayer(e.getKey());
            if (r.isMemberOrBetter()) {
                JsonObject m = person(tm, e.getKey());
                m.addProperty("rank", r.getSerializedName());
                members.add(m);
            } else if (r == TeamRank.ALLY) {
                allies.add(person(tm, e.getKey()));
            } else if (e.getValue() == TeamRank.INVITED) {
                invited.add(person(tm, e.getKey()));
            }
        }
        if (t.isPlayerTeam() && members.isEmpty()) {
            JsonObject m = person(tm, t.getId());
            m.addProperty("rank", TeamRank.OWNER.getSerializedName());
            members.add(m);
        }

        JsonArray props = new JsonArray();
        boolean canEdit = canEditProperties(t, viewer);
        t.getProperties().forEach((prop, value) -> {
            if (!prop.isHidden()) {
                props.add(PropertyCodec.describe(prop, value.getValue(), canEdit));
            }
        });

        JsonObject claims = Json.obj("claimed", 0, "forceLoaded", 0, "maxClaims", 0, "maxForceLoads", 0);
        ClaimedChunkManagerImpl cm = WebGame.claims();
        if (cm != null) {
            ChunkTeamDataImpl data = cm.getOrCreateData(t);
            claims = claimsInfo(data);
        }

        int maxLives = TeamsServerConfig.limitedLives().orElse(0);
        JsonObject lives = Json.obj("enabled", t.isPartyTeam() && maxLives > 0,
                "remaining", t.isPartyTeam() ? t.getProperty(TeamProperties.LIVES_REMAINING) : 0, "max", maxLives);

        JsonObject o = Json.obj("id", t.getId(), "shortName", t.getShortName(), "type", type(t), "name", name(t),
                "description", t.getDescription(), "color", color(t), "freeToJoin", t.isFreeToJoin(),
                "owner", owner == null ? Util.NIL_UUID : owner, "myRank", myRank.getSerializedName(),
                "members", members, "allies", allies, "invited", invited, "properties", props,
                "claims", claims, "lives", lives);
        if (t instanceof dev.penguteams.teams.data.PartyTeam party) {
            o.add("alliances", alliances(tm, party, viewer));
            o.add("war", war(tm, party, viewer));
        }
        return o;
    }

    /** Current war, open declarations both ways and the limits; {@code canManage} for officers. */
    static JsonObject war(TeamManagerImpl tm, dev.penguteams.teams.data.PartyTeam party, WebActor viewer) {
        dev.penguteams.teams.data.PartyTeam enemy = dev.penguteams.teams.data.PartyWars.enemyOf(party);
        JsonArray incoming = new JsonArray();
        dev.penguteams.teams.data.PartyWars.declarationsAgainst(party).forEach((from, d) -> tm.getTeamByID(from).ifPresent(t -> {
            JsonObject r = teamRef(t);
            r.addProperty("minutes", d.minutes());
            r.addProperty("expires", d.expires());
            incoming.add(r);
        }));
        JsonArray outgoing = new JsonArray();
        dev.penguteams.teams.data.PartyWars.declarationsBy(party).forEach((to, d) -> tm.getTeamByID(to).ifPresent(t -> {
            JsonObject r = teamRef(t);
            r.addProperty("minutes", d.minutes());
            r.addProperty("expires", d.expires());
            outgoing.add(r);
        }));
        return Json.obj("enabled", TeamsServerConfig.WARS_ENABLED.get(),
                "enemy", enemy == null ? null : teamRef(enemy),
                "start", enemy == null ? 0L : party.getWarStart(), "end", enemy == null ? 0L : party.getWarEnd(),
                "incoming", incoming, "outgoing", outgoing,
                "canManage", party.getRankForPlayer(viewer.id()).isOfficerOrBetter(),
                "minMinutes", TeamsServerConfig.MIN_WAR_MINUTES.get(), "maxMinutes", Math.max(TeamsServerConfig.MIN_WAR_MINUTES.get(), TeamsServerConfig.MAX_WAR_MINUTES.get()));
    }

    /** Allied parties and pending requests both ways; {@code canManage} for officers / admins. */
    static JsonObject alliances(TeamManagerImpl tm, dev.penguteams.teams.data.PartyTeam party, WebActor viewer) {
        JsonArray allied = new JsonArray();
        JsonArray outgoing = new JsonArray();
        JsonArray incoming = new JsonArray();
        for (UUID id : party.getAlliedTeams()) {
            tm.getTeamByID(id).ifPresent(x -> allied.add(teamRef(x)));
        }
        for (UUID id : party.getAllianceRequests()) {
            tm.getTeamByID(id).ifPresent(x -> outgoing.add(teamRef(x)));
        }
        for (Team x : tm.getTeams()) {
            if (x instanceof dev.penguteams.teams.data.PartyTeam p && p.getAllianceRequests().contains(party.getId())) {
                incoming.add(teamRef(x));
            }
        }
        return Json.obj("allied", allied, "outgoing", outgoing, "incoming", incoming,
                "canManage", party.getRankForPlayer(viewer.id()).isOfficerOrBetter(),
                "max", TeamsServerConfig.MAX_ALLIANCES.get());
    }

    static JsonObject claimsInfo(ChunkTeamData data) {
        boolean server = data.getTeam().isServerTeam();
        return Json.obj("claimed", data.getClaimedChunks().size(), "forceLoaded", data.getForceLoadedChunks().size(),
                "maxClaims", server ? -1 : data.getMaxClaimChunks(), "maxForceLoads", server ? -1 : data.getMaxForceLoadChunks());
    }

    /**
     * Same decision as {@code ChunkTeamData#canPlayerUse} for a real (non-fake) player, but by UUID so it also
     * works while the viewer is offline.
     */
    static boolean canUse(ChunkTeamData data, UUID viewer, PrivacyProperty property) {
        PrivacyMode mode = data.getTeam().getProperty(property);
        if (mode == PrivacyMode.PUBLIC) {
            return true;
        }
        if (mode == PrivacyMode.ALLIES) {
            return data.isAlly(viewer);
        }
        return data.getTeam().getRankForPlayer(viewer).isMemberOrBetter();
    }

    static boolean canSeeClaims(ChunkTeamData data, WebActor viewer) {
        return viewer.admin() || canUse(data, viewer.id(), ChunkProperties.CLAIM_VISIBILITY);
    }

    /** own / ally / other, from the viewer's point of view. */
    static String relation(ChunkTeamData data, @Nullable Team viewerTeam, UUID viewer) {
        if (viewerTeam != null && data.getTeam().getId().equals(viewerTeam.getId()) || data.getTeam().getId().equals(viewer)) {
            return "own";
        }
        return data.isAlly(viewer) ? "ally" : "other";
    }
}
