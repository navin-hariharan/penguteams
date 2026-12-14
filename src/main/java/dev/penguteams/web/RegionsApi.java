package dev.penguteams.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.ClaimActions;
import dev.penguteams.claims.ClaimActions.Authority;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.RegionActions;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.core.config.Tristate;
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
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Named claims, claim mode, claim allowance and the team pool on the web panel. Rules, messages and logging come
 * from {@link RegionActions} and {@link ClaimActions}, the code the commands use; the claim is picked by team id and
 * claim id instead of by where the player stands.
 */
final class RegionsApi {
    private static final Router.Access S = Router.Access.SESSION;
    private static final Router.Access A = Router.Access.ADMIN;
    private static final RateLimiter LIMITER = new RateLimiter(40, 60_000L);
    private static final int MAX_NAME = 64;

    private RegionsApi() {
    }

    static void register(Router r) {
        r.get("/api/my/claims", S, RegionsApi::myClaims);
        r.post("/api/my/claim-mode", S, RegionsApi::claimMode);
        r.post("/api/teams/{id}/color", S, RegionsApi::color);
        r.get("/api/teams/{id}/regions", S, RegionsApi::teamRegions);
        r.get("/api/regions/{team}/{claim}", S, RegionsApi::detail);
        r.post("/api/regions/{team}/{claim}/rename", S, RegionsApi::rename);
        r.post("/api/regions/{team}/{claim}/settings", S, RegionsApi::settings);
        r.post("/api/regions/{team}/{claim}/trust", S, RegionsApi::grant);
        r.post("/api/regions/{team}/{claim}/trust/remove", S, RegionsApi::revoke);
        r.post("/api/regions/{team}/{claim}/trust/clear", S, RegionsApi::revokeAll);
        r.post("/api/regions/{team}/{claim}/abandon", S, RegionsApi::abandon);
        r.post("/api/regions/{team}/{claim}/listing", S, RegionsApi::setListing);
        r.post("/api/regions/{team}/{claim}/unlist", S, RegionsApi::unlist);
        r.post("/api/regions/{team}/{claim}/buy", S, RegionsApi::buy);
        r.get("/api/market", S, RegionsApi::market);
        r.post("/api/market/collect", S, RegionsApi::collect);
        r.post("/api/market/deals/{deal}/cancel", S, RegionsApi::cancelDeal);
        r.post("/api/regions/{team}/{claim}/transfer", A, RegionsApi::transfer);
        r.get("/api/admin/players/{uuid}/allowance", A, RegionsApi::adminAllowance);
        r.post("/api/admin/players/{uuid}/allowance", A, RegionsApi::adminAllowanceChange);
        r.post("/api/admin/players/{uuid}/playtime", A, RegionsApi::adminPlaytime);
    }

    static void prune() {
        LIMITER.prune();
    }

    private static void limit(ApiRequest req) {
        if (!LIMITER.tryAcquire(req.session().key())) {
            throw new ApiException(429, "too many requests, slow down");
        }
    }

    private static boolean operator(WebActor viewer) {
        return viewer.admin() || viewer.permissionLevel() >= Commands.LEVEL_GAMEMASTERS;
    }

    private static ClaimedChunkManagerImpl cm() {
        return WebGame.requireClaims();
    }

    // ---------------------------------------------------------------- DTOs

    private static String dimName(ClaimRegion r) {
        ResourceLocation rl = r.getDimension().location();
        return ClaimsApi.prettyName(rl);
    }

    /** {@code RegionDTO}: what anyone who can see the team's claims may know about a claim. */
    private static JsonObject region(ClaimRegion r, WebActor viewer) {
        int[] c = r.centre();
        ChunkTeamDataImpl data = r.ownerData();
        JsonObject flags = new JsonObject();
        for (ClaimRegion.Flag f : ClaimRegion.Flag.values()) {
            Tristate t = r.getFlag(f);
            flags.add(f.id, Json.obj("value", t == Tristate.DEFAULT ? "default" : t == Tristate.TRUE ? "allow" : "deny",
                    "teamDefault", RegionActions.teamDefault(r, f)));
        }
        int forced = 0;
        for (var chunk : r.getChunks()) {
            if (chunk.isForceLoaded()) {
                forced++;
            }
        }
        return Json.obj("id", r.getId(), "name", r.getName(), "displayName", r.hasName() ? r.getName() : "Claim #" + r.getId(),
                "team", WebDto.teamRef(data.getTeam()), "personal", data.getTeam().isPlayerTeam(),
                "dim", r.getDimension().location().toString(), "dimName", dimName(r),
                "chunks", r.size(), "forceLoaded", forced, "x", c[0], "z", c[1],
                "chunkX", Math.floorDiv(c[0], 16), "chunkZ", Math.floorDiv(c[1], 16),
                "created", r.getCreated(),
                "public", r.getPublicTrust() == null ? "none" : r.getPublicTrust().getSerializedName(),
                "flags", flags, "trustedCount", r.getTrustedPlayers().size(),
                "color", r.hasColor() ? String.format(java.util.Locale.ROOT, "#%06x", r.getColor()) : null,
                "effectiveColor", String.format(java.util.Locale.ROOT, "#%06x", r.effectiveColor()),
                "canEdit", ClaimActions.canEditRegion(r, viewer.id(), operator(viewer)),
                "listing", listing(r, viewer));
    }

    /** Sale / rent offer of a claim, or null. The renter's name is shown to everyone; paid time only to the renter and owners. */
    static JsonObject listing(ClaimRegion r, WebActor viewer) {
        dev.penguteams.claims.data.ClaimListing l = r.getListing();
        if (l == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        boolean rented = l.isRented(now);
        boolean insider = viewer.id().equals(l.renter) || ClaimActions.canEditRegion(r, viewer.id(), operator(viewer));
        return Json.obj("kind", l.kind.name().toLowerCase(Locale.ROOT), "item", l.item.toString(), "itemName", l.itemName(), "count", l.count,
                "periodDays", l.periodDays, "maxPeriods", l.maxPeriods, "open", l.open, "seller", l.sellerName,
                "rented", rented, "renter", rented ? l.renterName : null, "mine", rented && viewer.id().equals(l.renter),
                "paidUntil", rented && insider ? l.paidUntil : 0L,
                "terms", dev.penguteams.claims.ClaimMarket.terms(r), "periodsLeft", dev.penguteams.claims.ClaimMarket.periodsLeft(l, viewer.id(), now),
                "held", l.isHeld(now), "heldByMe", l.isHeld(now) && viewer.id().equals(l.heldFor),
                "heldFor", l.isHeld(now) && insider ? l.heldForName : null, "heldUntil", l.isHeld(now) ? l.heldUntil : 0L);
    }

    private static JsonArray trustEntries(Map<UUID, TrustedPlayer> map, Authority authority) {
        TeamManagerImpl tm = WebGame.teams();
        List<TrustedPlayer> entries = new ArrayList<>(map.values());
        entries.sort(Comparator.comparingInt((TrustedPlayer e) -> -e.level().ordinal())
                .thenComparing(e -> ClaimActions.currentName(e).toLowerCase(Locale.ROOT)));
        JsonArray arr = new JsonArray();
        for (TrustedPlayer e : entries) {
            arr.add(Json.obj("uuid", e.id(), "name", ClaimActions.currentName(e), "online", tm.isPlayerOnline(e.id()),
                    "level", e.level().getSerializedName(), "editable", authority != null && authority.canChange(e.level())));
        }
        return arr;
    }

    /** Full detail of one claim; the trust lists only for members, trusted players and operators. */
    private static JsonObject detail(ClaimRegion r, WebActor viewer) {
        JsonObject o = region(r, viewer);
        ChunkTeamDataImpl data = r.ownerData();
        boolean op = operator(viewer);
        boolean canSeeTrust = ClaimActions.canViewTrust(data, viewer.id(), op) || r.getTrustLevel(viewer.id()) != null;
        Authority authority = ClaimActions.authority(r, viewer.id(), op);
        o.addProperty("canSeeTrust", canSeeTrust);
        o.addProperty("canManageTrust", authority.canManage());
        o.addProperty("canTransfer", viewer.admin());
        if (canSeeTrust) {
            o.add("trusted", trustEntries(r.getTrustedPlayers(), authority));
            o.add("teamTrusted", trustEntries(data.getTrustedPlayers(), null));
        }
        TrustLevel mine = r.getTrustLevel(viewer.id());
        TrustLevel teamMine = data.getTrustLevel(viewer.id());
        o.addProperty("myTrust", mine == null ? null : mine.getSerializedName());
        o.addProperty("myTeamTrust", teamMine == null ? null : teamMine.getSerializedName());
        o.addProperty("member", data.isTeamMember(viewer.id()));
        JsonArray levels = new JsonArray();
        for (TrustLevel l : TrustLevel.values()) {
            levels.add(Json.obj("id", l.getSerializedName(), "name", l.getDisplayName().getString(), "grantable", authority.canGrant(l)));
        }
        o.add("levels", levels);
        return o;
    }

    private static JsonObject allowance(ChunkTeamDataImpl personal, UUID id) {
        ServerPlayer online = WebGame.server().getPlayerList().getPlayer(id);
        RegionActions.Allowance a = RegionActions.allowance(personal, online);
        return Json.obj("playtimeEnabled", a.playtimeEnabled(), "start", a.start(), "playtime", a.playtime(), "base", a.base(),
                "bonus", a.bonus(), "total", a.total(), "activeHours", Math.round(a.activeMinutes() / 6D) / 10D,
                "perHour", a.perHour(), "cap", a.cap(), "nextMinutes", a.nextMinutes(),
                "personalUsed", a.personalUsed(), "team", a.team() == null ? null : WebDto.teamRef(a.team()),
                "teamUsed", a.teamUsed(), "teamLimit", a.teamLimit(), "contribution", a.contribution());
    }

    /** What each member of a party adds to its claim limit. */
    private static JsonObject pool(ChunkTeamDataImpl party) {
        TeamManagerImpl tm = WebGame.teams();
        JsonArray members = new JsonArray();
        List<UUID> ids = new ArrayList<>(party.getTeam().getMembers());
        ids.sort(Comparator.comparing(id -> WebGame.playerName(id).toLowerCase(Locale.ROOT)));
        for (UUID id : ids) {
            ChunkTeamDataImpl personal = cm().getPersonalData(id);
            if (personal == null) {
                continue;
            }
            RegionActions.Allowance a = RegionActions.allowance(personal, WebGame.server().getPlayerList().getPlayer(id));
            members.add(Json.obj("uuid", id, "name", WebGame.playerName(id), "online", tm.isPlayerOnline(id),
                    "allowance", a.total(), "personalUsed", a.personalUsed(), "contribution", a.contribution()));
        }
        return Json.obj("mode", ClaimsWorldConfig.POOL_MEMBER_CHUNKS.get() ? "pool" : ClaimsWorldConfig.PARTY_LIMIT_MODE.get().name().toLowerCase(Locale.ROOT),
                "used", party.getClaimedChunks().size(), "limit", party.getMaxClaimChunks(),
                "hardCap", ClaimsWorldConfig.HARD_TEAM_CLAIM_LIMIT.get(), "members", members);
    }

    private static JsonObject group(ChunkTeamDataImpl data, WebActor viewer, String kind) {
        List<ClaimRegion> regions = new ArrayList<>(data.getRegions());
        regions.sort(Comparator.comparing((ClaimRegion r) -> r.getDimension().location().toString()).thenComparingInt(ClaimRegion::getId));
        JsonArray arr = new JsonArray();
        for (ClaimRegion r : regions) {
            arr.add(region(r, viewer));
        }
        JsonObject o = Json.obj("kind", kind, "team", WebDto.teamRef(data.getTeam()), "regions", arr,
                "claimed", data.getClaimedChunks().size(), "limit", data.getTeam().isServerTeam() ? -1 : data.getMaxClaimChunks());
        if (data.getTeam().isPartyTeam()) {
            o.add("pool", pool(data));
        }
        if (dev.penguteams.claims.ClaimExpiry.enabled() && !data.getTeam().isServerTeam()) {
            o.add("expiry", Json.obj("releaseAt", dev.penguteams.claims.ClaimExpiry.releaseAt(data), "lastActive", data.getLastLoginTime(),
                    "online", !data.getTeam().getOnlineMembers().isEmpty()));
        }
        return o;
    }

    // ---------------------------------------------------------------- lookups

    private static ClaimRegion lookup(ApiRequest req) {
        Team team = WebGame.team(req.param("team"));
        int id;
        try {
            id = Integer.parseInt(req.param("claim"));
        } catch (NumberFormatException ex) {
            throw ApiException.notFound("claim not found");
        }
        ClaimRegion r = cm().getOrCreateData(team).getRegion(id);
        if (r == null) {
            throw ApiException.notFound("claim not found");
        }
        return r;
    }

    /** Claims are visible to whoever may see the team's claims on the map, and to anyone trusted in them. */
    private static ClaimRegion visible(ApiRequest req, WebActor viewer) {
        ClaimRegion r = lookup(req);
        if (!WebDto.canSeeClaims(r.ownerData(), viewer) && r.getTrustLevel(viewer.id()) == null
                && r.ownerData().getTrustLevel(viewer.id()) == null && !operator(viewer)) {
            throw ApiException.forbidden("you can't see this claim");
        }
        return r;
    }

    private static JsonObject outcome(ClaimActions.Outcome o, ClaimRegion r, WebActor viewer) {
        if (!o.success()) {
            return Json.refused(o.message().getString());
        }
        String msg = o.message().getString();
        if (o.note() != null) {
            msg += "\n" + o.note().getString();
        }
        JsonObject res = Json.obj("ok", true, "message", msg, "count", o.count());
        // the claim may be gone (abandoned, moved) after the action
        ClaimRegion now = r.ownerData().getRegion(r.getId());
        if (now == r) {
            res.add("claim", detail(r, viewer));
        }
        return res;
    }

    // ---------------------------------------------------------------- my claims

    private static Object myClaims(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimedChunkManagerImpl m = cm();
            ChunkTeamDataImpl personal = m.getPersonalData(viewer.id());
            ChunkTeamDataImpl effective = WebGame.teams().getTeamForPlayerID(viewer.id()).map(m::getOrCreateData).orElse(null);
            JsonArray groups = new JsonArray();
            if (personal != null) {
                groups.add(group(personal, viewer, "personal"));
            }
            if (effective != null && effective != personal) {
                groups.add(group(effective, viewer, "team"));
            }
            Boolean mode = RegionActions.claimMode(m, viewer.id());
            JsonArray colors = new JsonArray();
            Team mineP = WebGame.teams().getPersonalTeamForPlayerID(viewer.id());
            if (mineP != null) {
                colors.add(Json.obj("kind", "personal", "team", WebDto.teamRef(mineP), "canColor", true));
            }
            WebGame.teams().getTeamForPlayerID(viewer.id()).filter(Team::isPartyTeam).ifPresent(p ->
                    colors.add(Json.obj("kind", "team", "team", WebDto.teamRef(p),
                            "canColor", dev.penguteams.claims.ClaimPanel.canColor(p, viewer.id(), viewer.admin()))));
            JsonObject o = Json.obj("groups", groups, "colors", colors,
                    "mode", mode == null ? null : mode ? "personal" : "team",
                    "personalClaimsEnabled", ClaimsWorldConfig.PERSONAL_CLAIMS_ENABLED.get(),
                    "idleDays", ClaimsWorldConfig.MAX_IDLE_DAYS_BEFORE_UNCLAIM.get(),
                    "allowance", personal == null ? null : allowance(personal, viewer.id()));
            return o;
        });
    }

    private static Object color(ApiRequest req) {
        String value = req.bodyString("color");
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team team = WebGame.team(req.param("id"));
            if (team.isServerTeam() ? !viewer.admin() : !dev.penguteams.claims.ClaimPanel.canColor(team, viewer.id(), viewer.admin())) {
                return Json.refused(WebGame.tr("penguteams.claims.color.officer_only"));
            }
            dev.penguteams.core.icon.Color4I c = dev.penguteams.claims.ClaimColors.parse(value);
            if (c == null) {
                return Json.refused(WebGame.tr("penguteams.claims.color.bad", value));
            }
            dev.penguteams.claims.ClaimColors.set(team, c);
            String hex = dev.penguteams.claims.ClaimColors.hex(c);
            return Json.obj("ok", true, "color", hex, "message", team.isPlayerTeam()
                    ? WebGame.tr("penguteams.claims.color.set_personal", hex)
                    : WebGame.tr("penguteams.claims.color.set_team", WebDto.name(team), hex));
        });
    }

    private static Object claimMode(ApiRequest req) {
        String mode = req.bodyString("mode");
        if (!mode.equals("personal") && !mode.equals("team")) {
            throw ApiException.badRequest("mode must be personal or team");
        }
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimActions.Outcome o = RegionActions.setClaimMode(cm(), viewer.id(), mode.equals("personal"));
            return o.success() ? Json.obj("ok", true, "message", o.message().getString(), "mode", mode) : Json.refused(o.message().getString());
        });
    }

    private static Object teamRegions(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            Team team = WebGame.team(req.param("id"));
            ChunkTeamDataImpl data = cm().getOrCreateData(team);
            if (!WebDto.canSeeClaims(data, viewer) && !operator(viewer)) {
                throw ApiException.forbidden("you can't see this team's claims");
            }
            return group(data, viewer, team.isPlayerTeam() ? "personal" : "team");
        });
    }

    // ---------------------------------------------------------------- market

    private static Object setListing(ApiRequest req) {
        String kind = req.bodyString("kind");
        String item = req.bodyString("item");
        int count = req.body().has("count") ? req.body().get("count").getAsInt() : 0;
        int days = req.body().has("days") ? req.body().get("days").getAsInt() : 1;
        int periods = req.body().has("maxPeriods") ? req.body().get("maxPeriods").getAsInt() : 1;
        if (!kind.equals("sale") && !kind.equals("rent")) {
            throw ApiException.badRequest("kind must be sale or rent");
        }
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            return outcome(dev.penguteams.claims.ClaimMarket.list(r, viewer.id(), viewer.name(), operator(viewer),
                    kind.equals("sale") ? dev.penguteams.claims.data.ClaimListing.Kind.SALE : dev.penguteams.claims.data.ClaimListing.Kind.RENT,
                    item, count, days, periods), r, viewer);
        });
    }

    private static Object unlist(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            return outcome(dev.penguteams.claims.ClaimMarket.unlist(r, viewer.id(), operator(viewer)), r, viewer);
        });
    }

    /**
     * Accepting a deal on the web never pays: it saves a pending deal that the player confirms in game (they get
     * Confirm / Cancel buttons in chat right away when online, else at their next login). The client sends the
     * {@code terms} it showed, so a price change in between is refused instead of charged.
     */
    private static Object buy(ApiRequest req) {
        int periods = req.body().has("periods") ? req.body().get("periods").getAsInt() : 1;
        String terms = req.body().has("terms") ? req.bodyString("terms") : null;
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = lookup(req);
            ClaimActions.Outcome o = dev.penguteams.claims.ClaimMarket.request(viewer.id(), viewer.name(), r, periods, terms);
            return o.success() ? Json.obj("ok", true, "pending", true, "online", viewer.isOnline(), "message", o.message().getString())
                    : Json.refused(o.message().getString());
        });
    }

    private static Object cancelDeal(ApiRequest req) {
        int id;
        try {
            id = Integer.parseInt(req.param("deal"));
        } catch (NumberFormatException ex) {
            throw ApiException.notFound("deal not found");
        }
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimActions.Outcome o = dev.penguteams.claims.ClaimMarket.cancel(viewer.id(), id);
            return o.success() ? Json.obj("ok", true, "message", o.message().getString()) : Json.refused(o.message().getString());
        });
    }

    private static Object collect(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            if (viewer.player() == null) {
                return Json.refused(WebGame.tr("penguteams.web.error.market_offline"));
            }
            ClaimActions.Outcome o = dev.penguteams.claims.ClaimMarket.collect(viewer.player());
            return o.success() ? Json.obj("ok", true, "message", o.message().getString()) : Json.refused(o.message().getString());
        });
    }

    /** Everything for sale or rent, the viewer's rentals and payouts, and whether they are online (needed to pay). */
    private static Object market(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimedChunkManagerImpl m = cm();
            JsonArray offers = new JsonArray();
            JsonArray mine = new JsonArray();
            long now = System.currentTimeMillis();
            for (Team t : WebGame.teams().getTeams()) {
                ChunkTeamDataImpl data = m.getDataIfLoaded(t.getId());
                if (data == null) {
                    continue;
                }
                for (ClaimRegion r : data.getRegions()) {
                    dev.penguteams.claims.data.ClaimListing l = r.getListing();
                    if (l == null) {
                        continue;
                    }
                    boolean myRental = viewer.id().equals(l.renter) && l.isRented(now);
                    boolean owner = ClaimActions.canEditRegion(r, viewer.id(), false);
                    if (myRental || owner) {
                        mine.add(region(r, viewer));
                    }
                    if (l.open && !myRental && !owner) {
                        offers.add(region(r, viewer));
                    }
                }
            }
            JsonArray payouts = new JsonArray();
            ChunkTeamDataImpl own = m.getPersonalData(viewer.id());
            if (own != null) {
                own.getMarketPayouts().forEach((id, n) -> {
                    net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id);
                    String name = rl == null ? id : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl)
                            .map(i -> new net.minecraft.world.item.ItemStack(i).getHoverName().getString()).orElse(id);
                    payouts.add(Json.obj("item", id, "itemName", name, "count", n));
                });
            }
            JsonArray deals = new JsonArray();
            JsonArray log = new JsonArray();
            if (own != null) {
                for (ChunkTeamDataImpl.PendingDeal d : own.getPendingDeals()) {
                    ClaimRegion dr = dev.penguteams.claims.ClaimMarket.regionOf(m, d);
                    boolean valid = dr != null && dr.getListing() != null && dr.getListing().open && d.terms().equals(dev.penguteams.claims.ClaimMarket.terms(dr));
                    deals.add(Json.obj("id", d.id(), "claim", d.claimName(), "price", d.priceText(), "rent", d.rent(), "periods", d.periods(),
                            "created", d.created(), "expires", d.expires(), "valid", valid,
                            "team", d.team().toString(), "region", d.region()));
                }
                List<ChunkTeamDataImpl.MarketLogEntry> entries = new ArrayList<>(own.getMarketLog());
                java.util.Collections.reverse(entries);
                for (ChunkTeamDataImpl.MarketLogEntry e : entries) {
                    log.add(Json.obj("time", e.time(), "text", e.text().getString()));
                }
            }
            return Json.obj("enabled", ClaimsWorldConfig.MARKET_ENABLED.get(), "online", viewer.isOnline(),
                    "offers", offers, "mine", mine, "payouts", payouts, "deals", deals, "log", log,
                    "holdHours", dev.penguteams.claims.ClaimMarket.holdHours(),
                    "maxPrice", dev.penguteams.claims.ClaimMarket.MAX_PRICE, "maxPeriodDays", dev.penguteams.claims.ClaimMarket.MAX_PERIOD_DAYS,
                    "maxPeriods", dev.penguteams.claims.ClaimMarket.MAX_PERIODS);
        });
    }

    // ---------------------------------------------------------------- one claim

    private static Object detail(ApiRequest req) {
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            return detail(visible(req, viewer), viewer);
        });
    }

    private static Object rename(ApiRequest req) {
        String name = req.bodyString("name");
        if (name.length() > 200) {
            throw ApiException.badRequest("name too long");
        }
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            return outcome(RegionActions.rename(r, viewer.id(), viewer.name(), operator(viewer), name), r, viewer);
        });
    }

    private static Object settings(ApiRequest req) {
        JsonObject flags = req.body().has("flags") && req.body().get("flags").isJsonObject() ? req.body().getAsJsonObject("flags") : new JsonObject();
        String pub = req.body().has("public") && !req.body().get("public").isJsonNull() ? req.body().get("public").getAsString() : null;
        String colorArg = req.body().has("color") ? (req.body().get("color").isJsonNull() ? "reset" : req.body().get("color").getAsString()) : null;
        Map<ClaimRegion.Flag, Tristate> changes = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : flags.entrySet()) {
            ClaimRegion.Flag f = ClaimRegion.Flag.byName(e.getKey());
            String v = e.getValue().isJsonNull() ? "default" : e.getValue().getAsString();
            Tristate t = switch (v) {
                case "allow" -> Tristate.TRUE;
                case "deny" -> Tristate.FALSE;
                case "default" -> Tristate.DEFAULT;
                default -> null;
            };
            if (f == null || t == null) {
                throw ApiException.badRequest("flags: explosions|mob_griefing|messages = allow|deny|default");
            }
            changes.put(f, t);
        }
        TrustLevel pubLevel = null;
        if (pub != null && !pub.equals("none")) {
            pubLevel = TrustLevel.byName(pub);
            if (pubLevel == null || pubLevel == TrustLevel.MANAGER) {
                throw ApiException.badRequest("public must be none, access, container or build");
            }
        }
        TrustLevel publicLevel = pubLevel;
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            boolean op = operator(viewer);
            List<String> messages = new ArrayList<>();
            for (Map.Entry<ClaimRegion.Flag, Tristate> e : changes.entrySet()) {
                ClaimActions.Outcome o = RegionActions.setFlag(r, viewer.id(), op, e.getKey(), e.getValue());
                if (!o.success()) {
                    return Json.refused(o.message().getString());
                }
                messages.add(o.message().getString());
            }
            if (colorArg != null) {
                ClaimActions.Outcome o = RegionActions.setColor(r, viewer.id(), op, colorArg);
                if (!o.success()) {
                    return Json.refused(o.message().getString());
                }
                messages.add(o.message().getString());
            }
            if (pub != null) {
                ClaimActions.Outcome o = RegionActions.setPublic(r, viewer.id(), op, publicLevel);
                if (!o.success()) {
                    return Json.refused(o.message().getString());
                }
                messages.add(o.message().getString());
            }
            JsonObject res = Json.obj("ok", true, "message", String.join("\n", messages));
            res.add("claim", detail(r, viewer));
            return res;
        });
    }

    private static Object grant(ApiRequest req) {
        String playerArg = req.bodyString("player");
        TrustLevel level = TrustLevel.byName(req.bodyString("level"));
        if (level == null) {
            throw ApiException.badRequest("level must be one of access, container, build, manager");
        }
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            Authority authority = ClaimActions.authority(r, viewer.id(), operator(viewer));
            ClaimActions.Outcome pre = ClaimActions.checkGrant(r, authority, level);
            if (pre != null) {
                return Json.refused(pre.message().getString());
            }
            Optional<GameProfile> target = playerArg.length() > MAX_NAME ? Optional.empty() : WebGame.findPlayer(s, playerArg);
            if (target.isEmpty()) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
            }
            return outcome(ClaimActions.grant(s, r, authority, viewer.profile(), named(target.get()), level), r, viewer);
        });
    }

    private static Object revoke(ApiRequest req) {
        String playerArg = req.bodyString("player");
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            Authority authority = ClaimActions.authority(r, viewer.id(), operator(viewer));
            ClaimActions.Outcome pre = ClaimActions.checkManage(r, authority);
            if (pre != null) {
                return Json.refused(pre.message().getString());
            }
            GameProfile target = findTrusted(s, r, playerArg);
            if (target == null) {
                return Json.refused(WebGame.tr("penguteams.web.error.unknown_player", playerArg));
            }
            return outcome(ClaimActions.revoke(s, r, authority, viewer.profile(), target), r, viewer);
        });
    }

    private static Object revokeAll(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            Authority authority = ClaimActions.authority(r, viewer.id(), operator(viewer));
            return outcome(ClaimActions.revokeAll(s, r, authority, viewer.profile()), r, viewer);
        });
    }

    private static Object abandon(ApiRequest req) {
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = visible(req, viewer);
            if (!viewer.admin() && !WebConfig.ALLOW_NON_OP_CLAIM_EDITING.get()) {
                return Json.refused(WebGame.tr("penguteams.web.error.claims_read_only"));
            }
            ChunkTeamDataImpl data = r.ownerData();
            ClaimActions.Outcome o = RegionActions.abandon(viewer.source(), r, viewer.id(), operator(viewer));
            if (o.success()) {
                SendGeneralDataPayload.send(data, data.getTeam().getOnlineMembers());
                WebModule.publishTeam(data.getTeam().getId());
            }
            return o.success() ? Json.obj("ok", true, "message", o.message().getString(), "count", o.count()) : Json.refused(o.message().getString());
        });
    }

    private static Object transfer(ApiRequest req) {
        String teamArg = req.bodyString("team");
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ClaimRegion r = lookup(req);
            Team to = resolveTeam(s, teamArg);
            ChunkTeamDataImpl from = r.ownerData();
            ChunkTeamDataImpl toData = cm().getOrCreateData(to);
            ClaimActions.Outcome o = RegionActions.transfer(r, toData, viewer.name() + " (web)");
            if (o.success()) {
                SendGeneralDataPayload.send(from, from.getTeam().getOnlineMembers());
                SendGeneralDataPayload.send(toData, to.getOnlineMembers());
                WebModule.publishTeam(from.getTeam().getId());
                WebModule.publishTeam(to.getId());
            }
            return o.success() ? Json.obj("ok", true, "message", o.message().getString(), "count", o.count()) : Json.refused(o.message().getString());
        });
    }

    /** A team id, or a player name / UUID meaning that player's personal team. */
    private static Team resolveTeam(MinecraftServer s, String arg) {
        UUID id = WebGame.parseUuid(arg);
        if (id != null) {
            Optional<Team> t = WebGame.teams().getTeamByID(id);
            if (t.isPresent()) {
                return t.get();
            }
        }
        Optional<GameProfile> p = WebGame.findPlayer(s, arg);
        if (p.isPresent()) {
            Optional<Team> t = WebGame.teams().getPlayerTeamForPlayerID(p.get().getId()).map(x -> (Team) x);
            if (t.isPresent()) {
                return t.get();
            }
        }
        for (Team t : WebGame.teams().getTeams()) {
            if (WebDto.name(t).equalsIgnoreCase(arg.trim()) || t.getShortName().equalsIgnoreCase(arg.trim())) {
                return t;
            }
        }
        throw ApiException.notFound("team not found");
    }

    // ---------------------------------------------------------------- admin: allowance

    private static ChunkTeamDataImpl personalOf(String uuidArg) {
        UUID id = WebGame.parseUuid(uuidArg);
        ChunkTeamDataImpl personal = id == null ? null : cm().getPersonalData(id);
        if (personal == null) {
            throw ApiException.notFound("player not found");
        }
        return personal;
    }

    private static Object adminAllowance(ApiRequest req) {
        return WebGame.call(s -> {
            ChunkTeamDataImpl personal = personalOf(req.param("uuid"));
            UUID id = personal.getTeamId();
            JsonObject o = allowance(personal, id);
            o.add("player", WebDto.person(WebGame.teams(), id));
            return o;
        });
    }

    private static Object adminAllowanceChange(ApiRequest req) {
        String action = req.bodyString("action");
        int chunks = req.bodyInt("chunks", Integer.MIN_VALUE);
        if (chunks == Integer.MIN_VALUE || Math.abs((long) chunks) > 1_000_000) {
            throw ApiException.badRequest("chunks must be a number");
        }
        RegionActions.Change change;
        int amount = chunks;
        switch (action) {
            case "give" -> change = RegionActions.Change.ADD;
            case "take" -> {
                change = RegionActions.Change.ADD;
                amount = -chunks;
            }
            case "set" -> change = RegionActions.Change.SET_TOTAL;
            case "set_bonus" -> change = RegionActions.Change.SET_BONUS;
            default -> throw ApiException.badRequest("action must be give, take, set or set_bonus");
        }
        if ((action.equals("give") || action.equals("take") || action.equals("set")) && chunks < 0) {
            throw ApiException.badRequest("chunks must not be negative");
        }
        RegionActions.Change c = change;
        int a = amount;
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ChunkTeamDataImpl personal = personalOf(req.param("uuid"));
            UUID id = personal.getTeamId();
            GameProfile profile = new GameProfile(id, WebGame.playerName(id));
            ClaimActions.Outcome o = RegionActions.changeAllowance(s, personal, profile, a, c, viewer.name() + " (web)");
            WebModule.publishTeam(id);
            JsonObject res = Json.obj("ok", true, "message", o.message().getString());
            res.add("allowance", allowance(personal, id));
            return res;
        });
    }

    private static Object adminPlaytime(ApiRequest req) {
        double hours;
        try {
            hours = req.body().get("hours").getAsDouble();
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("hours must be a number");
        }
        boolean add = "add".equals(req.bodyStringOrNull("mode"));
        if (Double.isNaN(hours) || Math.abs(hours) > 1_000_000 || !add && hours < 0) {
            throw ApiException.badRequest("hours out of range");
        }
        double h = hours;
        limit(req);
        return WebGame.call(s -> {
            WebActor viewer = WebGame.actor(s, req.session());
            ChunkTeamDataImpl personal = personalOf(req.param("uuid"));
            UUID id = personal.getTeamId();
            GameProfile profile = new GameProfile(id, WebGame.playerName(id));
            ClaimActions.Outcome o = RegionActions.setPlaytime(s, personal, profile, h, add, viewer.name() + " (web)");
            WebModule.publishTeam(id);
            JsonObject res = Json.obj("ok", true, "message", o.message().getString());
            res.add("allowance", allowance(personal, id));
            return res;
        });
    }

    // ---------------------------------------------------------------- helpers

    private static GameProfile named(GameProfile p) {
        String name = p.getName();
        return name == null || name.isEmpty() ? new GameProfile(p.getId(), WebGame.playerName(p.getId())) : p;
    }

    private static GameProfile findTrusted(MinecraftServer s, ClaimRegion r, String arg) {
        if (arg == null || arg.isEmpty() || arg.length() > MAX_NAME) {
            return null;
        }
        UUID id = WebGame.parseUuid(arg);
        for (TrustedPlayer e : r.getTrustedPlayers().values()) {
            if (e.id().equals(id) || ClaimActions.currentName(e).equalsIgnoreCase(arg) || e.name().equalsIgnoreCase(arg)) {
                return new GameProfile(e.id(), ClaimActions.currentName(e));
            }
        }
        return WebGame.findPlayer(s, arg).map(RegionsApi::named).orElse(null);
    }
}
