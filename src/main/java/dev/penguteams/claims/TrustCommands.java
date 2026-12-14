package dev.penguteams.claims;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.penguteams.claims.ClaimActions.Authority;
import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.TrustTarget;
import dev.penguteams.claims.data.ClaimedChunkImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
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
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * Per-player trust and the player-facing claim commands. Every command exists as
 * {@code /penguteams claims <name>}; when the server config {@code short_commands} is on, the same commands are
 * also available as top-level shortcuts ({@code /trust}, {@code /untrust}, {@code /claim}...).
 * <p>
 * Trust commands act on the team owning the chunk the player stands in, or on the player's own team outside
 * claims. They may be used by that team's owner and officers, by players with {@link TrustLevel#MANAGER} trust in
 * it (who can grant at most {@link TrustLevel#BUILD} and can't change other managers) and by operators.
 * The rules and the actions themselves live in {@link ClaimActions}, shared with the web panel.
 */
public final class TrustCommands {
    private static final String ROOT_FORM = "/penguteams claims ";

    private TrustCommands() {
    }


    // ---------------------------------------------------------------- registration

    /** Adds the trust / claim-list subcommands to {@code /penguteams claims}. */
    static void addSubcommands(LiteralArgumentBuilder<CommandSourceStack> claims) {
        claims.then(grantNode("trust", TrustLevel.BUILD))
                .then(grantNode("containertrust", TrustLevel.CONTAINER))
                .then(grantNode("accesstrust", TrustLevel.ACCESS))
                .then(grantNode("permissiontrust", TrustLevel.MANAGER))
                .then(untrustNode("untrust"))
                .then(trustListNode("trustlist"))
                .then(abandonAllNode("abandonallclaims", ROOT_FORM + "abandonallclaims confirm"))
                .then(claimsListNode("claimslist"))
                .then(ignoreClaimsNode("ignoreclaims"));
        ClaimRegionCommands.addSubcommands(claims);
        MarketCommands.addSubcommands(claims);
    }

    /** Lets other command classes add short forms with the same rules. */
    interface ShortcutRegistrar {
        void add(LiteralArgumentBuilder<CommandSourceStack> node, String longForm);
    }

    /**
     * Registers the top-level shortcuts. They are always added to the tree but hidden behind the
     * {@code short_commands} requirement, because commands are registered before the per-world config is read;
     * a change of the setting resends the command trees (see {@link ClaimsWorldConfig}).
     */
    static void registerShortcuts(CommandDispatcher<CommandSourceStack> dispatcher) {
        shortcut(dispatcher, grantNode("trust", TrustLevel.BUILD), "trust");
        shortcut(dispatcher, grantNode("containertrust", TrustLevel.CONTAINER), "containertrust");
        shortcut(dispatcher, grantNode("accesstrust", TrustLevel.ACCESS), "accesstrust");
        shortcut(dispatcher, grantNode("permissiontrust", TrustLevel.MANAGER), "permissiontrust");
        shortcut(dispatcher, untrustNode("untrust"), "untrust");
        shortcut(dispatcher, trustListNode("trustlist"), "trustlist");
        shortcut(dispatcher, Commands.literal("claim")
                .executes(ctx -> ClaimsCommands.claim(ctx.getSource(), ClaimsCommands.claimTeam(ctx.getSource()), 0)), "claim");
        shortcut(dispatcher, Commands.literal("abandonclaim")
                .executes(ctx -> ClaimsCommands.unclaim(ctx.getSource(), ClaimsCommands.selfTeam(ctx.getSource()), 0)), "unclaim");
        shortcut(dispatcher, abandonAllNode("abandonallclaims", "/abandonallclaims confirm"), "abandonallclaims");
        shortcut(dispatcher, claimsListNode("claimslist"), "claimslist");
        shortcut(dispatcher, ignoreClaimsNode("ignoreclaims"), "ignoreclaims");
        ClaimRegionCommands.registerShortcuts((node, longForm) -> shortcut(dispatcher, node, longForm));
        MarketCommands.registerShortcuts((node, longForm) -> shortcut(dispatcher, node, longForm));
    }

    private static void shortcut(CommandDispatcher<CommandSourceStack> dispatcher, LiteralArgumentBuilder<CommandSourceStack> node, String longForm) {
        String name = node.getLiteral();
        if (dispatcher.getRoot().getChild(name) != null) {
            // never merge into (and take over) another mod's command of the same name
            ClaimsModule.LOGGER.info("/{} is already registered by another mod; use {}{} instead", name, ROOT_FORM, longForm);
            return;
        }
        // a short form checks the same permission node as its long form (/claimsell -> penguteams.command.claims.claimsell)
        LiteralArgumentBuilder<CommandSourceStack> withPerms = dev.penguteams.core.integration.permissions.CommandPerms.apply(node, "claims." + longForm);
        Predicate<CommandSourceStack> own = withPerms.getRequirement();
        Predicate<CommandSourceStack> enabled = s -> ClaimsWorldConfig.SHORT_COMMANDS.get();
        dispatcher.register(withPerms.requires(enabled.and(own)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> grantNode(String name, TrustLevel level) {
        return Commands.literal(name)
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .suggests(TrustCommands::suggestTrustable)
                        .executes(ctx -> trust(ctx.getSource(), GameProfileArgument.getGameProfiles(ctx, "player"), level, false))
                        .then(Commands.literal("all")
                                .executes(ctx -> trust(ctx.getSource(), GameProfileArgument.getGameProfiles(ctx, "player"), level, true))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> untrustNode(String name) {
        return Commands.literal(name)
                .then(Commands.literal("all")
                        .executes(ctx -> untrustAll(ctx.getSource())))
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .suggests(TrustCommands::suggestTrusted)
                        .executes(ctx -> untrust(ctx.getSource(), GameProfileArgument.getGameProfiles(ctx, "player"), false))
                        .then(Commands.literal("all")
                                .executes(ctx -> untrust(ctx.getSource(), GameProfileArgument.getGameProfiles(ctx, "player"), true))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> trustListNode(String name) {
        return Commands.literal(name).executes(ctx -> trustList(ctx.getSource()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> abandonAllNode(String name, String confirmCommand) {
        return Commands.literal(name)
                .executes(ctx -> abandonAllPrompt(ctx.getSource(), confirmCommand))
                .then(Commands.literal("confirm")
                        .executes(ctx -> abandonAll(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> claimsListNode(String name) {
        return Commands.literal(name)
                .executes(ctx -> claimsList(ctx.getSource(), ClaimsCommands.selfTeam(ctx.getSource())))
                .then(ClaimsCommands.forTeam(TrustCommands::claimsList));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> ignoreClaimsNode(String name) {
        return Commands.literal(name)
                .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                .executes(ctx -> ClaimsCommands.bypassProtection(ctx.getSource()));
    }

    // ---------------------------------------------------------------- helpers

    /** The team owning the chunk the player stands in, else the player's own team. */
    private static ChunkTeamDataImpl targetData(ServerPlayer player) throws CommandSyntaxException {
        ClaimedChunkManagerImpl m = ClaimsCommands.mgr();
        ClaimedChunkImpl chunk = m.getChunk(new ChunkDimPos(player));
        if (chunk != null) {
            return chunk.getTeamData();
        }
        ChunkTeamDataImpl own = m.getOrCreateData(player);
        if (own == null) {
            throw TeamArgument.TEAM_NOT_FOUND.create(player.getUUID());
        }
        return own;
    }

    /**
     * What a trust command changes: the named claim the player stands in, or with {@code all} every claim of the
     * team owning it; outside claims, every claim of the player's own team.
     */
    static TrustTarget target(ServerPlayer player, boolean all) throws CommandSyntaxException {
        ClaimedChunkImpl chunk = ClaimsCommands.mgr().getChunk(new ChunkDimPos(player));
        if (chunk != null && !all && chunk.getRegion() != null) {
            return chunk.getRegion();
        }
        return targetData(player);
    }

    @Nullable
    private static TrustTarget targetOrNull(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null || ClaimedChunkManagerImpl.getInstance() == null) {
            return null;
        }
        try {
            return target(player, false);
        } catch (CommandSyntaxException ex) {
            return null;
        }
    }

    @Nullable
    private static ChunkTeamDataImpl targetDataOrNull(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null || ClaimedChunkManagerImpl.getInstance() == null) {
            return null;
        }
        try {
            return targetData(player);
        } catch (CommandSyntaxException ex) {
            return null;
        }
    }

    private static Authority authority(CommandSourceStack source, ServerPlayer player, TrustTarget data) {
        return ClaimActions.authority(data, player.getUUID(), dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(source));
    }

    /** Sends the outcome to the command user; returns true on success. */
    private static boolean report(CommandSourceStack source, ClaimActions.Outcome outcome, boolean broadcast) {
        if (outcome.success()) {
            source.sendSuccess(outcome::message, broadcast);
            if (outcome.note() != null) {
                source.sendSuccess(outcome::note, false);
            }
        } else {
            source.sendFailure(outcome.message());
        }
        return outcome.success();
    }

    // ---------------------------------------------------------------- trust

    private static int trust(CommandSourceStack source, Collection<GameProfile> profiles, TrustLevel level, boolean all) throws CommandSyntaxException {
        ServerPlayer actor = source.getPlayerOrException();
        TrustTarget data = target(actor, all);
        Authority authority = authority(source, actor, data);
        ClaimActions.Outcome pre = ClaimActions.checkGrant(data, authority, level);
        if (pre != null) {
            report(source, pre, false);
            return 0;
        }
        int changed = 0;
        for (GameProfile profile : profiles) {
            if (profile.getId() != null && report(source, ClaimActions.grant(source.getServer(), data, authority, actor.getGameProfile(), profile, level), false)) {
                changed++;
            }
        }
        return changed;
    }

    private static int untrust(CommandSourceStack source, Collection<GameProfile> profiles, boolean all) throws CommandSyntaxException {
        ServerPlayer actor = source.getPlayerOrException();
        TrustTarget data = target(actor, all);
        Authority authority = authority(source, actor, data);
        ClaimActions.Outcome pre = ClaimActions.checkManage(data, authority);
        if (pre != null) {
            report(source, pre, false);
            return 0;
        }
        int removed = 0;
        for (GameProfile profile : profiles) {
            if (profile.getId() != null && report(source, ClaimActions.revoke(source.getServer(), data, authority, actor.getGameProfile(), profile), false)) {
                removed++;
            }
        }
        return removed;
    }

    private static int untrustAll(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer actor = source.getPlayerOrException();
        TrustTarget data = target(actor, false);
        ClaimActions.Outcome outcome = ClaimActions.revokeAll(source.getServer(), data, authority(source, actor, data), actor.getGameProfile());
        report(source, outcome, false);
        return outcome.count();
    }

    private static int trustList(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer actor = source.getPlayerOrException();
        TrustTarget target = target(actor, false);
        ChunkTeamDataImpl data = target.ownerData();
        boolean op = dev.penguteams.core.integration.permissions.CommandPerms.isAdmin(source);
        if (!ClaimActions.canViewTrust(data, actor.getUUID(), op) && target.getTrustLevel(actor.getUUID()) == null) {
            source.sendFailure(Component.translatable("penguteams.claims.trustlist.no_permission", target.describe()));
            return 0;
        }
        int n = 0;
        if (target != data) {
            n += sendTrustList(source, target, "penguteams.claims.trustlist.header");
            if (!data.getTrustedPlayers().isEmpty()) {
                n += sendTrustList(source, data, "penguteams.claims.trustlist.team_wide_header");
            }
            return n;
        }
        return sendTrustList(source, data, "penguteams.claims.trustlist.header");
    }

    private static int sendTrustList(CommandSourceStack source, TrustTarget data, String headerKey) {
        Map<UUID, TrustedPlayer> entries = data.getTrustedPlayers();
        if (entries.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("penguteams.claims.trustlist.empty", data.describe()), false);
            return 0;
        }
        Component headerArg = headerKey.endsWith("team_wide_header") ? data.ownerData().getTeam().getColoredName() : data.describe();
        MutableComponent msg = Component.translatable(headerKey, headerArg).withStyle(ChatFormatting.GOLD);
        TrustLevel[] levels = TrustLevel.values();
        for (int i = levels.length - 1; i >= 0; i--) {
            TrustLevel level = levels[i];
            List<String> names = new ArrayList<>();
            for (TrustedPlayer entry : entries.values()) {
                if (entry.level() == level) {
                    names.add(ClaimActions.currentName(entry));
                }
            }
            if (!names.isEmpty()) {
                names.sort(String.CASE_INSENSITIVE_ORDER);
                msg.append("\n").append(Component.translatable("penguteams.claims.trustlist.line",
                        level.getDisplayName().copy().withStyle(ChatFormatting.AQUA),
                        Component.literal(String.join(", ", names)).withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.WHITE));
            }
        }
        source.sendSuccess(() -> msg, false);
        return entries.size();
    }

    // ---------------------------------------------------------------- claims

    private static int abandonAllPrompt(CommandSourceStack source, String confirmCommand) throws CommandSyntaxException {
        Team team = ClaimsCommands.selfTeam(source);
        ChunkTeamDataImpl data = ClaimsCommands.mgr().getOrCreateData(team);
        int count = data.getClaimedChunks().size();
        if (count == 0) {
            source.sendFailure(Component.translatable("penguteams.claims.abandonall.none", team.getColoredName()));
            return 0;
        }
        Component link = Component.literal("[" + confirmCommand + "]").withStyle(Style.EMPTY
                .withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, confirmCommand))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(confirmCommand))));
        source.sendSuccess(() -> Component.translatable("penguteams.claims.abandonall.confirm", count, team.getColoredName(), link)
                .withStyle(ChatFormatting.GOLD), false);
        return 0;
    }

    private static int abandonAll(CommandSourceStack source) throws CommandSyntaxException {
        Team team = ClaimsCommands.selfTeam(source);
        return report(source, ClaimActions.abandonAll(source, ClaimsCommands.mgr().getOrCreateData(team)), true) ? Command.SINGLE_SUCCESS : 0;
    }

    private static int claimsList(CommandSourceStack source, Team team) throws CommandSyntaxException {
        ChunkTeamDataImpl data = ClaimsCommands.mgr().getOrCreateData(team);
        Map<String, int[]> perDim = ClaimActions.claimCounts(data);
        boolean unlimited = team.isServerTeam();
        Component maxClaims = unlimited ? Component.translatable("penguteams.claims.claimslist.unlimited") : Component.literal(String.valueOf(data.getMaxClaimChunks()));
        Component maxForced = unlimited ? Component.translatable("penguteams.claims.claimslist.unlimited") : Component.literal(String.valueOf(data.getMaxForceLoadChunks()));
        MutableComponent msg = Component.translatable("penguteams.claims.claimslist.header", team.getColoredName()).withStyle(ChatFormatting.GOLD)
                .append("\n")
                .append(Component.translatable("penguteams.claims.claimslist.totals",
                        data.getClaimedChunks().size(), maxClaims, data.getForceLoadedChunks().size(), maxForced).withStyle(ChatFormatting.WHITE));
        if (perDim.isEmpty()) {
            msg.append("\n").append(Component.translatable("penguteams.claims.claimslist.none").withStyle(ChatFormatting.GRAY));
        }
        perDim.forEach((dim, counts) -> msg.append("\n").append(Component.translatable("penguteams.claims.claimslist.dimension",
                Component.literal(dim).withStyle(ChatFormatting.AQUA), counts[0], counts[1]).withStyle(ChatFormatting.GRAY)));
        source.sendSuccess(() -> msg, false);
        return data.getClaimedChunks().size();
    }

    // ---------------------------------------------------------------- suggestions

    /** Online players first, then every player the server knows; minus the user and members of the target team. */
    private static CompletableFuture<Suggestions> suggestTrustable(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        CommandSourceStack source = ctx.getSource();
        ChunkTeamDataImpl data = targetDataOrNull(source);
        ServerPlayer self = source.getPlayer();
        Predicate<UUID> skip = id -> self != null && id.equals(self.getUUID()) || data != null && data.getTeam().getRankForPlayer(id).isMemberOrBetter();
        List<String> online = new ArrayList<>();
        for (ServerPlayer p : source.getServer().getPlayerList().getPlayers()) {
            if (!skip.test(p.getUUID())) {
                online.add(p.getGameProfile().getName());
            }
        }
        online.sort(String.CASE_INSENSITIVE_ORDER);
        TreeSet<String> offline = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (TeamsAPI.api().isManagerLoaded()) {
            TeamManager manager = TeamsAPI.api().getManager();
            for (UUID id : manager.getKnownPlayerTeams().keySet()) {
                if (!skip.test(id) && !manager.isPlayerOnline(id)) {
                    manager.getPlayerNameString(id).ifPresent(offline::add);
                }
            }
        }
        online.addAll(offline);
        return SharedSuggestionProvider.suggest(online, builder);
    }

    private static CompletableFuture<Suggestions> suggestTrusted(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        TrustTarget data = targetOrNull(ctx.getSource());
        if (data == null) {
            return builder.buildFuture();
        }
        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (TrustedPlayer entry : data.getTrustedPlayers().values()) {
            names.add(ClaimActions.currentName(entry));
        }
        for (TrustedPlayer entry : data.ownerData().getTrustedPlayers().values()) {
            names.add(ClaimActions.currentName(entry));
        }
        return SharedSuggestionProvider.suggest(names, builder);
    }
}
