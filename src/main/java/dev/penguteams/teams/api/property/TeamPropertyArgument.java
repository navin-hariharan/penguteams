package dev.penguteams.teams.api.property;

import com.google.gson.JsonObject;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.penguteams.teams.api.event.TeamCollectPropertiesEvent;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Brigadier argument parsing a team property id (any property collected via TeamCollectPropertiesEvent). */
public final class TeamPropertyArgument implements ArgumentType<TeamProperty<?>> {
    private static final SimpleCommandExceptionType PROPERTY_NOT_FOUND = new SimpleCommandExceptionType(Component.translatable("penguteams.teams.property_not_found"));

    private TeamPropertyArgument() {
    }

    public static TeamPropertyArgument create() {
        return new TeamPropertyArgument();
    }

    public static TeamProperty<?> get(CommandContext<CommandSourceStack> context, String name) {
        return context.getArgument(name, TeamProperty.class);
    }

    /** All properties currently registered through the collect event, in order. */
    public static Map<ResourceLocation, TeamProperty<?>> collectAll() {
        Map<ResourceLocation, TeamProperty<?>> map = new LinkedHashMap<>();
        TeamCollectPropertiesEvent.post(p -> map.put(p.getId(), p));
        return map;
    }

    @Override
    public TeamProperty<?> parse(StringReader reader) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocation.read(reader);
        TeamProperty<?> prop = collectAll().get(id);
        if (prop == null) {
            throw PROPERTY_NOT_FOUND.createWithContext(reader);
        }
        return prop;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        try {
            return SharedSuggestionProvider.suggest(collectAll().keySet().stream().map(ResourceLocation::toString), builder);
        } catch (RuntimeException ex) {
            return Suggestions.empty();
        }
    }

    public static final class Info implements ArgumentTypeInfo<TeamPropertyArgument, Info.Template> {
        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
        }

        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            return new Template();
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
        }

        @Override
        public Template unpack(TeamPropertyArgument argument) {
            return new Template();
        }

        public final class Template implements ArgumentTypeInfo.Template<TeamPropertyArgument> {
            @Override
            public TeamPropertyArgument instantiate(CommandBuildContext context) {
                return TeamPropertyArgument.create();
            }

            @Override
            public ArgumentTypeInfo<TeamPropertyArgument, ?> type() {
                return Info.this;
            }
        }
    }
}
