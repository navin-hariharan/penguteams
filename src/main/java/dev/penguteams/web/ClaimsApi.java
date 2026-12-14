package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.data.TeamManagerImpl;
import dev.penguteams.web.api.WebIntegrations;
import dev.penguteams.web.map.TileStore;
import dev.penguteams.web.server.ApiException;
import dev.penguteams.web.server.ApiRequest;
import dev.penguteams.web.server.ApiResponse;
import dev.penguteams.web.server.Json;
import dev.penguteams.web.server.Router;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Dimensions, claims (query and change), player positions and terrain tiles. */
final class ClaimsApi {
    private static final Router.Access S = Router.Access.SESSION;
    private static final Pattern TILE = Pattern.compile("^([a-z0-9_.\\-]+~[a-z0-9_.\\-/]+)/(-?\\d{1,7})/(-?\\d{1,7})\\.png$");
    private static final int MAX_AREA = 256;
    private static final int MAX_CHANGE = 4096;

    private ClaimsApi() {
    }

    static void register(Router r, @Nullable TileStore tiles) {
        r.get("/api/dimensions", S, req -> WebGame.call(s -> {
            JsonArray arr = new JsonArray();
            for (ResourceKey<Level> key : sortedLevels(s)) {
                String id = key.location().toString();
                arr.add(Json.obj("id", id, "name", prettyName(key.location()),
                        "bluemapMap", WebIntegrations.mapIntegration().filter(m -> m.isAvailable()).flatMap(m -> m.getMapId(id)).orElse(null)));
            }
            return arr;
        }));
        r.get("/api/claims", S, ClaimsApi::claims);
        r.post("/api/claims", S, ClaimsApi::change);
        r.get("/api/positions", S, ClaimsApi::positions);
        r.get("/api/map/tile/{tile*}", S, req -> tile(req, tiles));
    }

    static List<ResourceKey<Level>> sortedLevels(MinecraftServer s) {
        List<ResourceKey<Level>> keys = new ArrayList<>(s.levelKeys());
        keys.sort((a, b) -> {
            int c = Integer.compare(rank(a), rank(b));
            return c != 0 ? c : a.location().compareTo(b.location());
        });
        return keys;
    }

    private static int rank(ResourceKey<Level> k) {
        return k == Level.OVERWORLD ? 0 : k == Level.NETHER ? 1 : k == Level.END ? 2 : 3;
    }

    static String prettyName(ResourceLocation id) {
        String path = id.getPath();
        int slash = path.lastIndexOf('/');
        String last = slash >= 0 ? path.substring(slash + 1) : path;
        String words = Arrays.stream(last.split("_")).filter(w -> !w.isEmpty())
                .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1)).collect(Collectors.joining(" "));
        return id.getNamespace().equals("minecraft") ? words : words + " (" + id.getNamespace() + ")";
    }

    static ResourceKey<Level> dimension(MinecraftServer s, @Nullable String id) {
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id.trim());
        if (rl == null) {
            throw ApiException.badRequest("unknown dimension");
        }
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, rl);
        if (s.getLevel(key) == null) {
            throw ApiException.badRequest("unknown dimension");
        }
        return key;
    }

    // ---------------------------------------------------------------- claims query

    private static Object claims(ApiRequest req) {
        String dimId = req.requireQuery("dim");
        int x1 = req.queryInt("x1");
        int z1 = req.queryInt("z1");
        int x2 = req.queryInt("x2");
        int z2 = req.queryInt("z2");
        if (x2 < x1 || z2 < z1 || (long) x2 - x1 + 1 > MAX_AREA || (long) z2 - z1 + 1 > MAX_AREA) {
            throw ApiException.badRequest("area too large (max 256x256 chunks)");
        }
        return WebGame.call(s -> {
            ResourceKey<Level> dim = dimension(s, dimId);
            WebActor viewer = WebGame.actor(s, req.session());
            TeamManagerImpl tm = WebGame.teams();
            Team viewerTeam = tm.getTeamForPlayerID(viewer.id()).orElse(null);
            JsonArray chunks = new JsonArray();
            JsonObject teams = new JsonObject();
            ClaimedChunkManagerImpl cm = WebGame.claims();
            if (cm == null) {
                return Json.obj("chunks", chunks, "teams", teams);
            }
            Map<ChunkTeamDataImpl, Boolean> visible = new LinkedHashMap<>();
            for (ClaimedChunkImpl c : cm.getAllClaimedChunks()) {
                ChunkDimPos pos = c.getPos();
                if (pos.dimension() != dim && !pos.dimension().equals(dim)) {
                    continue;
                }
                if (pos.x() < x1 || pos.x() > x2 || pos.z() < z1 || pos.z() > z2) {
                    continue;
                }
                ChunkTeamDataImpl data = c.getTeamData();
                if (!visible.computeIfAbsent(data, d -> WebDto.canSeeClaims(d, viewer))) {
                    continue;
                }
                Team team = data.getTeam();
                ClaimRegion region = c.getRegion();
                JsonObject chunk = Json.obj("x", pos.x(), "z", pos.z(), "team", team.getId(), "forceLoaded", c.isForceLoaded(),
                        "claimedAt", c.getTimeClaimed(), "forceLoadExpiry", c.getForceLoadExpiryTime());
                if (region != null) {
                    chunk.addProperty("claim", region.getId());
                }
                chunks.add(chunk);
                String tid = team.getId().toString();
                if (!teams.has(tid)) {
                    teams.add(tid, Json.obj("name", WebDto.name(team), "color", WebDto.color(team),
                            "relation", WebDto.relation(data, viewerTeam, viewer.id()), "type", WebDto.type(team),
                            "claims", new JsonObject()));
                }
                if (region != null) {
                    JsonObject names = teams.getAsJsonObject(tid).getAsJsonObject("claims");
                    String rid = String.valueOf(region.getId());
                    if (!names.has(rid)) {
                        names.addProperty(rid, region.getName());
                    }
                    if (region.hasColor()) {
                        JsonObject tj = teams.getAsJsonObject(tid);
                        if (!tj.has("claimColors")) {
                            tj.add("claimColors", new JsonObject());
                        }
                        tj.getAsJsonObject("claimColors").addProperty(rid, String.format(java.util.Locale.ROOT, "#%06x", region.getColor()));
                    }
                }
            }
            return Json.obj("chunks", chunks, "teams", teams);
        });
    }

    // ---------------------------------------------------------------- claim / unclaim / load / unload

    private enum Action { CLAIM, UNCLAIM, LOAD, UNLOAD }

    private static Object change(ApiRequest req) {
        String dimId = req.bodyString("dim");
        Action action;
        try {
            action = Action.valueOf(req.bodyString("action").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("invalid claim request");
        }
        JsonArray list = req.bodyArray("chunks");
        if (list == null) {
            throw ApiException.badRequest("invalid claim request");
        }
        if (list.size() > MAX_CHANGE) {
            throw ApiException.badRequest("too many chunks");
        }
        List<int[]> coords = new ArrayList<>(list.size());
        Set<Long> seen = new LinkedHashSet<>();
        for (JsonElement e : list) {
            try {
                JsonArray pair = e.getAsJsonArray();
                int x = pair.get(0).getAsInt();
                int z = pair.get(1).getAsInt();
                if (seen.add(((long) x << 32) ^ (z & 0xFFFFFFFFL))) {
                    coords.add(new int[]{x, z});
                }
            } catch (RuntimeException ex) {
                throw ApiException.badRequest("chunks must be [[x,z],...]");
            }
        }
        String teamArg = req.bodyStringOrNull("team");
        return WebGame.call(s -> {
            ResourceKey<Level> dim = dimension(s, dimId);
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimedChunkManagerImpl cm = WebGame.requireClaims();
            TeamManagerImpl tm = WebGame.teams();
            if (!viewer.admin() && !WebConfig.ALLOW_NON_OP_CLAIM_EDITING.get()) {
                return Json.refused(WebGame.tr("penguteams.web.error.claims_read_only"));
            }
            Team own = tm.getTeamForPlayerID(viewer.id()).orElseThrow(() -> ApiException.notFound("team not found"));
            Team team = own;
            if (teamArg != null && !teamArg.isEmpty() && !teamArg.equals(own.getId().toString())) {
                team = WebGame.team(teamArg);
                // same rule as the claim screen: ops, or members acting for their own team
                if (!viewer.admin() && !team.getMembers().contains(viewer.id())) {
                    throw ApiException.forbidden("team override is admin only");
                }
            }
            ChunkTeamDataImpl data = cm.getOrCreateData(team);
            CommandSourceStack source = viewer.source();
            boolean adminOverride = viewer.admin();
            JsonArray results = new JsonArray();
            int ok = 0;
            boolean ownTeam = team == own;
            ChunkTeamDataImpl claimData = ownTeam && cm.getClaimingData(viewer.id()) != null ? cm.getClaimingData(viewer.id()) : data;
            for (int[] c : coords) {
                ChunkDimPos pos = new ChunkDimPos(dim, c[0], c[1]);
                ChunkTeamDataImpl ownData = ownTeam ? cm.getOwnDataFor(viewer.id(), pos, data) : data;
                ClaimResult r = switch (action) {
                    case CLAIM -> claimData.claim(source, pos, false);
                    case UNCLAIM -> ownData.unclaim(source, pos, false, adminOverride);
                    case LOAD -> ownData.forceLoad(source, pos, false, adminOverride);
                    case UNLOAD -> ownData.unForceLoad(source, pos, false, adminOverride);
                };
                boolean success = r.isSuccess();
                if (success) {
                    ok++;
                }
                results.add(Json.obj("x", c[0], "z", c[1], "result", success ? "success" : r.getResultId(),
                        "message", success ? WebGame.tr("penguteams.web.claim.done") : r.getMessage().getString()));
            }
            if (ok > 0) {
                SendGeneralDataPayload.send(data, data.getTeam().getOnlineMembers());
            }
            return Json.obj("ok", true, "results", results, "summary", Json.obj("success", ok, "failed", coords.size() - ok));
        });
    }

    // ---------------------------------------------------------------- positions

    private static Object positions(ApiRequest req) {
        String dimId = req.requireQuery("dim");
        return WebGame.call(s -> {
            ResourceKey<Level> dim = dimension(s, dimId);
            WebActor viewer = WebGame.actor(s, req.session());
            ServerLevel level = s.getLevel(dim);
            ClaimedChunkManagerImpl cm = WebGame.claims();
            boolean override = ClaimsWorldConfig.LOCATION_MODE_OVERRIDE.get();
            JsonArray arr = new JsonArray();
            if (level == null) {
                return arr;
            }
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() && !viewer.admin() && !p.getUUID().equals(viewer.id())) {
                    continue;
                }
                boolean visible = p.getUUID().equals(viewer.id()) || viewer.admin() || override;
                if (!visible && cm != null) {
                    ChunkTeamDataImpl data = cm.getOrCreateData(p);
                    visible = data != null && WebDto.canUse(data, viewer.id(), ChunkProperties.LOCATION_MODE);
                }
                if (visible) {
                    arr.add(Json.obj("uuid", p.getUUID(), "name", p.getGameProfile().getName(),
                            "x", round(p.getX()), "y", round(p.getY()), "z", round(p.getZ())));
                }
            }
            return arr;
        });
    }

    private static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    // ---------------------------------------------------------------- tiles

    private static Object tile(ApiRequest req, @Nullable TileStore tiles) {
        Matcher m = TILE.matcher(req.param("tile"));
        if (!m.matches()) {
            throw ApiException.badRequest("bad tile path");
        }
        if (tiles == null) {
            throw ApiException.notFound("no map data");
        }
        String dim = m.group(1).replaceFirst("~", ":");
        byte[] png = tiles.getTile(dim, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        if (png == null) {
            throw ApiException.notFound("no map data");
        }
        return ApiResponse.png(png).header("Cache-Control", "private, max-age=30");
    }
}
