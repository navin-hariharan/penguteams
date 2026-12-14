package dev.penguteams.teams.data;

import dev.penguteams.PenguCommands;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.penguteams.teams.api.PartyCreationValidator;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.TeamStagesHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.TeamsModule;
import dev.penguteams.teams.api.event.TeamInfoEvent;
import dev.penguteams.teams.api.property.TeamPropertyArgument;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * {@code /penguteams team ...}. Requirements based on
 * the player's party rank are re-evaluated whenever the command tree is re-sent (rank changes do that).
 */
public final class TeamsCommands {
    private TeamsCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        PenguCommands.register(dispatcher, Commands.literal("team")
                .then(Commands.literal("party")
                        .then(Commands.literal("create")
                                .requires(TeamsCommands::hasNoParty)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> tryCreateParty(ctx.getSource(), StringArgumentType.getString(ctx, "name"))))
                                .executes(ctx -> tryCreateParty(ctx.getSource(), "")))
                        .then(Commands.literal("join")
                                .requires(TeamsCommands::hasNoParty)
                                .then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> partyTeamArg(ctx, TeamRank.INVITED).join(ctx.getSource().getPlayerOrException()))))
                        .then(Commands.literal("decline")
                                .requires(TeamsCommands::hasNoParty)
                                .then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> partyTeamArg(ctx, TeamRank.INVITED).declineInvitation(ctx.getSource()))))
                        .then(Commands.literal("leave")
                                .requires(s -> hasParty(s, TeamRank.MEMBER))
                                .executes(ctx -> ownParty(ctx, TeamRank.MEMBER).leave(ctx.getSource().getPlayerOrException().getUUID())))
                        .then(Commands.literal("invite")
                                .requires(s -> hasParty(s, TeamRank.OFFICER))
                                .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                        .executes(ctx -> ownParty(ctx, TeamRank.OFFICER).invite(ctx.getSource().getPlayerOrException(), profiles(ctx, "players")))))
                        .then(Commands.literal("kick")
                                .requires(s -> hasParty(s, TeamRank.OFFICER))
                                .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                        .executes(ctx -> ownParty(ctx, TeamRank.OFFICER).kick(ctx.getSource(), profiles(ctx, "players")))))
                        .then(Commands.literal("transfer_ownership")
                                .requires(s -> hasParty(s, TeamRank.OWNER))
                                .then(Commands.argument("player_id", GameProfileArgument.gameProfile())
                                        .executes(ctx -> ownParty(ctx, TeamRank.OWNER).transferOwnership(ctx.getSource(), profiles(ctx, "player_id")))))
                        .then(Commands.literal("transfer_ownership_for")
                                .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                                .then(teamArg(TeamType.PARTY)
                                        .then(Commands.argument("player_id", GameProfileArgument.gameProfile())
                                                .executes(ctx -> partyTeamArg(ctx, TeamRank.NONE).transferOwnership(ctx.getSource(), profiles(ctx, "player_id"))))))
                        .then(Commands.literal("settings")
                                .requires(s -> hasParty(s, TeamRank.OWNER))
                                .then(Commands.argument("key", TeamPropertyArgument.create())
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(ctx -> ownParty(ctx, TeamRank.OWNER).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), string(ctx, "value"))))
                                        .executes(ctx -> ownParty(ctx, TeamRank.OWNER).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), ""))))
                        .then(Commands.literal("settings_for")
                                .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                                .then(teamArg(TeamType.PARTY)
                                        .then(Commands.argument("key", TeamPropertyArgument.create())
                                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                                        .executes(ctx -> partyTeamArg(ctx, TeamRank.NONE).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), string(ctx, "value"))))
                                                .executes(ctx -> partyTeamArg(ctx, TeamRank.NONE).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), "")))))
                        .then(Commands.literal("allies")
                                .requires(s -> hasParty(s, TeamRank.MEMBER))
                                .then(Commands.literal("add")
                                        .requires(s -> hasParty(s, TeamRank.OFFICER))
                                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                                .executes(ctx -> ownParty(ctx, TeamRank.OFFICER).addAlly(ctx.getSource(), profiles(ctx, "player")))))
                                .then(Commands.literal("remove")
                                        .requires(s -> hasParty(s, TeamRank.OFFICER))
                                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                                .executes(ctx -> ownParty(ctx, TeamRank.OFFICER).removeAlly(ctx.getSource(), profiles(ctx, "player")))))
                                .then(Commands.literal("list")
                                        .requires(s -> hasParty(s, TeamRank.MEMBER))
                                        .executes(ctx -> ownParty(ctx, TeamRank.MEMBER).listAllies(ctx.getSource()))))
                        .then(Commands.literal("alliance")
                                .requires(s -> hasParty(s, TeamRank.MEMBER))
                                .then(Commands.literal("request").then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> alliance(ctx, "request"))))
                                .then(Commands.literal("accept").then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> alliance(ctx, "accept"))))
                                .then(Commands.literal("decline").then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> alliance(ctx, "decline"))))
                                .then(Commands.literal("end").then(teamArg(TeamType.PARTY)
                                        .executes(ctx -> alliance(ctx, "end"))))
                                .then(Commands.literal("list")
                                        .executes(ctx -> listAlliances(ctx.getSource(), ownParty(ctx, TeamRank.MEMBER)))))
                        .then(warNode()))
                .then(Commands.literal("server")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(Commands.literal("endwar").then(teamArg(TeamType.PARTY).executes(ctx -> endWar(ctx.getSource(), teamArg(ctx, Team::isPartyTeam)))))
                        .then(Commands.literal("create")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            TeamsAPI.api().getManager().createServerTeam(ctx.getSource(), string(ctx, "name"), null, null);
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("delete")
                                .then(teamArg(TeamType.SERVER)
                                        .executes(ctx -> serverTeamArg(ctx).delete(ctx.getSource()))))
                        .then(Commands.literal("settings")
                                .then(teamArg(TeamType.SERVER)
                                        .then(Commands.argument("key", TeamPropertyArgument.create())
                                                .then(Commands.argument("value", StringArgumentType.greedyString())
                                                        .executes(ctx -> serverTeamArg(ctx).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), string(ctx, "value"))))
                                                .executes(ctx -> serverTeamArg(ctx).settings(ctx.getSource(), TeamPropertyArgument.get(ctx, "key"), ""))))))
                .then(Commands.literal("msg")
                        .then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ownTeam(ctx).sendMessage(ctx.getSource().getPlayerOrException().getUUID(), string(ctx, "text"));
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("info")
                        .then(teamArg(null)
                                .executes(ctx -> info(ctx.getSource(), TeamArgument.get(ctx, "team"))))
                        .executes(ctx -> info(ctx.getSource(), ownTeam(ctx))))
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource(), t -> true))
                        .then(Commands.literal("parties").executes(ctx -> list(ctx.getSource(), Team::isPartyTeam)))
                        .then(Commands.literal("server_teams").executes(ctx -> list(ctx.getSource(), Team::isServerTeam)))
                        .then(Commands.literal("players").executes(ctx -> list(ctx.getSource(), Team::isPlayerTeam))))
                .then(Commands.literal("force-disband")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(teamArg(TeamType.PARTY)
                                .executes(ctx -> partyTeamArg(ctx, TeamRank.NONE).forceDisband(ctx.getSource()))))
                .then(Commands.literal("redirect_chat")
                        .executes(TeamsCommands::toggleChatRedirect))
                .then(Commands.literal("force-add")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(teamArg(TeamType.PARTY)
                                .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                        .executes(TeamsCommands::forceAdd))))
                .then(Commands.literal("force-remove")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(teamArg(TeamType.PARTY)
                                .then(Commands.argument("players", GameProfileArgument.gameProfile())
                                        .executes(ctx -> partyTeamArg(ctx, TeamRank.NONE).kick(ctx.getSource(), profiles(ctx, "players"))))))
                .then(Commands.literal("teamstage")
                        .requires(dev.penguteams.core.integration.permissions.CommandPerms.op())
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("add")
                                        .then(Commands.argument("stage", StringArgumentType.string())
                                                .executes(ctx -> updateTeamStage(ctx, EntityArgument.getPlayer(ctx, "player"), StringArgumentType.getString(ctx, "stage"), true))))
                                .then(Commands.literal("remove")
                                        .then(Commands.argument("stage", StringArgumentType.string())
                                                .executes(ctx -> updateTeamStage(ctx, EntityArgument.getPlayer(ctx, "player"), StringArgumentType.getString(ctx, "stage"), false))))
                                .then(Commands.literal("list")
                                        .executes(ctx -> listTeamStages(ctx, EntityArgument.getPlayer(ctx, "player"))))))
        );
    }

    // ---------------------------------------------------------------- requirements

    private static boolean isOpOrSingleplayer(CommandSourceStack source) {
        return source.getServer().isSingleplayer() || source.hasPermission(2);
    }

    private static boolean hasNoParty(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player && TeamsAPI.api().isManagerLoaded()) {
            return TeamsAPI.api().getManager().getTeamForPlayerID(player.getUUID()).map(t -> !t.isPartyTeam()).orElse(false);
        }
        return false;
    }

    private static boolean hasParty(CommandSourceStack source, TeamRank rank) {
        if (source.getEntity() instanceof ServerPlayer player && TeamsAPI.api().isManagerLoaded()) {
            UUID id = player.getUUID();
            return TeamsAPI.api().getManager().getTeamForPlayerID(id).map(t -> t.isPartyTeam() && t.getRankForPlayer(id).isAtLeast(rank)).orElse(false);
        }
        return false;
    }

    // ---------------------------------------------------------------- argument helpers

    private static RequiredArgumentBuilder<CommandSourceStack, TeamArgumentProvider> teamArg(TeamType type) {
        return Commands.argument("team", TeamArgument.create(type));
    }

    private static String string(CommandContext<?> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    private static Collection<GameProfile> profiles(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return GameProfileArgument.getGameProfiles(ctx, name);
    }

    private static Team ownTeam(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        return TeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(player.getUUID()));
    }

    private static PartyTeam ownParty(CommandContext<CommandSourceStack> ctx, TeamRank minRank) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Team team = ownTeam(ctx);
        if (!(team instanceof PartyTeam party)) {
            throw TeamArgument.NOT_IN_PARTY.create();
        }
        if (!party.getRankForPlayer(player.getUUID()).isAtLeast(minRank)) {
            throw TeamArgument.CANT_EDIT.create(team.getName());
        }
        return party;
    }

    private static Team teamArg(CommandContext<CommandSourceStack> ctx, Predicate<Team> predicate) throws CommandSyntaxException {
        Team team = TeamArgument.get(ctx, "team");
        if (!predicate.test(team)) {
            throw TeamArgument.TEAM_NOT_FOUND.create(team.getName());
        }
        return team;
    }

    private static ServerTeam serverTeamArg(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return (ServerTeam) teamArg(ctx, Team::isServerTeam);
    }

    private static PartyTeam partyTeamArg(CommandContext<CommandSourceStack> ctx, TeamRank rank) throws CommandSyntaxException {
        PartyTeam team = (PartyTeam) teamArg(ctx, Team::isPartyTeam);
        if (rank != TeamRank.NONE && !team.getRankForPlayer(ctx.getSource().getPlayerOrException().getUUID()).isAtLeast(rank)) {
            throw TeamArgument.NOT_INVITED.create(team.getName());
        }
        return team;
    }

    // ---------------------------------------------------------------- wars

    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> warNode() {
        return Commands.literal("war")
                .requires(s -> hasParty(s, TeamRank.MEMBER))
                .executes(ctx -> warStatus(ctx.getSource(), ownParty(ctx, TeamRank.MEMBER)))
                .then(Commands.literal("declare").then(teamArg(TeamType.PARTY)
                        .then(Commands.argument("minutes", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 10080))
                                .executes(ctx -> war(ctx, "declare", com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "minutes"))))))
                .then(Commands.literal("accept").then(teamArg(TeamType.PARTY).executes(ctx -> war(ctx, "accept", 0))))
                .then(Commands.literal("decline").then(teamArg(TeamType.PARTY).executes(ctx -> war(ctx, "decline", 0))))
                .then(Commands.literal("status").executes(ctx -> warStatus(ctx.getSource(), ownParty(ctx, TeamRank.MEMBER))));
    }

    /** {@code /penguteams team server endwar <party>}: operators end a party's war at once. */
    private static int endWar(CommandSourceStack source, Team team) {
        if (!(team instanceof PartyTeam party) || PartyWars.enemyOf(party) == null) {
            source.sendFailure(Component.translatable("penguteams.teams.war.status_none"));
            return 0;
        }
        PartyWars.end(party, PartyWars.enemyOf(party), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int war(CommandContext<CommandSourceStack> ctx, String action, int minutes) throws CommandSyntaxException {
        PartyTeam own = ownParty(ctx, TeamRank.MEMBER);
        PartyTeam other = (PartyTeam) teamArg(ctx, Team::isPartyTeam);
        UUID actor = ctx.getSource().getPlayerOrException().getUUID();
        PartyTeam.AllianceResult r = switch (action) {
            case "declare" -> PartyWars.declare(actor, own, other, minutes);
            case "accept" -> PartyWars.accept(actor, own, other);
            default -> PartyWars.decline(actor, own, other);
        };
        if (r.success()) {
            ctx.getSource().sendSuccess(r::message, false);
            return Command.SINGLE_SUCCESS;
        }
        ctx.getSource().sendFailure(r.message());
        return 0;
    }

    private static int warStatus(CommandSourceStack source, PartyTeam party) {
        TeamManager mgr = TeamsAPI.api().getManager();
        PartyTeam enemy = PartyWars.enemyOf(party);
        if (enemy != null) {
            source.sendSuccess(() -> Component.translatable("penguteams.teams.war.status_active", enemy.getColoredName(),
                    PartyWars.formatLeft(party.getWarEnd() - System.currentTimeMillis())).withStyle(ChatFormatting.RED), false);
        } else {
            source.sendSuccess(() -> Component.translatable("penguteams.teams.war.status_none").withStyle(ChatFormatting.GRAY), false);
        }
        PartyWars.declarationsAgainst(party).forEach((from, d) -> mgr.getTeamByID(from).ifPresent(t ->
                source.sendSuccess(() -> Component.translatable("penguteams.teams.war.status_incoming", t.getColoredName(), String.valueOf(d.minutes())).withStyle(ChatFormatting.GOLD), false)));
        PartyWars.declarationsBy(party).forEach((to, d) -> mgr.getTeamByID(to).ifPresent(t ->
                source.sendSuccess(() -> Component.translatable("penguteams.teams.war.status_outgoing", t.getColoredName(), String.valueOf(d.minutes())).withStyle(ChatFormatting.GRAY), false)));
        return Command.SINGLE_SUCCESS;
    }

    // ---------------------------------------------------------------- executors

    private static int alliance(CommandContext<CommandSourceStack> ctx, String action) throws CommandSyntaxException {
        PartyTeam own = ownParty(ctx, TeamRank.MEMBER);
        PartyTeam other = (PartyTeam) teamArg(ctx, Team::isPartyTeam);
        UUID actor = ctx.getSource().getPlayerOrException().getUUID();
        PartyTeam.AllianceResult r = switch (action) {
            case "request" -> own.requestAlliance(actor, other);
            case "accept" -> own.acceptAlliance(actor, other);
            case "decline" -> own.declineAlliance(actor, other);
            default -> own.endAlliance(actor, other);
        };
        if (r.success()) {
            ctx.getSource().sendSuccess(r::message, false);
            return Command.SINGLE_SUCCESS;
        }
        ctx.getSource().sendFailure(r.message());
        return 0;
    }

    private static int listAlliances(CommandSourceStack source, PartyTeam party) {
        TeamManager mgr = TeamsAPI.api().getManager();
        source.sendSuccess(() -> Component.translatable("penguteams.teams.alliance.list_header", party.getColoredName()), false);
        if (party.getAlliedTeams().isEmpty()) {
            source.sendSuccess(() -> Component.translatable("penguteams.teams.alliance.list_none").withStyle(ChatFormatting.GRAY), false);
        }
        for (UUID id : party.getAlliedTeams()) {
            mgr.getTeamByID(id).ifPresent(t -> source.sendSuccess(() -> Component.literal(" • ").append(t.getColoredName()), false));
        }
        for (UUID id : party.getAllianceRequests()) {
            mgr.getTeamByID(id).ifPresent(t -> source.sendSuccess(() -> Component.translatable("penguteams.teams.alliance.list_pending_out", t.getColoredName()).withStyle(ChatFormatting.GRAY), false));
        }
        for (Team t : mgr.getTeams()) {
            if (t instanceof PartyTeam p && p.getAllianceRequests().contains(party.getId())) {
                source.sendSuccess(() -> Component.translatable("penguteams.teams.alliance.list_pending_in", t.getColoredName()).withStyle(ChatFormatting.YELLOW), false);
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    /** {@code /allychat <message>}: to everyone online in your party and its allied parties. */
    public static void registerAllyChat(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(dev.penguteams.core.integration.permissions.CommandPerms.apply(Commands.literal("allychat")
                .requires(s -> hasParty(s, TeamRank.MEMBER))
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> allyChat(ctx.getSource(), string(ctx, "message")))), "team.allychat"));
        // /war uses the same permission nodes as /penguteams team party war
        dispatcher.register(dev.penguteams.core.integration.permissions.CommandPerms.apply(warNode(), "team.party.war"));
    }

    private static int allyChat(CommandSourceStack source, String message) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TeamManager mgr = TeamsAPI.api().getManager();
        if (!(mgr.getTeamForPlayer(player).orElse(null) instanceof PartyTeam party)) {
            throw TeamArgument.NOT_IN_PARTY.create();
        }
        if (party.getAlliedTeams().isEmpty()) {
            source.sendFailure(Component.translatable("penguteams.teams.alliance.no_allies"));
            return 0;
        }
        party.sendAllyChat(player.getUUID(), player.getGameProfile().getName(), message);
        return Command.SINGLE_SUCCESS;
    }

    private static int tryCreateParty(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PartyCreationValidator.CreationResult res = TeamsAPI.api().validatePartyCreation(player);
        if (!res.isSuccess()) {
            throw TeamArgument.API_OVERRIDE.create(res.reason().copy().withStyle(ChatFormatting.GOLD));
        }
        TeamsAPIImpl.INSTANCE.getManager().createParty(player, name);
        return Command.SINGLE_SUCCESS;
    }

    private static int info(CommandSourceStack source, Team team) {
        for (Component line : team.getTeamInfo()) {
            source.sendSuccess(() -> line, false);
        }
        NeoForge.EVENT_BUS.post(new TeamInfoEvent(team, source));
        return Command.SINGLE_SUCCESS;
    }

    private static int list(CommandSourceStack source, Predicate<Team> filter) {
        List<Team> teams = TeamsAPI.api().getManager().getTeams().stream()
                .filter(filter)
                .sorted(Comparator.comparing(Team::getShortName))
                .toList();
        MutableComponent text;
        if (teams.isEmpty()) {
            text = Component.literal("<none>");
        } else {
            text = Component.empty();
            for (int i = 0; i < teams.size(); i++) {
                if (i > 0) {
                    text.append(", ");
                }
                text.append(teams.get(i).getName());
            }
        }
        source.sendSuccess(() -> Component.translatable("penguteams.teams.list", text), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int toggleChatRedirect(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        TeamManager mgr = TeamsAPI.api().getManager();
        mgr.setChatRedirected(player, !mgr.isChatRedirected(player));
        String key = "penguteams.teams.message.chat_redirected." + (mgr.isChatRedirected(player) ? "on" : "off");
        ctx.getSource().sendSuccess(() -> Component.translatable(key).withStyle(ChatFormatting.ITALIC, ChatFormatting.GOLD), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int forceAdd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        PartyTeam party = partyTeamArg(ctx, TeamRank.NONE);
        int res = 0;
        for (GameProfile profile : profiles(ctx, "players")) {
            res += party.join(ctx.getSource().getServer().getPlayerList().getPlayer(profile.getId()), profile);
        }
        return res;
    }

    private static int updateTeamStage(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String stage, boolean add) throws CommandSyntaxException {
        Team team = TeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(player.getDisplayName()));
        if (add) {
            if (TeamStagesHelper.addTeamStage(team, stage)) {
                ctx.getSource().sendSuccess(() -> Component.translatable("penguteams.teams.message.added_stage", stage), false);
            }
        } else if (TeamStagesHelper.removeTeamStage(team, stage)) {
            ctx.getSource().sendSuccess(() -> Component.translatable("penguteams.teams.message.removed_stage", stage), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int listTeamStages(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws CommandSyntaxException {
        Team team = TeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(() -> TeamArgument.TEAM_NOT_FOUND.create(player.getDisplayName()));
        Collection<String> stages = TeamStagesHelper.getStages(team);
        if (stages.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("penguteams.teams.message.no_team_stages").withStyle(ChatFormatting.GOLD), false);
        } else {
            ctx.getSource().sendSuccess(() -> Component.translatable("penguteams.teams.message.team_stages_header", stages.size()).withStyle(ChatFormatting.YELLOW), false);
            for (String stage : stages) {
                ctx.getSource().sendSuccess(() -> Component.literal("• ").append(stage), false);
            }
        }
        return Command.SINGLE_SUCCESS;
    }
}
