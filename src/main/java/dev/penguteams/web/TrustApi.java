package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.ClaimActions;
import dev.penguteams.claims.ClaimActions.Authority;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.ApiRequest;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.RateLimiter;
import dev.penguteams.web.server.Router;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Per-player trust in a team's claims and the claim-list actions ({@code /trust}, {@code /untrust},
 * {@code /trustlist}, {@code /claimslist}, {@code /abandonallclaims}). All rules, messages, notifications and logging
 * come from {@link ClaimActions}, the same code the commands use; the team is chosen explicitly instead of by the
 * chunk the player stands in.
 */
final class TrustApi {
    private static final Router.Access S = Router.Access.SESSION;
    /** Changes per session and minute (each change may message an online player). */
    private static final RateLimiter LIMITER = new RateLimiter(30, 60_000L);
    private static final int MAX_NAME = 64;

    private TrustApi() {
    }

    static void register(Router r) {
        r.get("/api/trust/teams", S, TrustApi::teams);
        r.get("/api/teams/{id}/trust", S, TrustApi::list);
        r.post("/api/teams/{id}/trust", S, TrustApi::grant);
        r.post("/api/teams/{id}/trust/remove", S, TrustApi::revoke);
        r.post("/api/teams/{id}/trust/clear", S, TrustApi::revokeAll);
        r.get("/api/teams/{id}/claims/summary", S, TrustApi::summary);
        r.post("/api/teams/{id}/claims/abandon-all", S, TrustApi::abandonAll);
    }

    static void prune() {
        LIMITER.prune();
    }

    private static void limit(ApiRequest req) {
        if (!LIMITER.tryAcquire(req.session().key())) {
            throw new ApiException(429, "too many requests, slow down");
        }
    }

    /** Op level 2 (as for the commands) or a web panel admin. */
    private static boolean operator(WebActor viewer) {
        return viewer.admin() || viewer.permissionLevel() >= Commands.LEVEL_GAMEMASTERS;
    }

    private static ChunkTeamDataImpl data(Team team) {
        return WebGame.requireClaims().getOrCreateData(team);
    }

    // ---------------------------------------------------------------- DTOs

    private static JsonObject teamInfo(ChunkTeamDataImpl data, WebActor viewer) {
        Authority authority = ClaimActions.authority(data, viewer.id(), operator(viewer));
        TrustLevel mine = data.getTrustLevel(viewer.id());
        JsonObject o = WebDto.teamRef(data.getTeam());
        o.addProperty("myTrust", mine == null ? null : mine.getSerializedName());
        o.addProperty("canManage", authority.canManage());
        o.addProperty("canGrantManager", authority.canGrant(TrustLevel.MANAGER));
        return o;
    }

    private static JsonObject trustList(ChunkTeamDataImpl data, WebActor viewer) {
        TeamManagerImpl tm = WebGame.teams();
        Authority authority = ClaimActions.authority(data, viewer.id(), operator(viewer));
        List<TrustedPlayer> entries = new ArrayList<>(data.getTrustedPlayers().values());
        entries.sort(Comparator.comparingInt((TrustedPlayer e) -> -e.level().ordinal())
                .thenComparing(e -> ClaimActions.currentName(e).toLowerCase(Locale.ROOT)));
        JsonArray arr = new JsonArray();
        for (TrustedPlayer e : entries) {
            arr.add(Json.obj("uuid", e.id(), "name", ClaimActions.currentName(e), "online", tm.isPlayerOnline(e.id()),
                    "level", e.level().getSerializedName(), "editable", authority.canChange(e.level())));
        }
        JsonObject o = Json.obj("team", teamInfo(data, viewer), "trusted", arr);
        JsonArray levels = new JsonArray();
        for (TrustLevel l : TrustLevel.values()) {
            levels.add(Json.obj("id", l.getSerializedName(), "name", l.getDisplayName().getString(), "grantable", authority.canGrant(l)));
        }
        o.add("levels", levels);
        return o;
    }

    // ---------------------------------------------------------------- trust

    private static Object teams(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            ClaimedChunkManagerImpl cm = WebGame.requireClaims();
            JsonArray arr = new JsonArray();
            Team own = tm.getTeamForPlayerID(viewer.id()).orElse(null);
            if (own != null) {
                JsonObject o = teamInfo(cm.getOrCreateData(own), viewer);
                o.addProperty("own", true);
                arr.add(o);
            }
            for (Team t : TeamsApi.sortedTeams(tm)) {
                if (own != null && t.getId().equals(own.getId())) {
                    continue;
                }
                // admins may open any team; others the teams that trust them (only loaded data can hold trust in effect)
                ChunkTeamDataImpl d = viewer.admin() ? cm.getOrCreateData(t) : cm.getDataIfLoaded(t.getId());
                if (d != null && (viewer.admin() || d.getTrustLevel(viewer.id()) != null)) {
                    JsonObject o = teamInfo(d, viewer);
                    o.addProperty("own", false);
                    arr.add(o);
                }
            }
            return arr;
        });
    }

    private static ChunkTeamDataImpl viewable(MinecraftServer s, ApiRequest req, WebActor viewer) {
        Team team = WebGame.team(req.param("id"));
        ChunkTeamDataImpl data = data(team);
        if (!ClaimActions.canViewTrust(data, viewer.id(), operator(viewer))) {
            throw ApiException.forbidden(WebGame.tr("penguteams.claims.trustlist.no_permission", WebDto.name(team)));
        }
        return data;
    }

    private static Object list(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            return trustList(viewable(s, req, viewer), viewer);
        });
    }

    private static Object grant(ApiRequest req) {
        String playerArg = req.bodyString("player");
        String levelArg = req.bodyString("level");
        TrustLevel level = levelArg.isEmpty() ? null : TrustLevel.byName(levelArg);
        if (level == null) {
            throw ApiException.badRequest("level must be one of access, container, build, manager");
        }
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team team = WebGame.team(req.param("id"));
            ChunkTeamDataImpl data = data(team);
            Authority authority = ClaimActions.authority(data, viewer.id(), operator(viewer));
            ClaimActions.Outcome pre = ClaimActions.checkGrant(data, authority, level);
            if (pre != null) {
                return Json.refused(pre.message().getString());
            }
            Optional<GameProfile> target = playerArg.length() > MAX_NAME ? Optional.empty() : WebGame.findPlayer(s, playerArg);
            if (target.isEmpty()) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
            }
            return result(ClaimActions.grant(s, data, authority, viewer.profile(), named(target.get()), level), data, viewer);
        });
    }

    private static Object revoke(ApiRequest req) {
        String playerArg = req.bodyString("player");
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team team = WebGame.team(req.param("id"));
            ChunkTeamDataImpl data = data(team);
            Authority authority = ClaimActions.authority(data, viewer.id(), operator(viewer));
            ClaimActions.Outcome pre = ClaimActions.checkManage(data, authority);
            if (pre != null) {
                return Json.refused(pre.message().getString());
            }
            GameProfile target = playerArg.length() > MAX_NAME ? null : findTrusted(s, data, playerArg);
            if (target == null) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
            }
            return result(ClaimActions.revoke(s, data, authority, viewer.profile(), target), data, viewer);
        });
    }

    private static Object revokeAll(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ChunkTeamDataImpl data = data(WebGame.team(req.param("id")));
            Authority authority = ClaimActions.authority(data, viewer.id(), operator(viewer));
            return result(ClaimActions.revokeAll(s, data, authority, viewer.profile()), data, viewer);
        });
    }

    private static JsonObject result(ClaimActions.Outcome outcome, ChunkTeamDataImpl data, WebActor viewer) {
        if (!outcome.success()) {
            return Json.refused(outcome.message().getString());
        }
        String msg = outcome.message().getString();
        if (outcome.note() != null) {
            msg += "\n" + outcome.note().getString();
        }
        JsonObject o = Json.obj("ok", true, "message", msg, "count", outcome.count());
        o.add("trust", trustList(data, viewer));
        return o;
    }

    /** A profile with a usable name (a UUID lookup of a player without a stored name gives an empty one). */
    private static GameProfile named(GameProfile p) {
        String name = p.getName();
        return name == null || name.isEmpty() ? new GameProfile(p.getId(), WebGame.playerName(p.getId())) : p;
    }

    /** A trusted player by UUID or by current / stored name, else any known player (so the refusal names them). */
    @Nullable
    private static GameProfile findTrusted(MinecraftServer s, ChunkTeamDataImpl data, String arg) {
        if (arg.isEmpty()) {
            return null;
        }
        Map<UUID, TrustedPlayer> entries = data.getTrustedPlayers();
        UUID id = WebGame.parseUuid(arg);
        if (id != null && entries.containsKey(id)) {
            TrustedPlayer e = entries.get(id);
            return new GameProfile(e.id(), ClaimActions.currentName(e));
        }
        for (TrustedPlayer e : entries.values()) {
            if (ClaimActions.currentName(e).equalsIgnoreCase(arg) || e.name().equalsIgnoreCase(arg)) {
                return new GameProfile(e.id(), ClaimActions.currentName(e));
            }
        }
        return WebGame.findPlayer(s, arg).map(TrustApi::named).orElse(null);
    }

    // ---------------------------------------------------------------- claims

    /** Members (like /claimslist for the own team) and operators (any team). */
    private static ChunkTeamDataImpl ownClaims(ApiRequest req, WebActor viewer) {
        Team team = WebGame.team(req.param("id"));
        if (!team.isMember(viewer.id()) && !operator(viewer)) {
            throw ApiException.forbidden("members only");
        }
        return data(team);
    }

    private static Object summary(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ChunkTeamDataImpl data = ownClaims(req, viewer);
            JsonObject o = WebDto.claimsInfo(data);
            JsonArray dims = new JsonArray();
            for (Map.Entry<String, int[]> e : ClaimActions.claimCounts(data).entrySet()) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
                dims.add(Json.obj("id", e.getKey(), "name", rl == null ? e.getKey() : ClaimsApi.prettyName(rl),
                        "claimed", e.getValue()[0], "forceLoaded", e.getValue()[1]));
            }
            o.add("dimensions", dims);
            o.add("team", WebDto.teamRef(data.getTeam()));
            return o;
        });
    }

    private static Object abandonAll(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ChunkTeamDataImpl data = ownClaims(req, viewer);
            if (!viewer.admin() && !WebConfig.ALLOW_NON_OP_CLAIM_EDITING.get()) {
                return Json.refused(WebGame.tr("penguteams.web.error.claims_read_only"));
            }
            ClaimActions.Outcome outcome = ClaimActions.abandonAll(viewer.source(), data);
            if (!outcome.success()) {
                return Json.refused(outcome.message().getString());
            }
            SendGeneralDataPayload.send(data, data.getTeam().getOnlineMembers());
            WebModule.publishTeam(data.getTeam().getId());
            return Json.obj("ok", true, "message", outcome.message().getString(), "count", outcome.count());
        });
    }
}
