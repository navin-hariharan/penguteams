package dev.penguteams.teams.data;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Team argument: a player selector ({@code @p}, {@code @s}...) resolving to that player's team, a team
 * short name ({@code Name#1a2b3c4d}) or a player name. Optionally restricted (for suggestions) to a team type.
 */
public final class TeamArgument implements ArgumentType<TeamArgumentProvider> {
    public static final SimpleCommandExceptionType ALREADY_IN_PARTY = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.already_in_party"));
    public static final SimpleCommandExceptionType NOT_IN_PARTY = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.not_in_party"));
    public static final DynamicCommandExceptionType TEAM_NOT_FOUND = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.team_not_found", o));
    public static final DynamicCommandExceptionType CANT_EDIT = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.cant_edit", o));
    public static final Dynamic2CommandExceptionType NOT_MEMBER = new Dynamic2CommandExceptionType((a, b) -> Component.translatable("penguteams.teams.not_member", a, b));
    public static final Dynamic2CommandExceptionType NOT_OFFICER = new Dynamic2CommandExceptionType((a, b) -> Component.translatable("penguteams.teams.not_officer", a, b));
    public static final DynamicCommandExceptionType NOT_INVITED = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.not_invited", o));
    public static final SimpleCommandExceptionType OWNER_CANT_LEAVE = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.owner_cant_leave"));
    public static final SimpleCommandExceptionType CANT_KICK_OWNER = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.cant_kick_owner"));
    public static final DynamicCommandExceptionType API_OVERRIDE = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.party_api_only", o));
    public static final SimpleCommandExceptionType NAME_TOO_SHORT = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.name_too_short"));
    public static final SimpleCommandExceptionType NO_PERMISSION = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.server_permissions_prevent"));
    public static final DynamicCommandExceptionType TEAM_ALREADY_EXISTS = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.team_already_exists", o));
    public static final SimpleCommandExceptionType OUT_OF_LIVES = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.out_of_lives"));
    public static final DynamicCommandExceptionType PARTY_FULL = new DynamicCommandExceptionType(o -> Component.translatable("penguteams.teams.party_full", o));

    @Nullable
    private final TeamType type;

    private TeamArgument(@Nullable TeamType type) {
        this.type = type;
    }

    public static TeamArgument create() {
        return new TeamArgument(null);
    }

    public static TeamArgument create(@Nullable TeamType type) {
        return new TeamArgument(type);
    }

    public static Team get(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, TeamArgumentProvider.class).getTeam(context.getSource());
    }

    @Override
    public TeamArgumentProvider parse(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '@') {
            EntitySelector selector = new EntitySelectorParser(reader, true).parse();
            if (selector.includesEntities()) {
                throw EntityArgument.ERROR_ONLY_PLAYERS_ALLOWED.createWithContext(reader);
            }
            return source -> {
                ServerPlayer player = selector.findSinglePlayer(source);
                return TeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(() -> TEAM_NOT_FOUND.create(player.getUUID()));
            };
        }
        int start = reader.getCursor();
        while (reader.canRead() && reader.peek() != ' ') {
            reader.skip();
        }
        String text = reader.getString().substring(start, reader.getCursor());
        return source -> resolveByName(source, text);
    }

    private static Team resolveByName(CommandSourceStack source, String text) throws CommandSyntaxException {
        Optional<Team> byName = TeamsAPI.api().getManager().getTeamByName(text);
        if (byName.isPresent()) {
            return byName.get();
        }
        // "/penguteams team list" shows display names, so accept those too when exactly one team has it
        List<Team> byDisplayName = TeamsAPI.api().getManager().getTeams().stream()
                .filter(t -> t.getDisplayName().equalsIgnoreCase(text))
                .toList();
        if (byDisplayName.size() == 1) {
            return byDisplayName.getFirst();
        }
        try {
            Optional<Team> byId = TeamsAPI.api().getManager().getTeamByID(UUID.fromString(text));
            if (byId.isPresent()) {
                return byId.get();
            }
        } catch (IllegalArgumentException ignored) {
            // not a UUID
        }
        GameProfileCache cache = source.getServer().getProfileCache();
        Optional<GameProfile> profile = cache == null ? Optional.empty() : cache.get(text);
        if (profile.isPresent()) {
            Optional<Team> t = TeamsAPI.api().getManager().getTeamForPlayerID(profile.get().getId());
            if (t.isPresent()) {
                return t.get();
            }
        }
        throw TEAM_NOT_FOUND.create(text);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        if (!(context.getSource() instanceof SharedSuggestionProvider)) {
            return Suggestions.empty();
        }
        return SharedSuggestionProvider.suggest(knownTeams(context).stream()
                .filter(t -> type == null || type.matches(t))
                .map(Team::getShortName)
                .sorted(), builder);
    }

    private static Collection<Team> knownTeams(CommandContext<?> context) {
        TeamsAPI.API api = TeamsAPI.api();
        if (context.getSource() instanceof CommandSourceStack && api.isManagerLoaded()) {
            return api.getManager().getTeams();
        }
        if (api.isClientManagerLoaded()) {
            return api.getClientManager().getTeams();
        }
        return List.of();
    }

    public static final class Info implements ArgumentTypeInfo<TeamArgument, Info.Template> {
        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
            buf.writeBoolean(template.teamType != null);
            if (template.teamType != null) {
                buf.writeEnum(template.teamType);
            }
        }

        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            return new Template(buf.readBoolean() ? buf.readEnum(TeamType.class) : null);
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
            if (template.teamType != null) {
                json.addProperty("type", template.teamType.getSerializedName());
            }
        }

        @Override
        public Template unpack(TeamArgument argument) {
            return new Template(argument.type);
        }

        public final class Template implements ArgumentTypeInfo.Template<TeamArgument> {
            @Nullable
            private final TeamType teamType;

            Template(@Nullable TeamType teamType) {
                this.teamType = teamType;
            }

            @Override
            public TeamArgument instantiate(CommandBuildContext context) {
                return TeamArgument.create(teamType);
            }

            @Override
            public ArgumentTypeInfo<TeamArgument, ?> type() {
                return Info.this;
            }
        }
    }
}
