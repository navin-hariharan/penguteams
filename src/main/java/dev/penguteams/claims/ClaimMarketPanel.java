package dev.penguteams.claims;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimListing;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.MarketPanelPayload;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The in-game claim market screen: what is for sale or rent, the player's own claims (to sell or rent out), the deals
 * they accepted on the web that wait for confirmation, and their earnings. Every action goes through
 * {@link ClaimMarket}, exactly like the commands and the web panel, so the rules are the same everywhere.
 * Server thread only.
 */
public final class ClaimMarketPanel {
    private static final int MAX_ROWS = 200;

    private ClaimMarketPanel() {
    }

    /** True when the player's client has the mod (and so can show the screen). */
    public static boolean canOpen(ServerPlayer p) {
        return p.connection != null && p.connection.hasChannel(MarketPanelPayload.TYPE);
    }

    public static void open(ServerPlayer p) {
        handle(p, "info", "", true);
    }

    /** Applies {@code action} and sends the player the fresh market (and the outcome). */
    public static void handle(ServerPlayer p, String action, String arg, boolean open) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            return;
        }
        String a = action == null ? "info" : action.toLowerCase(Locale.ROOT);
        ClaimActions.Outcome outcome = null;
        try {
            JsonObject args = arg == null || arg.isBlank() ? new JsonObject() : JsonParser.parseString(arg).getAsJsonObject();
            outcome = apply(p, m, a, args);
        } catch (RuntimeException ex) {
            ClaimsModule.LOGGER.warn("Market action {} failed for {}: {}", a, p.getGameProfile().getName(), ex.toString());
            outcome = ClaimActions.Outcome.fail("penguteams.claims.panel.error");
        }
        JsonObject o = describe(p, m);
        o.addProperty("open", open);
        if (outcome != null) {
            o.addProperty("ok", outcome.success());
            o.addProperty("message", outcome.message().getString());
        }
        NetworkHelper.sendTo(p, new MarketPanelPayload(o.toString()));
    }

    @Nullable
    private static ClaimActions.Outcome apply(ServerPlayer p, ClaimedChunkManagerImpl m, String action, JsonObject a) {
        boolean op = dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(p);
        return switch (action) {
            case "info" -> null;
            case "buy" -> {
                ClaimRegion r = region(m, a);
                yield r == null ? gone() : ClaimMarket.buy(p, r, Math.max(1, num(a, "periods", 1)), str(a, "terms"));
            }
            case "confirm" -> ClaimMarket.confirm(p, num(a, "deal", 0));
            case "cancel" -> ClaimMarket.cancel(p.getUUID(), num(a, "deal", 0));
            case "collect" -> ClaimMarket.collect(p);
            case "list" -> {
                ClaimRegion r = region(m, a);
                if (r == null) {
                    yield gone();
                }
                ClaimListing.Kind kind = "rent".equals(str(a, "kind")) ? ClaimListing.Kind.RENT : ClaimListing.Kind.SALE;
                yield ClaimMarket.list(r, p.getUUID(), p.getGameProfile().getName(), op, kind, str(a, "item"),
                        num(a, "count", 0), num(a, "days", 1), num(a, "periods", 1));
            }
            case "unlist" -> {
                ClaimRegion r = region(m, a);
                yield r == null ? gone() : ClaimMarket.unlist(r, p.getUUID(), op);
            }
            default -> ClaimActions.Outcome.fail("penguteams.claims.panel.error");
        };
    }

    private static ClaimActions.Outcome gone() {
        return ClaimActions.Outcome.fail("penguteams.claims.market.claim_gone");
    }

    @Nullable
    private static ClaimRegion region(ClaimedChunkManagerImpl m, JsonObject a) {
        UUID team;
        try {
            team = UUID.fromString(str(a, "team"));
        } catch (IllegalArgumentException ex) {
            return null;
        }
        ChunkTeamDataImpl data = m.getDataIfLoaded(team);
        return data == null ? null : data.getRegion(num(a, "region", -1));
    }

    // ---------------------------------------------------------------- data for the screen

    static JsonObject describe(ServerPlayer p, ClaimedChunkManagerImpl m) {
        long now = System.currentTimeMillis();
        boolean op = dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(p);
        UUID me = p.getUUID();
        JsonObject o = new JsonObject();
        o.addProperty("enabled", ClaimsWorldConfig.MARKET_ENABLED.get());
        o.addProperty("holdHours", ClaimMarket.holdHours());
        o.addProperty("maxPrice", ClaimMarket.MAX_PRICE);
        o.addProperty("maxPeriodDays", ClaimMarket.MAX_PERIOD_DAYS);
        o.addProperty("maxPeriods", ClaimMarket.MAX_PERIODS);
        ItemStack held = p.getMainHandItem();
        o.addProperty("heldItem", held.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(held.getItem()).toString());

        JsonArray offers = new JsonArray();
        JsonArray rentals = new JsonArray();
        for (Team t : TeamsAPI.api().getManager().getTeams()) {
            ChunkTeamDataImpl data = m.getDataIfLoaded(t.getId());
            if (data == null) {
                continue;
            }
            for (ClaimRegion r : data.getRegions()) {
                ClaimListing l = r.getListing();
                if (l == null) {
                    continue;
                }
                boolean mine = l.isRented(now) && me.equals(l.renter);
                boolean owner = t.isMember(me) || t.getId().equals(me);
                if (mine) {
                    rentals.add(claimJson(p, r, l, now));
                } else if (l.open && !owner && offers.size() < MAX_ROWS) {
                    offers.add(claimJson(p, r, l, now));
                }
            }
        }
        o.add("offers", offers);
        o.add("rentals", rentals);

        // claims the player may sell or rent out: their personal claims and their party's (when they may edit them)
        JsonArray own = new JsonArray();
        Set<ChunkTeamDataImpl> sources = new LinkedHashSet<>();
        ChunkTeamDataImpl personal = m.getPersonalData(me);
        if (personal != null) {
            sources.add(personal);
        }
        TeamsAPI.api().getManager().getTeamForPlayer(p).map(m::getOrCreateData).ifPresent(sources::add);
        ClaimedChunkImpl here = m.getChunk(new ChunkDimPos(p));
        ClaimRegion hereRegion = here == null ? null : here.getRegion();
        for (ChunkTeamDataImpl data : sources) {
            List<ClaimRegion> regions = new ArrayList<>(data.getRegions());
            regions.sort((x, y) -> x.getDisplayComponent().getString().compareToIgnoreCase(y.getDisplayComponent().getString()));
            for (ClaimRegion r : regions) {
                if (own.size() >= MAX_ROWS || !ClaimActions.canEditRegion(r, me, op)) {
                    continue;
                }
                JsonObject c = claimJson(p, r, r.getListing(), now);
                c.addProperty("here", r == hereRegion);
                c.addProperty("personal", data.getTeam().isPlayerTeam());
                own.add(c);
            }
        }
        o.add("own", own);

        JsonArray deals = new JsonArray();
        JsonArray payouts = new JsonArray();
        JsonArray log = new JsonArray();
        if (personal != null) {
            for (ChunkTeamDataImpl.PendingDeal d : personal.getPendingDeals()) {
                ClaimRegion r = ClaimMarket.regionOf(m, d);
                ClaimListing l = r == null ? null : r.getListing();
                boolean valid = l != null && l.open && d.terms().equals(ClaimMarket.terms(r));
                JsonObject j = new JsonObject();
                j.addProperty("id", d.id());
                j.addProperty("claim", d.claimName());
                j.addProperty("price", d.priceText());
                j.addProperty("rent", d.rent());
                j.addProperty("periods", d.periods());
                j.addProperty("left", Math.max(0L, d.expires() - now) / 1000L);
                j.addProperty("valid", valid);
                if (valid) {
                    int need = ClaimMarket.totalFor(l, d.periods());
                    j.addProperty("need", need);
                    j.addProperty("have", ClaimMarket.countItems(p.getInventory(), l.itemType()));
                    j.addProperty("itemName", l.itemName());
                }
                deals.add(j);
            }
            personal.getMarketPayouts().forEach((id, n) -> {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                JsonObject j = new JsonObject();
                j.addProperty("item", id);
                j.addProperty("itemName", rl == null ? id : BuiltInRegistries.ITEM.getOptional(rl).map(i -> new ItemStack(i).getHoverName().getString()).orElse(id));
                j.addProperty("count", n);
                payouts.add(j);
            });
            List<ChunkTeamDataImpl.MarketLogEntry> entries = new ArrayList<>(personal.getMarketLog());
            Collections.reverse(entries);
            for (ChunkTeamDataImpl.MarketLogEntry e : entries.subList(0, Math.min(10, entries.size()))) {
                JsonObject j = new JsonObject();
                j.addProperty("ago", Math.max(0L, now - e.time()) / 1000L);
                j.addProperty("text", e.text().getString());
                log.add(j);
            }
            personal.markMarketLogSeen();
        }
        o.add("deals", deals);
        o.add("payouts", payouts);
        o.add("log", log);
        return o;
    }

    private static JsonObject claimJson(ServerPlayer p, ClaimRegion r, @Nullable ClaimListing l, long now) {
        JsonObject c = new JsonObject();
        c.addProperty("team", r.ownerData().getTeamId().toString());
        c.addProperty("region", r.getId());
        c.addProperty("name", r.getDisplayComponent().getString());
        c.addProperty("owner", r.ownerData().getTeam().getDisplayName());
        c.addProperty("chunks", r.size());
        c.addProperty("dim", r.getDimension().location().getPath());
        int[] centre = r.centre();
        c.addProperty("x", centre[0]);
        c.addProperty("z", centre[1]);
        if (l != null) {
            JsonObject j = new JsonObject();
            j.addProperty("kind", l.kind.name().toLowerCase(Locale.ROOT));
            j.addProperty("item", l.item.toString());
            j.addProperty("itemName", l.itemName());
            j.addProperty("count", l.count);
            j.addProperty("periodDays", l.periodDays);
            j.addProperty("maxPeriods", l.maxPeriods);
            j.addProperty("open", l.open);
            j.addProperty("terms", ClaimMarket.terms(r));
            j.addProperty("rented", l.isRented(now));
            j.addProperty("renter", l.isRented(now) ? l.renterName : "");
            j.addProperty("left", l.isRented(now) ? (l.paidUntil - now) / 1000L : 0L);
            j.addProperty("periodsLeft", ClaimMarket.periodsLeft(l, p.getUUID(), now));
            j.addProperty("held", l.isHeldForOther(p.getUUID(), now));
            j.addProperty("heldLeft", l.isHeld(now) ? (l.heldUntil - now) / 1000L : 0L);
            boolean insider = ClaimActions.canEditRegion(r, p.getUUID(), dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(p));
            j.addProperty("heldFor", l.isHeld(now) && insider ? l.heldForName : "");
            j.addProperty("have", ClaimMarket.countItems(p.getInventory(), l.itemType()));
            c.add("listing", j);
        }
        return c;
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static int num(JsonObject o, String k, int def) {
        try {
            JsonElement e = o.get(k);
            return e == null || e.isJsonNull() ? def : e.getAsInt();
        } catch (RuntimeException ex) {
            return def;
        }
    }
}
