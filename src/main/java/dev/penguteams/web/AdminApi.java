package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.snbt.config.BaseValue;
import dev.penguteams.core.snbt.config.EnumValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.config.TeamsServerConfig;
import dev.penguteams.teams.data.PartyTeam;
import dev.penguteams.teams.data.ServerTeam;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.ApiRequest;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.Router;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** {@code /api/admin/*} – only reachable with an admin session (checked by the router). */
final class AdminApi {
    private static final Router.Access A = Router.Access.ADMIN;

    private AdminApi() {
    }

    static void register(Router r) {
        r.get("/api/admin/teams", A, req -> WebGame.call(s -> {
            TeamManagerImpl tm = WebGame.teams();
            ClaimedChunkManagerImpl cm = WebGame.claims();
            JsonArray arr = new JsonArray();
            for (Team t : TeamsApi.sortedTeams(tm)) {
                JsonObject o = WebDto.teamRef(t);
                int claimed = 0;
                int loaded = 0;
                long lastActive = 0L;
                long releaseAt = 0L;
                if (cm != null) {
                    ChunkTeamDataImpl data = cm.getOrCreateData(t);
                    claimed = data.getClaimedChunks().size();
                    loaded = data.getForceLoadedChunks().size();
                    lastActive = data.getLastLoginTime();
                    releaseAt = dev.penguteams.claims.ClaimExpiry.releaseAt(data);
                }
                o.addProperty("claimed", claimed);
                o.addProperty("forceLoaded", loaded);
                o.addProperty("owner", (t.isPlayerTeam() ? t.getId() : t.getOwner()).toString());
                o.addProperty("lastActive", lastActive);
                o.addProperty("releaseAt", releaseAt);
                arr.add(o);
            }
            return arr;
        }));
        r.post("/api/admin/teams/{id}/delete", A, AdminApi::delete);
        r.post("/api/admin/teams/{id}/unclaim-all", A, req -> releaseAll(req, false));
        r.post("/api/admin/teams/{id}/unload-all", A, req -> releaseAll(req, true));
        r.post("/api/admin/server-team", A, AdminApi::serverTeam);
        r.post("/api/admin/players/{uuid}/limits", A, AdminApi::limits);
        r.get("/api/admin/wars", A, req -> WebGame.call(s -> wars()));
        r.post("/api/admin/wars/end", A, AdminApi::endWar);
        r.post("/api/admin/world", A, AdminApi::world);
        r.post("/api/admin/teams/{id}/members", A, AdminApi::members);
        r.get("/api/admin/config", A, req -> WebGame.call(s -> Json.obj(
                "chunks", configJson(ClaimsWorldConfig.KEY),
                "teams", configJson(TeamsServerConfig.KEY),
                "web", configJson(WebConfig.KEY))));
    }

    // ---------------------------------------------------------------- wars

    private static JsonArray wars() {
        JsonArray arr = new JsonArray();
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Team t : WebGame.teams().getTeams()) {
            if (t instanceof PartyTeam p && !seen.contains(p.getId())) {
                PartyTeam e = dev.penguteams.teams.data.PartyWars.enemyOf(p);
                if (e != null) {
                    seen.add(p.getId());
                    seen.add(e.getId());
                    arr.add(Json.obj("a", WebDto.teamRef(p), "b", WebDto.teamRef(e), "start", p.getWarStart(), "end", p.getWarEnd()));
                }
            }
        }
        return arr;
    }

    private static Object endWar(ApiRequest req) {
        String teamArg = req.bodyString("team");
        return WebGame.call(s -> {
            WebGame.actor(s, req.session());
            Team t = WebGame.team(teamArg);
            PartyTeam e = t instanceof PartyTeam p ? dev.penguteams.teams.data.PartyWars.enemyOf(p) : null;
            if (e == null) {
                return Json.refused(WebGame.tr("penguteams.teams.war.status_none"));
            }
            dev.penguteams.teams.data.PartyWars.end((PartyTeam) t, e, true);
            return Json.obj("ok", true, "message", WebGame.tr("penguteams.web.admin.war_ended", WebDto.name(t), WebDto.name(e)));
        });
    }

    // ---------------------------------------------------------------- whole world

    private static Object world(ApiRequest req) {
        String action = req.bodyString("action");
        String dim = req.body().has("dimension") ? req.bodyString("dimension") : "";
        if (!java.util.List.of("unclaim_everything", "unload_everything", "unclaim_dimension").contains(action)) {
            throw ApiException.badRequest("action must be unclaim_everything, unload_everything or unclaim_dimension");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            CommandSourceStack source = viewer.source();
            try {
                switch (action) {
                    case "unclaim_everything" -> dev.penguteams.claims.ClaimsCommands.unclaimEverything(source);
                    case "unload_everything" -> dev.penguteams.claims.ClaimsCommands.unloadEverything(source);
                    default -> {
                        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(dim);
                        if (rl == null) {
                            return Json.refused(WebGame.tr("penguteams.web.admin.bad_dimension", dim));
                        }
                        dev.penguteams.claims.ClaimsCommands.unclaimDimension(source,
                                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, rl));
                    }
                }
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
            WebModule.publishAllClaims(s);
            return Json.obj("ok", true, "message", viewer.messageText());
        });
    }

    // ---------------------------------------------------------------- party members (force-add / force-remove / owner)

    private static Object members(ApiRequest req) {
        String action = req.bodyString("action");
        String playerArg = req.bodyString("player");
        if (!java.util.List.of("add", "remove", "owner").contains(action)) {
            throw ApiException.badRequest("action must be add, remove or owner");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            if (!(t instanceof PartyTeam party)) {
                return Json.refused(WebGame.tr("penguteams.web.error.party_only"));
            }
            java.util.Optional<com.mojang.authlib.GameProfile> profile = playerArg.length() > 36 ? java.util.Optional.empty() : WebGame.findPlayer(s, playerArg);
            if (profile.isEmpty()) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
            }
            CommandSourceStack source = viewer.source();
            if (action.equals("add") && WebGame.teams().getTeamForPlayerID(profile.get().getId()).filter(Team::isPartyTeam).isPresent()) {
                return Json.refused(WebGame.tr("penguteams.teams.player_already_in_party", profile.get().getName()));
            }
            try {
                switch (action) {
                    case "add" -> party.join(s.getPlayerList().getPlayer(profile.get().getId()), profile.get());
                    case "remove" -> party.kick(source, java.util.List.of(profile.get()));
                    default -> party.transferOwnership(source, profile.get());
                }
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
            WebModule.publishTeam(t.getId());
            String key = switch (action) {
                case "add" -> "penguteams.web.admin.member_added";
                case "remove" -> "penguteams.web.admin.member_removed";
                default -> "penguteams.web.admin.member_owner";
            };
            return Json.obj("ok", true, "message", WebGame.tr(key, profile.get().getName(), WebDto.name(t)));
        });
    }

    private static Object delete(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            CommandSourceStack source = viewer.source();
            try {
                if (t instanceof PartyTeam party) {
                    party.forceDisband(source);
                } else if (t instanceof ServerTeam server) {
                    server.delete(source);
                } else {
                    return Json.refused(WebGame.tr("penguteams.web.error.cant_delete_player_team"));
                }
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
            WebModule.publishTeam(t.getId());
            WebModule.publishAllClaims(s);
            return Json.obj("ok", true, "message", viewer.messageText());
        });
    }

    private static Object releaseAll(ApiRequest req, boolean unloadOnly) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team t = WebGame.team(req.param("id"));
            ChunkTeamDataImpl data = WebGame.requireClaims().getOrCreateData(t);
            CommandSourceStack source = viewer.source();
            int n = 0;
            for (ClaimedChunkImpl c : new ArrayList<>(data.getClaimedChunks())) {
                boolean ok = unloadOnly ? data.unForceLoad(source, c.getPos(), false, true).isSuccess()
                        : data.unclaim(source, c.getPos(), false, true).isSuccess();
                if (ok) {
                    n++;
                }
            }
            data.markDirty();
            SendGeneralDataPayload.send(data, t.getOnlineMembers());
            String key = unloadOnly ? "penguteams.claims.command.unloaded" : "penguteams.claims.commands.unclaimed";
            return Json.obj("ok", true, "message", WebGame.tr(key, n));
        });
    }

    private static Object serverTeam(ApiRequest req) {
        String name = req.bodyString("name");
        String description = req.bodyString("description");
        String colorStr = req.bodyString("color");
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            if (name.length() > TeamsApi.MAX_NAME_LENGTH || description.length() > TeamsApi.MAX_DESCRIPTION_LENGTH) {
                return Json.refused(WebGame.tr("penguteams.web.error.too_long"));
            }
            for (Team t : tm.getTeams()) {
                if (t.isServerTeam() && WebDto.name(t).equalsIgnoreCase(name)) {
                    return Json.refused(WebGame.tr("penguteams.teams.team_already_exists", name));
                }
            }
            Color4I color = colorStr.matches("#[0-9a-fA-F]{6}") ? Color4I.fromString(colorStr) : null;
            try {
                Team team = tm.createServerTeam(viewer.source(), name, description.isEmpty() ? null : description, color);
                return Json.obj("ok", true, "teamId", team.getId(), "message", viewer.messageText());
            } catch (CommandSyntaxException ex) {
                return Json.refused(WebGame.text(ex));
            }
        });
    }

    private static Object limits(ApiRequest req) {
        UUID id = WebGame.parseUuid(req.param("uuid"));
        if (id == null) {
            throw ApiException.notFound("player not found");
        }
        int extraClaims = Math.max(0, req.bodyInt("extraClaims", 0));
        int extraLoads = Math.max(0, req.bodyInt("extraForceLoads", 0));
        return WebGame.call(s -> {
            TeamManagerImpl tm = WebGame.teams();
            if (!tm.getKnownPlayerTeams().containsKey(id)) {
                throw ApiException.notFound("player not found");
            }
            ClaimedChunkManagerImpl cm = WebGame.requireClaims();
            ChunkTeamDataImpl personal = cm.getPersonalData(id);
            if (personal == null) {
                return Json.refused(WebGame.tr("penguteams.claims.commands.no_personal_info", WebGame.playerName(id)));
            }
            personal.setExtraClaimChunks(extraClaims);
            personal.setExtraForceLoadChunks(extraLoads);
            personal.markDirty();
            Team effective = tm.getTeamForPlayerID(id).orElse(null);
            if (effective != null) {
                ChunkTeamDataImpl data = cm.getOrCreateData(effective);
                data.updateLimits();
                SendGeneralDataPayload.send(data, effective.getOnlineMembers());
                WebModule.publishTeam(effective.getId());
            }
            ServerPlayer online = s.getPlayerList().getPlayer(id);
            return Json.obj("ok", true, "message", WebGame.tr("penguteams.web.limits_set", online != null ? online.getGameProfile().getName() : WebGame.playerName(id),
                    extraClaims, extraLoads));
        });
    }

    // ---------------------------------------------------------------- config snapshot

    static JsonObject configJson(String key) {
        return ConfigManager.getInstance().getConfig(key).map(AdminApi::group).orElseGet(JsonObject::new);
    }

    private static JsonObject group(SNBTConfig cfg) {
        JsonObject o = new JsonObject();
        for (BaseValue<?> v : cfg.getValues()) {
            o.add(v.getKey(), value(v));
        }
        return o;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static JsonElement value(BaseValue<?> v) {
        if (v instanceof SNBTConfig sub) {
            return group(sub);
        }
        if (v instanceof EnumValue e) {
            return Json.of(e.getNameMap().getName(e.get()));
        }
        Object val = v.get();
        if (val instanceof Collection<?> || val instanceof Map<?, ?> || val instanceof Number || val instanceof Boolean
                || val instanceof String || val instanceof int[]) {
            return Json.of(val);
        }
        return Json.of(String.valueOf(val));
    }
}
