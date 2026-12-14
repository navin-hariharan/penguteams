package dev.penguteams.claims;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimRegion;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.data.TeamArgument;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Named claims (GriefPrevention-style): naming, info, per-claim settings and public trust, the claim mode for
 * party members (personal / team), the list of claims, and the admin allowance / playtime / transfer commands.
 * Every command is under {@code /penguteams claims}; the player commands also get short forms.
 */
public final class ClaimRegionCommands {
    private ClaimRegionCommands() {
    }

    static void addSubcommands(LiteralArgumentBuilder<CommandSourceStack> claims) {
        claims.then(nameNode("claimname"))
                .then(infoNode("claiminfo"))
                .then(listNode("myclaims"))
                .then(modeNode("claimmode"))
                .then(colorNode("claimcolor"))
                .then(flagNode("claimflag"))
                .then(publicNode("claimpublic"))
                .then(menuNode("claimmenu"))
                .then(abandonNode("abandonwholeclaim", "/penguteams claims abandonwholeclaim confirm"))
                .then(adminNode());
    }

    static void registerShortcuts(TrustCommands.ShortcutRegistrar reg) {
        reg.add(nameNode("claimname"), "claimname");
        reg.add(infoNode("claiminfo"), "claiminfo");
        reg.add(listNode("myclaims"), "myclaims");
        reg.add(modeNode("claimmode"), "claimmode");
        reg.add(colorNode("claimcolor"), "claimcolor");
        reg.add(flagNode("claimflag"), "claimflag");
        reg.add(publicNode("claimpublic"), "claimpublic");
        reg.add(menuNode("claimmenu"), "claimmenu");
        reg.add(abandonNode("abandonwholeclaim", "/abandonwholeclaim confirm"), "abandonwholeclaim");
    }

    // ---------------------------------------------------------------- nodes

    private static LiteralArgumentBuilder<CommandSourceStack> nameNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> rename(ctx.getSource(), ""))
                .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(ctx -> rename(ctx.getSource(), StringArgumentType.getString(ctx, "name"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> menuNode(String name) {
        return Commands.literal(name).executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!player.connection.hasChannel(dev.penguteams.claims.net.ClaimPanelPayload.TYPE)) {
                ctx.getSource().sendFailure(Component.translatable("penguteams.claims.panel.no_client"));
                return 0;
            }
            ClaimPanel.open(player);
            return 1;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> infoNode(String name) {
        return Commands.literal(name).executes(ctx -> info(ctx.getSource()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> listNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> listOwn(ctx.getSource()))
                .then(ClaimsCommands.forTeam(ClaimRegionCommands::listTeam));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> modeNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> showMode(ctx.getSource()))
                .then(Commands.literal("personal").executes(ctx -> setMode(ctx.getSource(), true)))
                .then(Commands.literal("team").executes(ctx -> setMode(ctx.getSource(), false)));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> colorArg(
            com.mojang.brigadier.Command<CommandSourceStack> cmd) {
        return Commands.argument("color", StringArgumentType.greedyString())
                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ClaimColors.names(), b))
                .executes(cmd);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> colorNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> showColors(ctx.getSource()))
                .then(Commands.literal("personal").then(colorArg(ctx -> setColor(ctx.getSource(), true, StringArgumentType.getString(ctx, "color")))))
                .then(Commands.literal("team").then(colorArg(ctx -> setColor(ctx.getSource(), false, StringArgumentType.getString(ctx, "color")))))
                .then(Commands.literal("claim")
                        .then(Commands.literal("reset").executes(ctx -> setClaimColor(ctx.getSource(), "reset")))
                        .then(colorArg(ctx -> setClaimColor(ctx.getSource(), StringArgumentType.getString(ctx, "color")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> flagNode(String name) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(name);
        for (ClaimRegion.Flag flag : ClaimRegion.Flag.values()) {
            node.then(Commands.literal(flag.id)
                    .then(Commands.literal("allow").executes(ctx -> setFlag(ctx.getSource(), flag, Tristate.TRUE)))
                    .then(Commands.literal("deny").executes(ctx -> setFlag(ctx.getSource(), flag, Tristate.FALSE)))
                    .then(Commands.literal("default").executes(ctx -> setFlag(ctx.getSource(), flag, Tristate.DEFAULT))));
        }
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> publicNode(String name) {
        return Commands.literal(name)
                .then(Commands.literal("none").executes(ctx -> setPublic(ctx.getSource(), null)))
                .then(Commands.literal("access").executes(ctx -> setPublic(ctx.getSource(), TrustLevel.ACCESS)))
                .then(Commands.literal("container").executes(ctx -> setPublic(ctx.getSource(), TrustLevel.CONTAINER)))
                .then(Commands.literal("build").executes(ctx -> setPublic(ctx.getSource(), TrustLevel.BUILD)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> abandonNode(String name, String confirmCommand) {
        return Commands.literal(name)
                .executes(ctx -> abandonPrompt(ctx.getSource(), confirmCommand))
                .then(Commands.literal("confirm").executes(ctx -> abandon(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> adminNode() {
        return Commands.literal("admin")
                .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                .then(Commands.literal("allowance")
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
                                .executes(ctx -> allowanceGet(ctx.getSource(), profile(ctx)))
                                .then(Commands.literal("get").executes(ctx -> allowanceGet(ctx.getSource(), profile(ctx))))
                                .then(Commands.literal("give").then(Commands.argument("chunks", IntegerArgumentType.integer(1))
                                        .executes(ctx -> allowanceChange(ctx.getSource(), profile(ctx), IntegerArgumentType.getInteger(ctx, "chunks"), Change.ADD))))
                                .then(Commands.literal("take").then(Commands.argument("chunks", IntegerArgumentType.integer(1))
                                        .executes(ctx -> allowanceChange(ctx.getSource(), profile(ctx), -IntegerArgumentType.getInteger(ctx, "chunks"), Change.ADD))))
                                .then(Commands.literal("set").then(Commands.argument("chunks", IntegerArgumentType.integer(0))
                                        .executes(ctx -> allowanceChange(ctx.getSource(), profile(ctx), IntegerArgumentType.getInteger(ctx, "chunks"), Change.SET_TOTAL))))
                                .then(Commands.literal("set_bonus").then(Commands.argument("chunks", IntegerArgumentType.integer())
                                        .executes(ctx -> allowanceChange(ctx.getSource(), profile(ctx), IntegerArgumentType.getInteger(ctx, "chunks"), Change.SET_BONUS))))))
                .then(Commands.literal("playtime")
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
                                .executes(ctx -> playtimeGet(ctx.getSource(), profile(ctx)))
                                .then(Commands.literal("get").executes(ctx -> playtimeGet(ctx.getSource(), profile(ctx))))
                                .then(Commands.literal("set").then(Commands.argument("hours", DoubleArgumentType.doubleArg(0))
                                        .executes(ctx -> playtimeSet(ctx.getSource(), profile(ctx), DoubleArgumentType.getDouble(ctx, "hours"), false))))
                                .then(Commands.literal("add").then(Commands.argument("hours", DoubleArgumentType.doubleArg())
                                        .executes(ctx -> playtimeSet(ctx.getSource(), profile(ctx), DoubleArgumentType.getDouble(ctx, "hours"), true))))))
                .then(Commands.literal("color")
                        .then(Commands.argument("team", TeamArgument.create())
                                .then(colorArg(ctx -> adminColor(ctx.getSource(), TeamArgument.get(ctx, "team"), StringArgumentType.getString(ctx, "color"))))))
                .then(Commands.literal("transfer_claim")
                        .then(Commands.argument("team", TeamArgument.create())
                                .executes(ctx -> transfer(ctx.getSource(), TeamArgument.get(ctx, "team")))));
    }

    private static GameProfile profile(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        return profiles.iterator().next();
    }

    // ---------------------------------------------------------------- helpers

    private static ClaimRegion regionHere(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimedChunkImpl chunk = ClaimsCommands.mgr().getChunk(new ChunkDimPos(player));
        return chunk == null ? null : chunk.getRegion();
    }

    private static boolean isOp(CommandSourceStack source) {
        return dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(source);
    }

    /** The claim the player stands in, if they may edit it; else reports why and returns null. */
    private static ClaimRegion editableRegion(CommandSourceStack source) throws CommandSyntaxException {
        ClaimRegion region = regionHere(source);
        if (region == null) {
            source.sendFailure(Component.translatable("penguteams.claims.region.none_here"));
            return null;
        }
        if (!ClaimActions.canEditRegion(region, source.getPlayerOrException().getUUID(), isOp(source))) {
            source.sendFailure(Component.translatable(RegionActions.noEditKey(region), region.ownerData().getTeam().getColoredName()));
            return null;
        }
        return region;
    }

    private static Component flagText(ClaimRegion region, ClaimRegion.Flag flag) {
        return RegionActions.flagText(region, flag);
    }

    /** Sends the outcome to the command user; returns its count, or 0 on failure. */
    private static int report(CommandSourceStack source, ClaimActions.Outcome outcome, boolean broadcast) {
        if (outcome.success()) {
            source.sendSuccess(() -> outcome.message().copy().withStyle(ChatFormatting.GOLD), broadcast);
            return Math.max(1, outcome.count());
        }
        source.sendFailure(outcome.message());
        return 0;
    }

    private static String dimName(ClaimRegion region) {
        return region.getDimension().location().toString();
    }

    private static String trustNames(Collection<TrustedPlayer> entries) {
        List<String> parts = new ArrayList<>();
        for (TrustedPlayer e : entries) {
            parts.add(ClaimActions.currentName(e) + " (" + e.level().getDisplayName().getString() + ")");
        }
        parts.sort(String.CASE_INSENSITIVE_ORDER);
        return String.join(", ", parts);
    }

    // ---------------------------------------------------------------- player commands

    private static int rename(CommandSourceStack source, String name) throws CommandSyntaxException {
        ClaimRegion region = regionOrFail(source);
        return region == null ? 0 : report(source, RegionActions.rename(region, source.getPlayerOrException().getUUID(), source.getTextName(), isOp(source), name), false);
    }

    private static ClaimRegion regionOrFail(CommandSourceStack source) throws CommandSyntaxException {
        ClaimRegion region = regionHere(source);
        if (region == null) {
            source.sendFailure(Component.translatable("penguteams.claims.region.none_here"));
        }
        return region;
    }

    private static int info(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimRegion region = regionHere(source);
        if (region == null) {
            source.sendFailure(Component.translatable("penguteams.claims.region.none_here"));
            return 0;
        }
        ChunkTeamDataImpl data = region.ownerData();
        boolean canSeeTrust = ClaimActions.canViewTrust(data, player.getUUID(), isOp(source)) || region.getTrustLevel(player.getUUID()) != null;
        int[] c = region.centre();
        MutableComponent msg = Component.translatable("penguteams.claims.region.info.header", region.getDisplayComponent(), region.getId()).withStyle(ChatFormatting.GOLD);
        Component kind = Component.translatable(data.getTeam().isPlayerTeam() ? "penguteams.claims.region.info.kind_personal" : "penguteams.claims.region.info.kind_team").withStyle(ChatFormatting.GRAY);
        msg.append("\n").append(Component.translatable("penguteams.claims.region.info.owner", data.getTeam().getColoredName()).withStyle(ChatFormatting.WHITE).append(" ").append(kind));
        msg.append("\n").append(Component.translatable("penguteams.claims.region.info.size", region.size(), dimName(region), c[0] + ", " + c[1]).withStyle(ChatFormatting.WHITE));
        msg.append("\n").append((region.getPublicTrust() == null
                ? Component.translatable("penguteams.claims.region.info.public_none")
                : Component.translatable("penguteams.claims.region.info.public", region.getPublicTrust().getDisplayName())).withStyle(ChatFormatting.WHITE));
        msg.append("\n").append(Component.translatable("penguteams.claims.region.info.flags",
                flagText(region, ClaimRegion.Flag.EXPLOSIONS), flagText(region, ClaimRegion.Flag.MOB_GRIEFING), flagText(region, ClaimRegion.Flag.MESSAGES)).withStyle(ChatFormatting.WHITE));
        if (canSeeTrust) {
            msg.append("\n").append((region.getTrustedPlayers().isEmpty()
                    ? Component.translatable("penguteams.claims.region.info.trust_none")
                    : Component.translatable("penguteams.claims.region.info.trust", Component.literal(trustNames(region.getTrustedPlayers().values())).withStyle(ChatFormatting.YELLOW))).withStyle(ChatFormatting.WHITE));
            if (!data.getTrustedPlayers().isEmpty()) {
                msg.append("\n").append(Component.translatable("penguteams.claims.region.info.trust_team",
                        Component.literal(trustNames(data.getTrustedPlayers().values())).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.WHITE));
            }
        }
        ClaimedChunkImpl here = ClaimsCommands.mgr().getChunk(new ChunkDimPos(player));
        if (here != null && !data.isTeamMember(player.getUUID())) {
            TrustLevel mine = here.getPlayerTrust(player);
            msg.append("\n").append(Component.translatable("penguteams.claims.region.info.your_trust",
                    mine == null ? Component.literal("-") : mine.getDisplayName()).withStyle(ChatFormatting.WHITE));
            if (data.isAlly(player.getUUID())) {
                msg.append("\n").append(Component.translatable("penguteams.claims.region.info.ally").withStyle(ChatFormatting.AQUA));
            }
        }
        source.sendSuccess(() -> msg, false);
        return region.size();
    }

    private static int setFlag(CommandSourceStack source, ClaimRegion.Flag flag, Tristate value) throws CommandSyntaxException {
        ClaimRegion region = regionOrFail(source);
        return region == null ? 0 : report(source, RegionActions.setFlag(region, source.getPlayerOrException().getUUID(), isOp(source), flag, value), false);
    }

    private static int setPublic(CommandSourceStack source, TrustLevel level) throws CommandSyntaxException {
        ClaimRegion region = regionOrFail(source);
        return region == null ? 0 : report(source, RegionActions.setPublic(region, source.getPlayerOrException().getUUID(), isOp(source), level), false);
    }

    private static int abandonPrompt(CommandSourceStack source, String confirmCommand) throws CommandSyntaxException {
        ClaimRegion region = editableRegion(source);
        if (region == null) {
            return 0;
        }
        Component link = Component.literal("[" + confirmCommand + "]").withStyle(Style.EMPTY
                .withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, confirmCommand))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(confirmCommand))));
        source.sendSuccess(() -> Component.translatable("penguteams.claims.region.abandon_confirm", region.size(), region.describe(), link).withStyle(ChatFormatting.GOLD), false);
        return 0;
    }

    private static int abandon(CommandSourceStack source) throws CommandSyntaxException {
        ClaimRegion region = regionOrFail(source);
        return region == null ? 0 : report(source, RegionActions.abandon(source, region, source.getPlayerOrException().getUUID(), isOp(source)), true);
    }

    // ---------------------------------------------------------------- claim mode

    private static int showMode(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimedChunkManagerImpl m = ClaimsCommands.mgr();
        ChunkTeamDataImpl claiming = m.getClaimingData(player);
        Component where = claiming == null || claiming.getTeam().isPlayerTeam()
                ? Component.translatable("penguteams.claims.mode.personal")
                : Component.translatable("penguteams.claims.mode.team", claiming.getTeam().getColoredName());
        source.sendSuccess(() -> Component.translatable("penguteams.claims.mode.current", where).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    // ---------------------------------------------------------------- claim colours

    private static Component swatch(dev.penguteams.core.icon.Color4I c) {
        return Component.literal("\u2588\u2588 " + ClaimColors.hex(c)).withStyle(st -> st.withColor(c.rgb() & 0xFFFFFF));
    }

    private static int showColors(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        dev.penguteams.teams.data.TeamManagerImpl tm = (dev.penguteams.teams.data.TeamManagerImpl) dev.penguteams.teams.api.TeamsAPI.api().getManager();
        Team personal = tm.getPersonalTeamForPlayerID(player.getUUID());
        source.sendSuccess(() -> Component.translatable("penguteams.claims.color.personal", swatch(personal.getColor())).withStyle(ChatFormatting.GOLD), false);
        tm.getTeamForPlayer(player).filter(Team::isPartyTeam).ifPresent(party ->
                source.sendSuccess(() -> Component.translatable("penguteams.claims.color.team", party.getColoredName(), swatch(party.getColor())).withStyle(ChatFormatting.GOLD), false));
        ClaimRegion here = regionHere(source);
        if (here != null && here.hasColor()) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.color.claim_here", here.getDisplayComponent(),
                    swatch(dev.penguteams.core.icon.Color4I.rgb(here.getColor()))).withStyle(ChatFormatting.GOLD), false);
        }
        source.sendSuccess(() -> Component.translatable("penguteams.claims.color.help").withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int setColor(CommandSourceStack source, boolean personal, String value) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        dev.penguteams.core.icon.Color4I c = ClaimColors.parse(value);
        if (c == null) {
            source.sendFailure(Component.translatable("penguteams.claims.color.bad", value));
            return 0;
        }
        dev.penguteams.teams.data.TeamManagerImpl tm = (dev.penguteams.teams.data.TeamManagerImpl) dev.penguteams.teams.api.TeamsAPI.api().getManager();
        Team team;
        if (personal) {
            team = tm.getPersonalTeamForPlayerID(player.getUUID());
        } else {
            team = tm.getTeamForPlayer(player).filter(Team::isPartyTeam).orElse(null);
            if (team == null) {
                source.sendFailure(Component.translatable("penguteams.claims.color.no_party"));
                return 0;
            }
            if (!team.getRankForPlayer(player.getUUID()).isOfficerOrBetter() && !isOp(source)) {
                source.sendFailure(Component.translatable("penguteams.claims.color.officer_only"));
                return 0;
            }
        }
        ClaimColors.set(team, c);
        Team t = team;
        source.sendSuccess(() -> personal
                ? Component.translatable("penguteams.claims.color.set_personal", swatch(c)).withStyle(ChatFormatting.GREEN)
                : Component.translatable("penguteams.claims.color.set_team", t.getColoredName(), swatch(c)).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int setClaimColor(CommandSourceStack source, String value) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimRegion r = regionHere(source);
        if (r == null) {
            source.sendFailure(Component.translatable("penguteams.claims.region.none_here"));
            return 0;
        }
        return report(source, RegionActions.setColor(r, player.getUUID(), isOp(source), value), false);
    }

    private static int adminColor(CommandSourceStack source, Team team, String value) {
        dev.penguteams.core.icon.Color4I c = ClaimColors.parse(value);
        if (c == null) {
            source.sendFailure(Component.translatable("penguteams.claims.color.bad", value));
            return 0;
        }
        ClaimColors.set(team, c);
        source.sendSuccess(() -> Component.translatable("penguteams.claims.color.set_team", team.getColoredName(), swatch(c)).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setMode(CommandSourceStack source, boolean personal) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return report(source, RegionActions.setClaimMode(ClaimsCommands.mgr(), player.getUUID(), personal), false);
    }

    // ---------------------------------------------------------------- lists

    private static int listOwn(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimedChunkManagerImpl m = ClaimsCommands.mgr();
        ChunkTeamDataImpl effective = m.getOrCreateData(player);
        ChunkTeamDataImpl personal = m.getPersonalData(player.getUUID());
        int n = 0;
        if (personal != null && personal != effective) {
            n += list(source, personal);
        }
        if (effective != null) {
            n += list(source, effective);
        }
        if (personal != null) {
            sendAllowance(source, personal, player.getGameProfile(), player);
        }
        return n;
    }

    private static int listTeam(CommandSourceStack source, Team team) throws CommandSyntaxException {
        return list(source, ClaimsCommands.mgr().getOrCreateData(team));
    }

    private static int list(CommandSourceStack source, ChunkTeamDataImpl data) {
        List<ClaimRegion> regions = new ArrayList<>(data.getRegions());
        Component kind = Component.translatable(data.getTeam().isPlayerTeam() ? "penguteams.claims.region.info.kind_personal" : "penguteams.claims.region.info.kind_team");
        if (regions.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.region.list.none", data.getTeam().getColoredName()).withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        regions.sort(Comparator.comparing((ClaimRegion r) -> r.getDimension().location().toString()).thenComparingInt(ClaimRegion::getId));
        MutableComponent msg = Component.translatable("penguteams.claims.region.list.header", data.getTeam().getColoredName(), kind).withStyle(ChatFormatting.GOLD);
        boolean op = isOp(source);
        for (ClaimRegion r : regions) {
            int[] c = r.centre();
            String where = c[0] + ", " + c[1];
            MutableComponent pos = Component.literal(where).withStyle(ChatFormatting.WHITE);
            if (op) {
                String tp = "/execute in " + dimName(r) + " run tp @s " + c[0] + " ~ " + c[1];
                pos = pos.withStyle(Style.EMPTY.withColor(ChatFormatting.WHITE).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, tp))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(tp))));
            }
            msg.append("\n").append(Component.translatable("penguteams.claims.region.list.line", r.getId(), r.getDisplayComponent(), r.size(),
                    dimName(r), pos).withStyle(ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> msg, false);
        return regions.size();
    }

    // ---------------------------------------------------------------- allowance

    private enum Change { ADD, SET_TOTAL, SET_BONUS }

    private static ChunkTeamDataImpl personalOf(CommandSourceStack source, GameProfile profile) throws CommandSyntaxException {
        ChunkTeamDataImpl personal = ClaimsCommands.mgr().getPersonalData(profile.getId());
        if (personal == null) {
            source.sendFailure(Component.translatable("penguteams.claims.unknown_player", profile.getName()));
        }
        return personal;
    }

    private static int allowanceGet(CommandSourceStack source, GameProfile profile) throws CommandSyntaxException {
        ChunkTeamDataImpl personal = personalOf(source, profile);
        if (personal == null) {
            return 0;
        }
        ServerPlayer online = source.getServer().getPlayerList().getPlayer(profile.getId());
        return sendAllowance(source, personal, profile, online);
    }

    private static int sendAllowance(CommandSourceStack source, ChunkTeamDataImpl personal, GameProfile profile, ServerPlayer online) {
        RegionActions.Allowance a = RegionActions.allowance(personal, online);
        MutableComponent msg = Component.translatable("penguteams.claims.allowance.header", Component.literal(profile.getName()).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GOLD);
        if (a.playtimeEnabled()) {
            msg.append("\n").append(Component.translatable("penguteams.claims.allowance.start", a.start()).withStyle(ChatFormatting.WHITE));
            msg.append("\n").append(Component.translatable("penguteams.claims.allowance.playtime", a.playtime(),
                    String.format(Locale.ROOT, "%.1f", a.activeMinutes() / 60D), fmt(a.perHour()), a.cap() > 0 ? String.valueOf(a.cap()) : "-").withStyle(ChatFormatting.WHITE));
            if (a.nextMinutes() > 0) {
                msg.append("\n").append(Component.translatable("penguteams.claims.allowance.next", String.valueOf(a.nextMinutes())).withStyle(ChatFormatting.GRAY));
            }
        } else {
            msg.append("\n").append(Component.translatable("penguteams.claims.allowance.playtime_off", a.base()).withStyle(ChatFormatting.WHITE));
        }
        msg.append("\n").append(Component.translatable("penguteams.claims.allowance.bonus", a.bonus()).withStyle(ChatFormatting.WHITE));
        msg.append("\n").append(Component.translatable("penguteams.claims.allowance.total", a.total()).withStyle(ChatFormatting.GREEN));
        if (a.team() != null) {
            msg.append("\n").append(Component.translatable("penguteams.claims.allowance.used_party", a.personalUsed(), a.contribution(),
                    a.team().getColoredName(), a.teamUsed(), a.teamLimit()).withStyle(ChatFormatting.GRAY));
        } else {
            msg.append("\n").append(Component.translatable("penguteams.claims.allowance.used_solo", a.personalUsed(), a.total()).withStyle(ChatFormatting.GRAY));
        }
        source.sendSuccess(() -> msg, false);
        return a.total();
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }

    private static int allowanceChange(CommandSourceStack source, GameProfile profile, int amount, Change change) throws CommandSyntaxException {
        ChunkTeamDataImpl personal = personalOf(source, profile);
        if (personal == null) {
            return 0;
        }
        RegionActions.Change c = RegionActions.Change.valueOf(change.name());
        return report(source, RegionActions.changeAllowance(source.getServer(), personal, profile, amount, c, source.getTextName()), true);
    }

    private static int playtimeGet(CommandSourceStack source, GameProfile profile) throws CommandSyntaxException {
        ChunkTeamDataImpl personal = personalOf(source, profile);
        if (personal == null) {
            return 0;
        }
        String hours = String.format(Locale.ROOT, "%.1f", personal.getActivePlayMinutes() / 60D);
        source.sendSuccess(() -> Component.translatable("penguteams.claims.playtime.get", Component.literal(profile.getName()).withStyle(ChatFormatting.YELLOW), hours), false);
        return (int) Math.min(Integer.MAX_VALUE, personal.getActivePlayMinutes() / 60);
    }

    private static int playtimeSet(CommandSourceStack source, GameProfile profile, double hours, boolean add) throws CommandSyntaxException {
        ChunkTeamDataImpl personal = personalOf(source, profile);
        if (personal == null) {
            return 0;
        }
        return report(source, RegionActions.setPlaytime(source.getServer(), personal, profile, hours, add, source.getTextName()), true);
    }

    // ---------------------------------------------------------------- admin transfer

    private static int transfer(CommandSourceStack source, Team team) throws CommandSyntaxException {
        ClaimRegion region = regionOrFail(source);
        return region == null ? 0 : report(source, RegionActions.transfer(region, ClaimsCommands.mgr().getOrCreateData(team), source.getTextName()), true);
    }
}
