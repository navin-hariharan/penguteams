package dev.penguteams.claims;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimListing;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /claimsell <price> [item]}, {@code /claimrent <price> <days> [periods] [item]}, {@code /claimunlist},
 * {@code /claimbuy [periods]} (shows the offer; {@code /claimbuy confirm [periods]} pays) and
 * {@code /claimmarket [collect]}. The item defaults to the one in your main hand.
 */
public final class MarketCommands {
    private static final SuggestionProvider<CommandSourceStack> ITEMS = (ctx, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b);

    private MarketCommands() {
    }

    static void addSubcommands(LiteralArgumentBuilder<CommandSourceStack> claims) {
        claims.then(sellNode("claimsell")).then(rentNode("claimrent")).then(unlistNode("claimunlist")).then(buyNode("claimbuy")).then(marketNode("claimmarket"));
    }

    static void registerShortcuts(TrustCommands.ShortcutRegistrar reg) {
        reg.add(sellNode("claimsell"), "claimsell");
        reg.add(rentNode("claimrent"), "claimrent");
        reg.add(unlistNode("claimunlist"), "claimunlist");
        reg.add(buyNode("claimbuy"), "claimbuy");
        reg.add(marketNode("claimmarket"), "claimmarket");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> sellNode(String name) {
        return Commands.literal(name)
                .then(Commands.argument("price", IntegerArgumentType.integer(1, ClaimMarket.MAX_PRICE))
                        .executes(ctx -> list(ctx.getSource(), ClaimListing.Kind.SALE, IntegerArgumentType.getInteger(ctx, "price"), 1, 1, null))
                        .then(Commands.argument("item", ResourceLocationArgument.id()).suggests(ITEMS)
                                .executes(ctx -> list(ctx.getSource(), ClaimListing.Kind.SALE, IntegerArgumentType.getInteger(ctx, "price"), 1, 1,
                                        ResourceLocationArgument.getId(ctx, "item")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> rentNode(String name) {
        return Commands.literal(name)
                .then(Commands.argument("price", IntegerArgumentType.integer(1, ClaimMarket.MAX_PRICE))
                        .then(Commands.argument("days", IntegerArgumentType.integer(1, ClaimMarket.MAX_PERIOD_DAYS))
                                .executes(ctx -> list(ctx.getSource(), ClaimListing.Kind.RENT, IntegerArgumentType.getInteger(ctx, "price"),
                                        IntegerArgumentType.getInteger(ctx, "days"), 4, null))
                                .then(Commands.argument("max_periods", IntegerArgumentType.integer(1, ClaimMarket.MAX_PERIODS))
                                        .executes(ctx -> list(ctx.getSource(), ClaimListing.Kind.RENT, IntegerArgumentType.getInteger(ctx, "price"),
                                                IntegerArgumentType.getInteger(ctx, "days"), IntegerArgumentType.getInteger(ctx, "max_periods"), null))
                                        .then(Commands.argument("item", ResourceLocationArgument.id()).suggests(ITEMS)
                                                .executes(ctx -> list(ctx.getSource(), ClaimListing.Kind.RENT, IntegerArgumentType.getInteger(ctx, "price"),
                                                        IntegerArgumentType.getInteger(ctx, "days"), IntegerArgumentType.getInteger(ctx, "max_periods"),
                                                        ResourceLocationArgument.getId(ctx, "item")))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> unlistNode(String name) {
        return Commands.literal(name).executes(ctx -> {
            ClaimRegion r = here(ctx.getSource());
            return r == null ? 0 : report(ctx.getSource(), ClaimMarket.unlist(r, ctx.getSource().getPlayerOrException().getUUID(), isOp(ctx.getSource())));
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buyNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> offer(ctx.getSource(), 1))
                .then(Commands.argument("periods", IntegerArgumentType.integer(1, ClaimMarket.MAX_PERIODS))
                        .executes(ctx -> offer(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "periods"))))
                .then(Commands.literal("confirm")
                        .executes(ctx -> buy(ctx.getSource(), 1, null))
                        .then(Commands.argument("periods", IntegerArgumentType.integer(1, ClaimMarket.MAX_PERIODS))
                                .executes(ctx -> buy(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "periods"), null))
                                .then(Commands.argument("terms", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                        .executes(ctx -> buy(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "periods"),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "terms"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> marketNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (ClaimMarketPanel.canOpen(p)) {
                        ClaimMarketPanel.open(p);
                        return 1;
                    }
                    return market(ctx.getSource());
                })
                .then(Commands.literal("list").executes(ctx -> market(ctx.getSource())))
                .then(Commands.literal("collect").executes(ctx -> report(ctx.getSource(), ClaimMarket.collect(ctx.getSource().getPlayerOrException()))))
                .then(Commands.literal("deals").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ChunkTeamDataImpl own = ClaimedChunkManagerImpl.getInstance().getPersonalData(p.getUUID());
                    if (own == null || own.getPendingDeals().isEmpty()) {
                        ctx.getSource().sendSuccess(() -> Component.translatable("penguteams.claims.market.no_deals").withStyle(ChatFormatting.GRAY), false);
                        return 0;
                    }
                    ClaimMarket.showDeals(p);
                    return 1;
                }))
                .then(Commands.literal("confirm").then(Commands.argument("deal", IntegerArgumentType.integer(1))
                        .executes(ctx -> report(ctx.getSource(), ClaimMarket.confirm(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "deal"))))))
                .then(Commands.literal("cancel").then(Commands.argument("deal", IntegerArgumentType.integer(1))
                        .executes(ctx -> report(ctx.getSource(), ClaimMarket.cancel(ctx.getSource().getPlayerOrException().getUUID(), IntegerArgumentType.getInteger(ctx, "deal"))))));
    }

    // ---------------------------------------------------------------- executors

    private static int list(CommandSourceStack source, ClaimListing.Kind kind, int price, int days, int periods, ResourceLocation item) throws CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        ClaimRegion r = here(source);
        if (r == null) {
            return 0;
        }
        String itemId;
        if (item != null) {
            itemId = item.toString();
        } else {
            ItemStack held = p.getMainHandItem();
            if (held.isEmpty()) {
                source.sendFailure(Component.translatable("penguteams.claims.market.hold_item"));
                return 0;
            }
            itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        }
        return report(source, ClaimMarket.list(r, p.getUUID(), p.getGameProfile().getName(), isOp(source), kind, itemId, price, days, periods));
    }

    private static int offer(CommandSourceStack source, int periods) throws CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        ClaimRegion r = here(source);
        if (r == null) {
            return 0;
        }
        ClaimListing l = r.getListing();
        if (l == null || !l.open) {
            source.sendFailure(Component.translatable("penguteams.claims.market.not_for_sale", r.getDisplayComponent()));
            return 0;
        }
        ClaimActions.Outcome problem = ClaimMarket.check(p, r, periods);
        int total = l.count * (l.kind == ClaimListing.Kind.RENT ? periods : 1);
        String price = total + " × " + l.itemName();
        MutableComponent msg = l.kind == ClaimListing.Kind.SALE
                ? Component.translatable("penguteams.claims.market.offer_sale", r.getDisplayComponent(), r.ownerData().getTeam().getColoredName(), String.valueOf(r.size()), price)
                : Component.translatable("penguteams.claims.market.offer_rent", r.getDisplayComponent(), r.ownerData().getTeam().getColoredName(),
                String.valueOf(periods * l.periodDays), price, String.valueOf(l.maxPeriods * l.periodDays));
        source.sendSuccess(() -> msg.withStyle(ChatFormatting.YELLOW), false);
        if (problem != null) {
            source.sendFailure(problem.message());
            return 0;
        }
        // the button carries the terms shown, so a price change before the click is refused instead of charged
        String cmd = "/claimbuy confirm " + periods + " " + ClaimMarket.terms(r);
        Component button = Component.translatable(l.kind == ClaimListing.Kind.SALE ? "penguteams.claims.market.click_buy" : "penguteams.claims.market.click_rent", price)
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
        source.sendSuccess(() -> button, false);
        return 1;
    }

    private static int buy(CommandSourceStack source, int periods, String terms) throws CommandSyntaxException {
        ClaimRegion r = here(source);
        return r == null ? 0 : report(source, ClaimMarket.buy(source.getPlayerOrException(), r, periods, terms));
    }

    private static int market(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        ClaimedChunkManagerImpl m = ClaimedChunkManagerImpl.getInstance();
        long now = System.currentTimeMillis();
        List<Component> lines = new ArrayList<>();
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
                int[] c = r.centre();
                boolean mine = p.getUUID().equals(l.renter) && l.isRented(now);
                if (!l.open && !mine) {
                    continue;
                }
                String what = l.kind == ClaimListing.Kind.SALE
                        ? Component.translatable("penguteams.claims.market.line_sale", l.priceText()).getString()
                        : mine ? Component.translatable("penguteams.claims.market.line_yours", dev.penguteams.core.util.TimeUtils.prettyTimeString((l.paidUntil - now) / 1000L)).getString()
                        : l.isRented(now) ? Component.translatable("penguteams.claims.market.line_rented", l.renterName).getString()
                        : Component.translatable("penguteams.claims.market.line_rent", l.priceText(), String.valueOf(l.periodDays)).getString();
                lines.add(Component.literal("• ").append(r.getDisplayComponent()).append(" (").append(t.getColoredName()).append(") ")
                        .append(Component.literal(r.size() + " ch, " + r.getDimension().location().getPath() + " " + c[0] + ", " + c[1] + " · ").withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(what).withStyle(mine ? ChatFormatting.AQUA : ChatFormatting.YELLOW))
                        .append(l.isHeldForOther(p.getUUID(), now) ? Component.translatable("penguteams.claims.market.line_reserved").withStyle(ChatFormatting.GRAY) : Component.empty()));
            }
        }
        source.sendSuccess(() -> Component.translatable("penguteams.claims.market.header", String.valueOf(lines.size())).withStyle(ChatFormatting.GOLD), false);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.market.empty").withStyle(ChatFormatting.GRAY), false);
        }
        lines.stream().limit(30).forEach(l -> source.sendSuccess(() -> l, false));
        ChunkTeamDataImpl own = m.getPersonalData(p.getUUID());
        if (own != null && !own.getPendingDeals().isEmpty()) {
            ClaimMarket.showDeals(p);
        }
        if (own != null && !own.getMarketPayouts().isEmpty()) {
            List<String> parts = new ArrayList<>();
            own.getMarketPayouts().forEach((id, n) -> {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                String nm = rl == null ? id : BuiltInRegistries.ITEM.getOptional(rl).map(i -> new ItemStack(i).getHoverName().getString()).orElse(id);
                parts.add(n + " × " + nm);
            });
            source.sendSuccess(() -> Component.translatable("penguteams.claims.market.payouts", String.join(", ", parts)).withStyle(ChatFormatting.GREEN)
                    .append(" ").append(Component.translatable("penguteams.claims.market.click_collect").withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/claimmarket collect")))), false);
        }
        return 1;
    }

    // ---------------------------------------------------------------- helpers

    private static ClaimRegion here(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimedChunkImpl chunk = ClaimedChunkManagerImpl.getInstance().getChunk(new ChunkDimPos(player));
        ClaimRegion r = chunk == null ? null : chunk.getRegion();
        if (r == null) {
            source.sendFailure(Component.translatable("penguteams.claims.region.none_here"));
        }
        return r;
    }

    private static boolean isOp(CommandSourceStack source) {
        return dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(source);
    }

    private static int report(CommandSourceStack source, ClaimActions.Outcome outcome) {
        if (outcome.success()) {
            source.sendSuccess(() -> outcome.message().copy().withStyle(ChatFormatting.GREEN), false);
            return 1;
        }
        source.sendFailure(outcome.message());
        return 0;
    }
}
