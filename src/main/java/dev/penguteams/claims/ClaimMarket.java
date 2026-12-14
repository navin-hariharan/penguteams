package dev.penguteams.claims;

import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimListing;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Selling and renting claims for items. The seller picks the item and amount; buyers pay from their inventory
 * (undamaged items of that type). Payments wait in the seller's payouts until collected. A rented claim gives the renter
 * build trust in that claim until the paid time ends.
 */
public final class ClaimMarket {
    public static final int MAX_PRICE = 64 * 36;
    public static final int MAX_PERIOD_DAYS = 30;
    public static final int MAX_PERIODS = 12;
    private static final long WARN_BEFORE_MS = 86_400_000L;
    /** How long a web deal waits for confirmation when claims are not held. */
    private static final int DEFAULT_DEAL_HOURS = 72;

    private static int tick;

    private ClaimMarket() {
    }

    // ---------------------------------------------------------------- listing

    public static ClaimActions.Outcome list(ClaimRegion r, UUID actor, String actorName, boolean op, ClaimListing.Kind kind, String itemId, int count, int days, int periods) {
        if (!ClaimsWorldConfig.MARKET_ENABLED.get()) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.disabled");
        }
        if (!ClaimActions.canEditRegion(r, actor, op)) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.not_owner", r.getDisplayComponent());
        }
        if (r.ownerData().getTeam().isServerTeam() && !op) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.not_owner", r.getDisplayComponent());
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId.trim().toLowerCase().contains(":") ? itemId.trim().toLowerCase() : "minecraft:" + itemId.trim().toLowerCase());
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.bad_item", itemId);
        }
        if (count < 1 || count > MAX_PRICE) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.bad_price", String.valueOf(MAX_PRICE));
        }
        long now = System.currentTimeMillis();
        ClaimListing old = r.getListing();
        if (kind == ClaimListing.Kind.RENT) {
            if (days < 1 || days > MAX_PERIOD_DAYS || periods < 1 || periods > MAX_PERIODS) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.bad_period", String.valueOf(MAX_PERIOD_DAYS), String.valueOf(MAX_PERIODS));
            }
        }
        if (old != null && old.kind == ClaimListing.Kind.RENT && old.isRented(now)) {
            if (kind == ClaimListing.Kind.SALE) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.rented_now", r.getDisplayComponent(), old.renterName);
            }
            // new terms apply to renewals; the current rental keeps running. A web deal made on the old terms no longer holds it.
            if (!(kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + id + ":" + count + ":" + days).equals(old.terms())) {
                old.clearHold();
            }
            old.item = id;
            old.count = count;
            old.periodDays = days;
            old.maxPeriods = periods;
            old.open = true;
            r.listingChanged();
        } else {
            ClaimListing fresh = new ClaimListing(kind, id, count, days, periods, actor, actorName);
            if (old != null && old.isHeld(now) && fresh.terms().equals(old.terms())) {
                // same price as before: a player who accepted it on the web keeps their hold
                fresh.heldFor = old.heldFor;
                fresh.heldForName = old.heldForName;
                fresh.heldUntil = old.heldUntil;
            }
            r.setListing(fresh);
        }
        ClaimListing l = r.getListing();
        ClaimsModule.LOGGER.info("{} listed claim #{} of {} for {}: {}", actorName, r.getId(), r.ownerData().getTeam().getShortName(), kind, l.priceText());
        return ClaimActions.Outcome.ok(1, kind == ClaimListing.Kind.SALE
                ? Component.translatable("penguteams.claims.market.listed_sale", r.getDisplayComponent(), l.priceText())
                : Component.translatable("penguteams.claims.market.listed_rent", r.getDisplayComponent(), l.priceText(), String.valueOf(days), String.valueOf(periods)));
    }

    public static ClaimActions.Outcome unlist(ClaimRegion r, UUID actor, boolean op) {
        if (!ClaimActions.canEditRegion(r, actor, op)) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.not_owner", r.getDisplayComponent());
        }
        ClaimListing l = r.getListing();
        if (l == null || !l.open) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.not_listed", r.getDisplayComponent());
        }
        if (l.kind == ClaimListing.Kind.RENT && l.isRented(System.currentTimeMillis())) {
            l.open = false;
            l.clearHold();
            r.listingChanged();
            return ClaimActions.Outcome.ok(1, Component.translatable("penguteams.claims.market.unlisted_rented", r.getDisplayComponent(), l.renterName));
        }
        r.setListing(null);
        return ClaimActions.Outcome.ok(1, Component.translatable("penguteams.claims.market.unlisted", r.getDisplayComponent()));
    }

    // ---------------------------------------------------------------- buying / renting

    /**
     * What a buyer agrees to: the price terms and the claim's size. If either changes before they pay (the seller
     * reprices, or claims or unclaims chunks of it), the deal is refused instead of charging for something else.
     */
    public static String terms(ClaimRegion r) {
        ClaimListing l = r.getListing();
        return l == null ? "" : l.terms() + "/" + r.size();
    }

    public static int totalFor(ClaimListing l, int periods) {
        return l.count * (l.kind == ClaimListing.Kind.RENT ? periods : 1);
    }

    /** Hours a claim is held for a player who accepted a deal on the web (0 = not held). */
    public static int holdHours() {
        return ClaimsWorldConfig.MARKET_HOLD_HOURS.get();
    }

    /** Everything that must be true to buy / rent, except having the items (checked when paying). */
    @Nullable
    private static ClaimActions.Outcome checkDeal(UUID buyer, ClaimRegion r, int periods, @Nullable String expectedTerms) {
        ClaimListing l = r.getListing();
        long now = System.currentTimeMillis();
        if (!ClaimsWorldConfig.MARKET_ENABLED.get()) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.disabled");
        }
        if (l == null || !l.open) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.not_for_sale", r.getDisplayComponent());
        }
        if (expectedTerms != null && !expectedTerms.isEmpty() && !expectedTerms.equals(terms(r))) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.terms_changed", r.getDisplayComponent());
        }
        Team owner = r.ownerData().getTeam();
        if (owner.isMember(buyer) || owner.getId().equals(buyer)) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.own_claim");
        }
        if (l.itemType() == Items.AIR) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.bad_item", l.item.toString());
        }
        if (l.isHeldForOther(buyer, now)) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.held", r.getDisplayComponent(),
                    dev.penguteams.core.util.TimeUtils.prettyTimeString((l.heldUntil - now) / 1000L));
        }
        if (l.kind == ClaimListing.Kind.SALE) {
            ChunkTeamDataImpl to = ClaimedChunkManagerImpl.getInstance().getClaimingData(buyer);
            if (to == null) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.no_team");
            }
            if (to == r.ownerData()) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.own_claim");
            }
            int after = to.getClaimedChunks().size() + r.size();
            if (!to.getTeam().isServerTeam() && after > to.getMaxClaimChunks()) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.no_room", String.valueOf(r.size()),
                        String.valueOf(Math.max(0, to.getMaxClaimChunks() - to.getClaimedChunks().size())));
            }
        } else {
            if (l.isRented(now) && !buyer.equals(l.renter)) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.rented_now", r.getDisplayComponent(), l.renterName);
            }
            int left = periodsLeft(l, buyer, now);
            if (periods < 1 || periods > left) {
                return ClaimActions.Outcome.fail("penguteams.claims.market.too_many_periods", String.valueOf(left));
            }
        }
        return null;
    }

    /** Why buying / renting {@code periods} can't go ahead right now, or null when it can. */
    @Nullable
    public static ClaimActions.Outcome check(ServerPlayer p, ClaimRegion r, int periods) {
        return check(p, r, periods, null);
    }

    @Nullable
    public static ClaimActions.Outcome check(ServerPlayer p, ClaimRegion r, int periods, @Nullable String expectedTerms) {
        ClaimActions.Outcome problem = checkDeal(p.getUUID(), r, periods, expectedTerms);
        if (problem != null) {
            return problem;
        }
        ClaimListing l = r.getListing();
        int need = totalFor(l, periods);
        int have = countItems(p.getInventory(), l.itemType());
        if (have < need) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.cant_afford", String.valueOf(need), l.itemName(), String.valueOf(have));
        }
        return null;
    }

    /** How many more periods this player may pay for right now. */
    public static int periodsLeft(ClaimListing l, UUID player, long now) {
        if (l.kind != ClaimListing.Kind.RENT) {
            return 1;
        }
        if (l.isRented(now) && !player.equals(l.renter)) {
            return 0;
        }
        int paidAhead = l.isRented(now) ? (int) Math.ceil((l.paidUntil - now) / (double) l.periodMs()) : 0;
        return Math.max(0, l.maxPeriods - paidAhead);
    }

    public static ClaimActions.Outcome buy(ServerPlayer p, ClaimRegion r, int periods) {
        return buy(p, r, periods, null);
    }

    public static ClaimActions.Outcome buy(ServerPlayer p, ClaimRegion r, int periods, @Nullable String expectedTerms) {
        ClaimActions.Outcome problem = check(p, r, periods, expectedTerms);
        if (problem != null) {
            return problem;
        }
        ClaimListing l = r.getListing();
        long now = System.currentTimeMillis();
        int need = totalFor(l, periods);
        takeItems(p.getInventory(), l.itemType(), need);
        p.containerMenu.broadcastChanges();
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        payout(m, l.seller, r.ownerData(), l.item.toString(), need);
        // a deal for this claim is done: drop the buyer's own pending web deal for it, and any hold
        dropDealsFor(p.getUUID(), r);
        l.clearHold();
        Component claimName = r.getDisplayComponent();
        String claimText = claimName.getString();
        String price = need + " × " + l.itemName();
        String buyer = p.getGameProfile().getName();
        if (l.kind == ClaimListing.Kind.SALE) {
            UUID seller = l.seller;
            ClaimedChunkImpl any = r.getChunks().iterator().next();
            ChunkTeamDataImpl to = m.getClaimingData(p);
            r.setListing(null);
            // the buyer gets the land, its name and its rules; the old owner's per-claim trust does not come along
            r.removeTrust(t -> true);
            r.setPublicTrust(null);
            // force-loading doesn't come along: the buyer can force-load again within their own limit
            net.minecraft.commands.CommandSourceStack src = p.getServer().createCommandSourceStack();
            for (ClaimedChunkImpl c : List.copyOf(r.getChunks())) {
                if (c.isForceLoaded()) {
                    c.unload(src);
                }
            }
            RegionActions.transfer(r, to, buyer + " (bought)");
            ClaimRegion now2 = any.getRegion();
            if (now2 != null && now2.getListing() != null) {
                now2.setListing(null);
            }
            ClaimsModule.LOGGER.info("{} bought claim #{} for {}", buyer, r.getId(), price);
            log(m, seller, "penguteams.claims.market.log.sold", buyer, claimText, price);
            notify(p.getServer(), seller, Component.translatable("penguteams.claims.market.sold_notice", buyer, claimName, price).withStyle(ChatFormatting.GREEN).append(" ").append(collectButton()));
            return ClaimActions.Outcome.ok(1, Component.translatable("penguteams.claims.market.bought", claimName, price, to.getTeam().getColoredName()));
        }
        boolean extend = l.isRented(now) && p.getUUID().equals(l.renter);
        long start = extend ? l.paidUntil : now;
        l.renter = p.getUUID();
        l.renterName = buyer;
        l.paidUntil = start + periods * l.periodMs();
        l.warned = false;
        r.setTrust(p.getUUID(), buyer, TrustLevel.BUILD);
        r.listingChanged();
        ClaimsModule.LOGGER.info("{} rented claim #{} of {} for {} ({} periods)", buyer, r.getId(), r.ownerData().getTeam().getShortName(), price, periods);
        log(m, l.seller, extend ? "penguteams.claims.market.log.extended" : "penguteams.claims.market.log.rented", buyer, claimText, price);
        notify(p.getServer(), l.seller, Component.translatable(extend ? "penguteams.claims.market.extended_notice" : "penguteams.claims.market.rented_notice",
                buyer, claimName, price).withStyle(ChatFormatting.GREEN).append(" ").append(collectButton()));
        return ClaimActions.Outcome.ok(1, Component.translatable(extend ? "penguteams.claims.market.extended" : "penguteams.claims.market.rented",
                claimName, price, dev.penguteams.core.util.TimeUtils.prettyTimeString((l.paidUntil - now) / 1000L)));
    }

    // ---------------------------------------------------------------- deals accepted on the web

    /**
     * A player accepts a deal on the web. Nothing is paid yet: the deal waits until they confirm it in game (they are
     * asked right away when online, else when they next log in). While it waits the claim is held for them for
     * {@link #holdHours()} so nobody else takes it.
     */
    public static ClaimActions.Outcome request(UUID buyer, String buyerName, ClaimRegion r, int periods, @Nullable String expectedTerms) {
        ClaimActions.Outcome problem = checkDeal(buyer, r, periods, expectedTerms);
        if (problem != null) {
            return problem;
        }
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        ChunkTeamDataImpl personal = m.getPersonalData(buyer);
        if (personal == null) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.no_team");
        }
        boolean same = personal.getPendingDeals().stream().anyMatch(d -> d.team().equals(r.ownerData().getTeamId()) && d.region() == r.getId());
        if (!same && personal.getPendingDeals().size() >= ChunkTeamDataImpl.MAX_PENDING_DEALS) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.too_many_deals", String.valueOf(ChunkTeamDataImpl.MAX_PENDING_DEALS));
        }
        ClaimListing l = r.getListing();
        long now = System.currentTimeMillis();
        int hours = holdHours();
        long expires = now + (hours > 0 ? hours : DEFAULT_DEAL_HOURS) * 3_600_000L;
        String price = totalFor(l, periods) + " × " + l.itemName();
        String claimText = r.getDisplayComponent().getString();
        boolean hold = hours > 0;
        if (hold && buyer.equals(l.heldFor) && l.isHeld(now)) {
            // accepting again never makes a hold last longer
            expires = l.heldUntil;
        } else if (hold && buyer.equals(l.lastHeldBy) && now < l.lastHoldEnd + hours * 3_600_000L) {
            // their last hold just ran out: give everyone else a fair turn before they can hold it again
            hold = false;
            expires = now + DEFAULT_DEAL_HOURS * 3_600_000L;
        } else if (hold) {
            l.heldFor = buyer;
            l.heldForName = buyerName;
            l.heldUntil = expires;
            r.listingChanged();
        }
        ChunkTeamDataImpl.PendingDeal deal = personal.addPendingDeal(r.ownerData().getTeamId(), r.getId(), periods, terms(r), claimText, price,
                l.kind == ClaimListing.Kind.RENT, expires);
        ClaimsModule.LOGGER.info("{} accepted a web deal for claim #{} of {} ({}), waiting for in-game confirmation", buyerName, r.getId(),
                r.ownerData().getTeam().getShortName(), price);
        log(m, l.seller, "penguteams.claims.market.log.requested", buyerName, claimText, price);
        ServerPlayer online = m.getMinecraftServer() == null ? null : m.getMinecraftServer().getPlayerList().getPlayer(buyer);
        if (online != null) {
            showDeals(online);
        }
        String time = dev.penguteams.core.util.TimeUtils.prettyTimeString((expires - now) / 1000L);
        return ClaimActions.Outcome.ok(deal.id(), Component.translatable(hold ? "penguteams.claims.market.requested_held" : "penguteams.claims.market.requested",
                claimText, price, time));
    }

    /** Pays for and completes a deal the player accepted on the web. */
    public static ClaimActions.Outcome confirm(ServerPlayer p, int dealId) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        ChunkTeamDataImpl personal = m.getPersonalData(p.getUUID());
        ChunkTeamDataImpl.PendingDeal d = personal == null ? null : personal.getPendingDeal(dealId);
        if (d == null) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.no_deal", String.valueOf(dealId));
        }
        ClaimRegion r = regionOf(m, d);
        if (r == null || r.getListing() == null || !d.terms().equals(terms(r))) {
            personal.removePendingDeal(d.id());
            return ClaimActions.Outcome.fail("penguteams.claims.market.deal_gone", d.claimName());
        }
        ClaimActions.Outcome o = buy(p, r, d.periods(), d.terms());
        if (o.success()) {
            personal.removePendingDeal(d.id());
        }
        return o;
    }

    /** Drops a deal the player accepted on the web (and the hold on the claim). */
    public static ClaimActions.Outcome cancel(UUID player, int dealId) {
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        ChunkTeamDataImpl personal = m.getPersonalData(player);
        ChunkTeamDataImpl.PendingDeal d = personal == null ? null : personal.getPendingDeal(dealId);
        if (d == null) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.no_deal", String.valueOf(dealId));
        }
        personal.removePendingDeal(d.id());
        releaseHold(regionOf(m, d), player);
        return ClaimActions.Outcome.ok(1, Component.translatable("penguteams.claims.market.deal_cancelled", d.claimName()));
    }

    /** Lists a player's waiting web deals in chat with Confirm / Cancel buttons (on login, and right after accepting). */
    public static void showDeals(ServerPlayer p) {
        ChunkTeamDataImpl personal = ClaimedChunkManagerImpl.getInstance().getPersonalData(p.getUUID());
        if (personal == null || personal.getPendingDeals().isEmpty()) {
            return;
        }
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        // deals whose claim was sold to someone else, taken off the market or repriced fell through
        for (ChunkTeamDataImpl.PendingDeal d : personal.getPendingDeals()) {
            ClaimRegion r = regionOf(m, d);
            if (r == null || r.getListing() == null || !r.getListing().open || !d.terms().equals(terms(r))) {
                personal.removePendingDeal(d.id());
                releaseHold(r, p.getUUID());
                p.sendSystemMessage(Component.translatable("penguteams.claims.market.deal_gone", d.claimName()).withStyle(ChatFormatting.GOLD));
            }
        }
        List<ChunkTeamDataImpl.PendingDeal> deals = personal.getPendingDeals();
        if (deals.isEmpty()) {
            return;
        }
        p.sendSystemMessage(Component.translatable("penguteams.claims.market.deals_header", String.valueOf(deals.size())).withStyle(ChatFormatting.GOLD));
        long now = System.currentTimeMillis();
        for (ChunkTeamDataImpl.PendingDeal d : deals) {
            Component confirm = Component.translatable("penguteams.claims.market.click_confirm").withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/claimmarket confirm " + d.id())));
            Component cancel = Component.translatable("penguteams.claims.market.click_cancel").withStyle(Style.EMPTY.withColor(ChatFormatting.RED)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/claimmarket cancel " + d.id())));
            p.sendSystemMessage(Component.literal("• ").append(Component.translatable(d.rent() ? "penguteams.claims.market.deal_rent" : "penguteams.claims.market.deal_buy",
                    d.claimName(), d.priceText(), dev.penguteams.core.util.TimeUtils.prettyTimeString(Math.max(0L, d.expires() - now) / 1000L)).withStyle(ChatFormatting.YELLOW))
                    .append(" ").append(confirm).append(" ").append(cancel));
        }
    }

    @Nullable
    public static ClaimRegion regionOf(ClaimedChunkManagerImpl m, ChunkTeamDataImpl.PendingDeal d) {
        ChunkTeamDataImpl data = m.getDataIfLoaded(d.team());
        return data == null ? null : data.getRegion(d.region());
    }

    private static void releaseHold(@Nullable ClaimRegion r, UUID player) {
        if (r != null && r.getListing() != null && player.equals(r.getListing().heldFor)) {
            r.getListing().clearHold();
            r.listingChanged();
        }
    }

    private static void dropDealsFor(UUID player, ClaimRegion r) {
        ChunkTeamDataImpl personal = ClaimedChunkManagerImpl.getInstance().getPersonalData(player);
        if (personal != null) {
            personal.getPendingDeals().stream().filter(d -> d.team().equals(r.ownerData().getTeamId()) && d.region() == r.getId())
                    .forEach(d -> personal.removePendingDeal(d.id()));
        }
    }

    /** Ends expired holds and drops expired web deals (with a note for the player). */
    private static void expireDeals(ClaimedChunkManagerImpl m, long now) {
        for (Team t : TeamsAPI.api().getManager().getTeams()) {
            if (!t.isPlayerTeam()) {
                continue;
            }
            ChunkTeamDataImpl data = m.getDataIfLoaded(t.getId());
            if (data == null) {
                continue;
            }
            for (ChunkTeamDataImpl.PendingDeal d : data.getPendingDeals()) {
                if (d.expires() <= now) {
                    data.removePendingDeal(d.id());
                    releaseHold(regionOf(m, d), t.getId());
                    log(m, t.getId(), "penguteams.claims.market.log.deal_expired", d.claimName());
                    notify(m.getMinecraftServer(), t.getId(), Component.translatable("penguteams.claims.market.deal_expired", d.claimName()).withStyle(ChatFormatting.GOLD));
                }
            }
        }
    }

    /** Gives the player all their earnings that fit in their inventory; the rest stays waiting for them. */
    public static ClaimActions.Outcome collect(ServerPlayer p) {
        return withdraw(p, null, Long.MAX_VALUE);
    }

    /**
     * Moves up to {@code max} of one item (or of every item when {@code itemId} is null) from the earnings into the
     * inventory. Only what fits is moved: nothing is dropped on the ground, the rest stays safe in the earnings.
     */
    public static ClaimActions.Outcome withdraw(ServerPlayer p, @Nullable String itemId, long max) {
        ChunkTeamDataImpl data = ClaimedChunkManagerImpl.getInstance().getPersonalData(p.getUUID());
        if (data == null || data.getMarketPayouts().isEmpty() || (itemId != null && data.getMarketPayout(itemId) <= 0L)) {
            return ClaimActions.Outcome.fail("penguteams.claims.market.nothing_to_collect");
        }
        List<String> got = new ArrayList<>();
        boolean full = false;
        for (Map.Entry<String, Long> e : List.copyOf(data.getMarketPayouts().entrySet())) {
            if (itemId != null && !itemId.equals(e.getKey())) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
            if (item == Items.AIR) {
                continue; // the mod providing it is gone: keep it in case it comes back
            }
            long want = Math.min(e.getValue(), max);
            long given = 0L;
            int stackMax = new ItemStack(item).getMaxStackSize();
            while (given < want) {
                int n = (int) Math.min(want - given, stackMax);
                ItemStack stack = new ItemStack(item, n);
                p.getInventory().add(stack);
                given += n - stack.getCount();
                if (!stack.isEmpty()) {
                    full = true;
                    break;
                }
            }
            if (given > 0L) {
                data.takeMarketPayout(e.getKey(), given);
                got.add(given + " × " + new ItemStack(item).getHoverName().getString());
            }
            if (full) {
                break;
            }
        }
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
        if (got.isEmpty()) {
            return ClaimActions.Outcome.fail(full ? "penguteams.claims.market.inventory_full" : "penguteams.claims.market.nothing_to_collect");
        }
        if (!got.isEmpty()) {
            ClaimsModule.LOGGER.info("{} took {} out of their market earnings", p.getGameProfile().getName(), String.join(", ", got));
        }
        return ClaimActions.Outcome.ok(got.size(), Component.translatable(full ? "penguteams.claims.market.collected_partly" : "penguteams.claims.market.collected",
                String.join(", ", got)));
    }

    /** Shows a player the market events they missed (called on login). */
    public static void showMissed(ServerPlayer p) {
        ChunkTeamDataImpl data = ClaimedChunkManagerImpl.getInstance().getPersonalData(p.getUUID());
        if (data == null) {
            return;
        }
        List<ChunkTeamDataImpl.MarketLogEntry> missed = data.getUnseenMarketLog();
        if (missed.isEmpty()) {
            return;
        }
        p.sendSystemMessage(Component.translatable("penguteams.claims.market.missed", String.valueOf(missed.size())).withStyle(ChatFormatting.GOLD));
        missed.stream().skip(Math.max(0, missed.size() - 5)).forEach(e -> p.sendSystemMessage(Component.literal("• ").append(e.text()).withStyle(ChatFormatting.GRAY)));
        if (!data.getMarketPayouts().isEmpty()) {
            p.sendSystemMessage(collectButton());
        }
        data.markMarketLogSeen();
    }

    // ---------------------------------------------------------------- rentals running out

    public static void tick(MinecraftServer server) {
        if (++tick % 200 != 0) {
            return;
        }
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        if (m == null) {
            return;
        }
        long now = System.currentTimeMillis();
        expireDeals(m, now);
        for (Team t : TeamsAPI.api().getManager().getTeams()) {
            ChunkTeamDataImpl data = m.getDataIfLoaded(t.getId());
            if (data == null) {
                continue;
            }
            for (ClaimRegion r : List.copyOf(data.getRegions())) {
                ClaimListing l = r.getListing();
                if (l != null && l.heldFor != null && l.heldUntil <= now) {
                    l.clearHold();
                    r.listingChanged();
                }
                if (l == null || l.kind != ClaimListing.Kind.RENT || l.renter == null) {
                    continue;
                }
                if (l.paidUntil <= now) {
                    endRental(server, r, l);
                } else if (!l.warned && l.paidUntil - now <= Math.min(WARN_BEFORE_MS, l.periodMs() / 2)) {
                    l.warned = true;
                    r.listingChanged();
                    log(m, l.renter, "penguteams.claims.market.log.rent_ending", r.getDisplayComponent().getString(),
                            dev.penguteams.core.util.TimeUtils.prettyTimeString((l.paidUntil - now) / 1000L));
                    notify(server, l.renter, Component.translatable("penguteams.claims.market.rent_ending", r.getDisplayComponent(),
                            dev.penguteams.core.util.TimeUtils.prettyTimeString((l.paidUntil - now) / 1000L)).withStyle(ChatFormatting.GOLD));
                }
            }
        }
    }

    private static void endRental(MinecraftServer server, ClaimRegion r, ClaimListing l) {
        UUID renter = l.renter;
        String name = l.renterName;
        var trust = r.getTrustedPlayers().get(renter);
        if (trust != null && trust.level() == TrustLevel.BUILD) {
            r.setTrust(renter, name, null);
        }
        l.renter = null;
        l.renterName = "";
        l.paidUntil = 0L;
        l.warned = false;
        if (l.open) {
            r.listingChanged();
        } else {
            r.setListing(null);
        }
        ClaimsModule.LOGGER.info("Rental of claim #{} of {} by {} ended", r.getId(), r.ownerData().getTeam().getShortName(), name);
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        log(m, renter, "penguteams.claims.market.log.rent_ended", r.getDisplayComponent().getString());
        log(m, l.seller, "penguteams.claims.market.log.rent_ended_owner", name, r.getDisplayComponent().getString());
        notify(server, renter, Component.translatable("penguteams.claims.market.rent_ended", r.getDisplayComponent()).withStyle(ChatFormatting.GOLD));
        notify(server, l.seller, Component.translatable("penguteams.claims.market.rent_ended_owner", name, r.getDisplayComponent()).withStyle(ChatFormatting.GRAY));
    }

    // ---------------------------------------------------------------- helpers

    private static void payout(ClaimedChunkManagerImpl m, UUID seller, ChunkTeamDataImpl fallback, String itemId, long count) {
        ChunkTeamDataImpl data = m.getPersonalData(seller);
        (data != null ? data : fallback).addMarketPayout(itemId, count);
    }

    private static void notify(@Nullable MinecraftServer server, @Nullable UUID player, Component msg) {
        if (server == null || player == null) {
            return;
        }
        ServerPlayer p = server.getPlayerList().getPlayer(player);
        if (p != null) {
            p.sendSystemMessage(msg);
        }
    }

    private static void log(ClaimedChunkManagerImpl m, @Nullable UUID player, String key, String... args) {
        if (player == null) {
            return;
        }
        ChunkTeamDataImpl data = m.getPersonalData(player);
        if (data != null) {
            data.addMarketLog(key, args);
            // online players see it in chat right away, so it isn't "missed"
            ServerPlayer p = m.getMinecraftServer() == null ? null : m.getMinecraftServer().getPlayerList().getPlayer(player);
            if (p != null) {
                data.markMarketLogSeen();
            }
        }
    }

    private static Component collectButton() {
        return Component.translatable("penguteams.claims.market.click_collect").withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/claimmarket collect")));
    }

    /**
     * Only plain stacks of exactly this item count as payment or can be deposited: anything renamed, enchanted, damaged
     * or holding contents (a filled shulker box, a written book) is never taken, so nothing of value is lost.
     */
    private static boolean pays(ItemStack s, Item item) {
        return !s.isEmpty() && s.is(item) && s.getComponentsPatch().isEmpty();
    }

    public static int countItems(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (pays(s, item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static void takeItems(Inventory inv, Item item, int count) {
        for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (pays(s, item)) {
                int n = Math.min(count, s.getCount());
                s.shrink(n);
                count -= n;
            }
        }
        inv.setChanged();
    }
}
