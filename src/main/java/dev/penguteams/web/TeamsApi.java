package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.data.ForceLoadMode;
import dev.penguteams.claims.data.PartyLimitMode;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.teams.api.PartyCreationValidator;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.AbstractTeam;
import dev.penguteams.teams.data.PartyTeam;
import dev.penguteams.teams.data.PlayerTeam;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.teams.data.TeamPropertyCollectionImpl;
import dev.penguteams.teams.data.TeamUtils;
import dev.penguteams.teams.net.UpdatePropertiesRequestPayload;
import dev.penguteams.web.api.WebIntegrations;
import dev.penguteams.web.api.WebMapIntegration;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.ApiRequest;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.Router;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Session, overview, player and team endpoints. Every handler hops to the server thread with
 * {@link WebGame#call}; team actions go through the same {@code PartyTeam}/{@code TeamManagerImpl} methods the
 * GUI and commands use, so chat lines, notifications to online players, events and client syncs are identical.
 */
final class TeamsApi {
    private static final Router.Access S = Router.Access.SESSION;
    /** BlueMap's default web server port, used when its config can't be read. */
    private static final int DEFAULT_BLUEMAP_PORT = 8100;
    static final int MAX_NAME_LENGTH = 64;
    static final int MAX_DESCRIPTION_LENGTH = 1000;

    private TeamsApi() {
    }

    static void register(Router r) {
        r.get("/api/session", S, TeamsApi::session);
        r.get("/api/state", S, TeamsApi::state);
        r.get("/api/players", S, req -> WebGame.call(s -> {
            TeamManagerImpl tm = WebGame.teams();
            JsonArray arr = new JsonArray();
            List<UUID> ids = new ArrayList<>(tm.getKnownPlayerTeams().keySet());
            ids.sort((a, b) -> WebGame.playerName(a).compareToIgnoreCase(WebGame.playerName(b)));
            for (UUID id : ids) {
                arr.add(WebDto.player(tm, id));
            }
            return arr;
        }));
        r.get("/api/teams", S, req -> WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            JsonArray arr = new JsonArray();
            for (Team t : sortedTeams(WebGame.teams())) {
                if (!t.isPlayerTeam() || viewer.admin()) {
                    arr.add(WebDto.teamRef(t));
                }
            }
            return arr;
        }));
        r.get("/api/teams/{id}", S, req -> WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (t.isPlayerTeam() && !t.getId().equals(viewer.id()) && !viewer.admin()) {
                throw ApiException.forbidden("forbidden");
            }
            return WebDto.team(t, viewer);
        }));
        r.post("/api/party/create", S, TeamsApi::createParty);
        r.post("/api/teams/{id}/properties", S, TeamsApi::properties);
        r.get("/api/teams/{id}/messages", S, TeamsApi::messages);
        r.post("/api/teams/{id}/messages", S, TeamsApi::sendMessage);
        r.get("/api/teams/{id}/allychat", S, TeamsApi::allyMessages);
        r.post("/api/teams/{id}/war", S, TeamsApi::war);
        r.post("/api/teams/{id}/allychat", S, TeamsApi::sendAllyMessage);
        r.post("/api/teams/{id}/alliance", S, TeamsApi::alliance);
        for (String action : List.of("invite", "kick", "promote", "demote", "transfer", "allies/add", "allies/remove", "join", "decline", "leave")) {
            r.post("/api/teams/{id}/" + action, S, req -> teamAction(req, action));
        }
    }

    static List<Team> sortedTeams(TeamManagerImpl tm) {
        List<Team> list = new ArrayList<>(tm.getTeams());
        list.sort((a, b) -> {
            int c = Integer.compare(order(a), order(b));
            return c != 0 ? c : WebDto.name(a).compareToIgnoreCase(WebDto.name(b));
        });
        return list;
    }

    private static int order(Team t) {
        return t.isServerTeam() ? 0 : t.isPartyTeam() ? 1 : 2;
    }

    // ---------------------------------------------------------------- session & overview

    private static Object session(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Optional<WebMapIntegration> map = WebIntegrations.mapIntegration();
            String bluemapUrl = bluemapUrl(req.host(), map);
            boolean bluemap = !bluemapUrl.isEmpty() && (map.isEmpty() || map.get().isAvailable());
            String motd = s.getMotd() == null ? "" : ChatFormatting.stripFormatting(s.getMotd());
            return Json.obj(
                    "player", Json.obj("uuid", viewer.id(), "name", viewer.name()),
                    "admin", viewer.admin(),
                    "csrf", req.session().csrf(),
                    "server", Json.obj("name", s.getWorldData().getLevelName(), "motd", motd == null ? "" : motd,
                            "version", SharedConstants.getCurrentVersion().getName()),
                    "bluemap", Json.obj("enabled", bluemap, "url", bluemap ? bluemapUrl : ""),
                    "features", Json.obj("claims", WebGame.claims() != null,
                            "forceLoad", WebGame.claims() != null && ClaimsWorldConfig.FORCE_LOAD_MODE.get() != ForceLoadMode.NEVER,
                            "teams", TeamsAPI.api().isManagerLoaded()));
        });
    }

    /** {@code bluemap_url} from the config, else {@code http://<host the browser used>:<BlueMap port>}. */
    static String bluemapUrl(String requestHost, Optional<WebMapIntegration> map) {
        String configured = WebConfig.BLUEMAP_URL.get().trim();
        if (!configured.isEmpty()) {
            return configured;
        }
        if (map.isEmpty() || !map.get().isAvailable()) {
            return "";
        }
        int port = map.get().getWebPort().orElse(DEFAULT_BLUEMAP_PORT);
        String host = requestHost == null ? "" : requestHost.trim();
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            host = end > 0 ? host.substring(0, end + 1) : host;
        } else if (host.indexOf(':') >= 0) {
            host = host.substring(0, host.indexOf(':'));
        }
        if (host.isEmpty() || !host.matches("[A-Za-z0-9.\\-\\[\\]:]+")) {
            host = "localhost";
        }
        return "http://" + host + ":" + port;
    }

    private static Object state(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            Team team = tm.getTeamForPlayerID(viewer.id()).orElseThrow(() -> ApiException.notFound("you have no team yet - join the server once"));
            JsonArray invites = new JsonArray();
            for (Team t : sortedTeams(tm)) {
                if (t.isPartyTeam() && t.getPlayersByRank(TeamRank.NONE).get(viewer.id()) == TeamRank.INVITED) {
                    invites.add(WebDto.teamRef(t));
                }
            }
            JsonObject limits = Json.obj("claims", Json.obj("used", 0, "max", 0), "forceLoads", Json.obj("used", 0, "max", 0));
            ClaimedChunkManagerImpl cm = WebGame.claims();
            if (cm != null) {
                ChunkTeamDataImpl data = cm.getOrCreateData(team);
                boolean server = team.isServerTeam();
                limits = Json.obj("claims", Json.obj("used", data.getClaimedChunks().size(), "max", server ? -1 : data.getMaxClaimChunks()),
                        "forceLoads", Json.obj("used", data.getForceLoadedChunks().size(), "max", server ? -1 : data.getMaxForceLoadChunks()));
            }
            return Json.obj("self", WebDto.player(tm, viewer.id()), "team", WebDto.team(team, viewer), "invites", invites, "limits", limits,
                    "settings", Json.obj("partyLimitMode", ClaimsWorldConfig.POOL_MEMBER_CHUNKS.get() ? "pool" : PartyLimitMode.NAME_MAP.getName(ClaimsWorldConfig.PARTY_LIMIT_MODE.get()),
                            "maxPartySize", TeamsServerConfig.MAX_TEAM_SIZE.get()));
        });
    }

    // ---------------------------------------------------------------- party creation

    private static Object createParty(ApiRequest req) {
        String name = req.bodyString("name");
        String description = req.bodyString("description");
        String colorStr = req.bodyString("color");
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            Team current = tm.getTeamForPlayerID(viewer.id()).orElse(null);
            if (!(current instanceof PlayerTeam)) {
                return Json.refused(WebGame.tr("penguteams.teams.already_in_party"));
            }
            ServerPlayer player = viewer.player();
            if (player == null) {
                // party validators and the command permission both need the online player
                return Json.refused(WebGame.tr("penguteams.web.error.online_to_create"));
            }
            PartyCreationValidator.CreationResult res = TeamsAPI.api().validatePartyCreation(player);
            if (!res.isSuccess()) {
                return Json.refused(WebGame.tr("penguteams.teams.party_api_only", res.reason()));
            }
            if (!TeamUtils.canPlayerUseCommand(player, "penguteams.team.party.create")) {
                return Json.refused(WebGame.tr("penguteams.teams.server_permissions_prevent"));
            }
            Color4I color = colorStr.matches("#[0-9a-fA-F]{6}") ? Color4I.fromString(colorStr) : null;
            if (name.length() > MAX_NAME_LENGTH || description.length() > MAX_DESCRIPTION_LENGTH) {
                return Json.refused(WebGame.tr("penguteams.web.error.too_long"));
            }
            try {
                PartyTeam party = tm.createParty(viewer.id(), player, name, description.isEmpty() ? null : description, color);
                return Json.obj("ok", true, "teamId", party.getId(), "message", WebGame.tr("penguteams.web.party_created", WebDto.name(party)));
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
        });
    }

    // ---------------------------------------------------------------- properties

    private static Object properties(ApiRequest req) {
        JsonObject values = req.bodyObject("values");
        if (values == null) {
            throw ApiException.badRequest("values must be an object");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!(t instanceof AbstractTeam team)) {
                throw ApiException.notFound("team not found");
            }
            if (!WebDto.canEditProperties(t, viewer)) {
                throw ApiException.forbidden(WebGame.tr("penguteams.teams.cant_edit", WebDto.name(t)));
            }
            Map<String, TeamProperty<?>> byId = new HashMap<>();
            t.getProperties().forEach((prop, value) -> byId.put(prop.getId().toString(), prop));
            TeamPropertyCollectionImpl update = new TeamPropertyCollectionImpl();
            for (Map.Entry<String, JsonElement> e : values.entrySet()) {
                TeamProperty<?> prop = byId.get(e.getKey());
                if (prop == null || prop.isHidden()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.unknown_property", e.getKey()));
                }
                if (!prop.isPlayerEditable() || PropertyCodec.typeOf(prop) == null) {
                    return Json.refused(WebGame.tr("penguteams.teams.message.property_not_editable", e.getKey()));
                }
                if (!put(update, prop, e.getValue())) {
                    return Json.refused(WebGame.tr("penguteams.web.error.invalid_value", e.getKey()));
                }
            }
            if (update.size() > 0) {
                team.updatePropertiesFrom(update);
                UpdatePropertiesRequestPayload.broadcast(team);
                WebModule.publishTeam(team.getId());
            }
            return Json.obj("ok", true);
        });
    }

    private static <T> boolean put(TeamPropertyCollectionImpl update, TeamProperty<T> prop, JsonElement value) {
        Optional<T> parsed = PropertyCodec.parse(prop, value);
        parsed.ifPresent(v -> update.set(prop, v));
        return parsed.isPresent();
    }

    // ---------------------------------------------------------------- chat

    private static Object messages(ApiRequest req) {
        long since = req.queryLong("since", 0L);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!t.isMember(viewer.id()) && !viewer.admin()) {
                throw ApiException.forbidden("members only");
            }
            JsonArray arr = new JsonArray();
            for (TeamMessage m : t.getMessageHistory()) {
                if (m.date() > since) {
                    boolean system = m.sender() == null || m.sender().equals(Util.NIL_UUID);
                    arr.add(Json.obj("sender", system ? Util.NIL_UUID : m.sender(), "senderName", system ? "" : WebGame.playerName(m.sender()),
                            "date", m.date(), "text", m.text().getString()));
                }
            }
            return arr;
        });
    }

    private static Object sendMessage(ApiRequest req) {
        String text = req.bodyString("text");
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!t.isMember(viewer.id())) {
                throw ApiException.forbidden("members only");
            }
            if (text.isEmpty()) {
                return Json.refused(WebGame.tr("penguteams.web.error.empty_message"));
            }
            if (text.length() > 512) {
                return Json.refused(WebGame.tr("penguteams.web.error.too_long"));
            }
            t.sendMessage(viewer.id(), text);
            return Json.obj("ok", true);
        });
    }

    /** Ally chat history of party {id} (lines it sent and received), newer than {@code since}. */
    private static Object allyMessages(ApiRequest req) {
        long since = req.queryLong("since", 0L);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!t.isMember(viewer.id()) && !viewer.admin()) {
                throw ApiException.forbidden("members only");
            }
            JsonArray arr = new JsonArray();
            if (t instanceof PartyTeam party) {
                for (PartyTeam.AllyMessage m : party.getAllyChat()) {
                    if (m.date() > since) {
                        arr.add(Json.obj("sender", m.sender(), "senderName", m.senderName(), "party", m.party(),
                                "partyName", WebGame.teams().getTeamByID(m.party()).map(WebDto::name).orElse(m.partyName()),
                                "date", m.date(), "text", m.text()));
                    }
                }
            }
            return arr;
        });
    }

    private static Object sendAllyMessage(ApiRequest req) {
        String text = req.bodyString("text").trim();
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!(t instanceof PartyTeam party) || !party.isMember(viewer.id())) {
                return Json.refused(WebGame.tr("penguteams.web.error.party_only"));
            }
            if (text.isEmpty()) {
                return Json.refused(WebGame.tr("penguteams.web.error.empty_message"));
            }
            if (text.length() > 256) {
                return Json.refused(WebGame.tr("penguteams.web.error.too_long"));
            }
            if (!party.sendAllyChat(viewer.id(), WebGame.playerName(viewer.id()), text)) {
                return Json.refused(WebGame.tr("penguteams.teams.alliance.no_allies"));
            }
            return Json.obj("ok", true);
        });
    }

    // ---------------------------------------------------------------- membership & ranks

    /** {@code {action: declare|accept|decline, team: id or name, minutes}} for the viewer's party {id}. */
    private static Object war(ApiRequest req) {
        String action = req.bodyString("action");
        String teamArg = req.bodyString("team");
        int minutes = req.body().has("minutes") && req.body().get("minutes").isJsonPrimitive() ? req.body().get("minutes").getAsInt() : 0;
        if (!List.of("declare", "accept", "decline").contains(action)) {
            throw ApiException.badRequest("action must be declare, accept or decline");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!(t instanceof PartyTeam own) || !own.isMember(viewer.id())) {
                return Json.refused(WebGame.tr("penguteams.web.error.party_only"));
            }
            PartyTeam other = findParty(teamArg);
            if (other == null) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_party"));
            }
            PartyTeam.AllianceResult r = switch (action) {
                case "declare" -> dev.penguteams.teams.data.PartyWars.declare(viewer.id(), own, other, minutes);
                case "accept" -> dev.penguteams.teams.data.PartyWars.accept(viewer.id(), own, other);
                default -> dev.penguteams.teams.data.PartyWars.decline(viewer.id(), own, other);
            };
            return r.success() ? Json.obj("ok", true, "message", r.message().getString()) : Json.refused(r.message().getString());
        });
    }

    private static PartyTeam findParty(String arg) {
        TeamManagerImpl tm = WebGame.teams();
        UUID id = WebGame.parseUuid(arg);
        if (id != null && tm.getTeamByID(id).orElse(null) instanceof PartyTeam p) {
            return p;
        }
        for (Team x : tm.getTeams()) {
            if (x instanceof PartyTeam p && (WebDto.name(x).equalsIgnoreCase(arg.trim()) || x.getShortName().equalsIgnoreCase(arg.trim()))) {
                return p;
            }
        }
        return null;
    }

    /** {@code {action: request|accept|decline|end, team: id or name}} for the viewer's party {id}. */
    private static Object alliance(ApiRequest req) {
        String action = req.bodyString("action");
        String teamArg = req.bodyString("team");
        if (!List.of("request", "accept", "decline", "end").contains(action)) {
            throw ApiException.badRequest("action must be request, accept, decline or end");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            Team t = WebGame.team(req.param("id"));
            if (!(t instanceof PartyTeam own) || !own.isMember(viewer.id())) {
                return Json.refused(WebGame.tr("penguteams.web.error.party_only"));
            }
            Team other = null;
            UUID otherId = WebGame.parseUuid(teamArg);
            if (otherId != null) {
                other = tm.getTeamByID(otherId).orElse(null);
            }
            if (other == null) {
                for (Team x : tm.getTeams()) {
                    if (x.isPartyTeam() && (WebDto.name(x).equalsIgnoreCase(teamArg.trim()) || x.getShortName().equalsIgnoreCase(teamArg.trim()))) {
                        other = x;
                        break;
                    }
                }
            }
            if (!(other instanceof PartyTeam otherParty)) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_party", teamArg));
            }
            PartyTeam.AllianceResult r = switch (action) {
                case "request" -> own.requestAlliance(viewer.id(), otherParty);
                case "accept" -> own.acceptAlliance(viewer.id(), otherParty);
                case "decline" -> own.declineAlliance(viewer.id(), otherParty);
                default -> own.endAlliance(viewer.id(), otherParty);
            };
            if (r.success()) {
                WebModule.publishTeam(own.getId());
                WebModule.publishTeam(otherParty.getId());
                return Json.obj("ok", true, "message", r.message().getString());
            }
            return Json.refused(r.message().getString());
        });
    }

    private static Object teamAction(ApiRequest req, String action) {
        String playerArg = req.bodyString("player");
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            Team t = WebGame.team(req.param("id"));
            try {
                return switch (action) {
                    case "join" -> join(tm, t, viewer);
                    case "decline" -> decline(t, viewer);
                    case "leave" -> leave(t, viewer);
                    default -> {
                        Optional<GameProfile> target = WebGame.findPlayer(s, playerArg);
                        if (target.isEmpty()) {
                            yield Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
                        }
                        if (!(t instanceof PartyTeam party)) {
                            yield Json.refused(WebGame.tr("penguteams.web.error.party_only"));
                        }
                        yield partyAction(s, tm, party, viewer, action, target.get());
                    }
                };
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
        });
    }

    private static JsonObject join(TeamManagerImpl tm, Team t, WebActor viewer) throws CommandSyntaxException {
        if (!(t instanceof PartyTeam party)) {
            return Json.refused(WebGame.tr("penguteams.web.error.party_only"));
        }
        if (!party.getRankForPlayer(viewer.id()).isAtLeast(TeamRank.INVITED)) {
            return Json.refused(WebGame.tr("penguteams.teams.not_invited", party.getName()));
        }
        if (!(tm.getTeamForPlayerID(viewer.id()).orElse(null) instanceof PlayerTeam)) {
            return Json.refused(WebGame.tr("penguteams.teams.already_in_party"));
        }
        party.join(viewer.player(), viewer.profile());
        return Json.obj("ok", true, "message", WebGame.tr("penguteams.web.joined", party.getDisplayName()));
    }

    private static JsonObject decline(Team t, WebActor viewer) {
        if (!(t instanceof AbstractTeam team) || t.getPlayersByRank(TeamRank.NONE).get(viewer.id()) != TeamRank.INVITED) {
            return Json.refused(WebGame.tr("penguteams.teams.not_invited", t.getName()));
        }
        team.declineInvitation(viewer.id(), viewer.source());
        return Json.obj("ok", true, "message", viewer.messageText());
    }

    private static JsonObject leave(Team t, WebActor viewer) throws CommandSyntaxException {
        if (!(t instanceof PartyTeam party) || !party.isMember(viewer.id())) {
            return Json.refused(WebGame.tr("penguteams.teams.not_in_party"));
        }
        party.leave(viewer.id());
        return Json.ok();
    }

    private static JsonObject partyAction(MinecraftServer s, TeamManagerImpl tm, PartyTeam party, WebActor viewer, String action, GameProfile target)
            throws CommandSyntaxException {
        TeamRank mine = party.getRankForPlayer(viewer.id());
        TeamRank theirs = party.getRankForPlayer(target.getId());
        List<GameProfile> targets = List.of(target);
        String targetName = target.getName() == null || target.getName().isEmpty() ? WebGame.playerName(target.getId()) : target.getName();
        switch (action) {
            case "invite" -> {
                if (!mine.isOfficerOrBetter()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.officer_only"));
                }
                if (party.isMember(target.getId())) {
                    return Json.refused(WebGame.tr("penguteams.web.error.already_member", targetName));
                }
                if (party.getPlayersByRank(TeamRank.NONE).get(target.getId()) == TeamRank.INVITED) {
                    return Json.refused(WebGame.tr("penguteams.web.error.already_invited", targetName));
                }
                if (tm.getTeamForPlayerID(target.getId()).map(Team::isPartyTeam).orElse(true)) {
                    return Json.refused(WebGame.tr("penguteams.teams.player_already_in_party", targetName));
                }
                ServerPlayer inviter = viewer.player();
                if (inviter != null) {
                    party.invite(inviter, targets);
                } else {
                    party.invite(viewer.id(), viewer.displayName(), targets);
                }
            }
            case "kick" -> {
                if (!mine.isOfficerOrBetter() || mine.getPower() <= theirs.getPower() || !theirs.isMemberOrBetter()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.cant_kick", targetName));
                }
                party.kick(viewer.id(), targets);
            }
            case "promote" -> {
                if (!mine.isOwner()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.owner_only"));
                }
                party.promote(viewer.id(), targets);
            }
            case "demote" -> {
                if (!mine.isOwner()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.owner_only"));
                }
                party.demote(viewer.id(), targets);
            }
            case "transfer" -> {
                if (!mine.isOwner()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.owner_only"));
                }
                ServerPlayer online = s.getPlayerList().getPlayer(target.getId());
                int res = party.transferOwnership(viewer.source(), online != null ? online.getGameProfile() : target);
                if (res == 0) {
                    return Json.refused(viewer.messageText());
                }
            }
            case "allies/add" -> {
                if (!mine.isOfficerOrBetter()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.officer_only"));
                }
                if (party.isMember(target.getId())) {
                    return Json.refused(WebGame.tr("penguteams.web.error.already_member", targetName));
                }
                if (theirs.isAllyOrBetter() && theirs != TeamRank.INVITED) {
                    return Json.refused(WebGame.tr("penguteams.web.error.already_ally", targetName));
                }
                ServerPlayer sender = viewer.player();
                if (sender != null && !TeamUtils.canPlayerUseCommand(sender, "penguteams.team.party.allies.add")) {
                    return Json.refused(WebGame.tr("penguteams.teams.server_permissions_prevent"));
                }
                if (party.addAlly(viewer.id(), targets) == 0) {
                    return Json.refused(WebGame.tr("penguteams.web.error.already_ally", targetName));
                }
            }
            case "allies/remove" -> {
                if (!mine.isOfficerOrBetter()) {
                    return Json.refused(WebGame.tr("penguteams.web.error.officer_only"));
                }
                if (party.removeAlly(viewer.id(), targets) == 0) {
                    return Json.refused(WebGame.tr("penguteams.web.error.not_ally", targetName));
                }
            }
            default -> throw ApiException.notFound("unknown team action");
        }
        return Json.ok();
    }
}
