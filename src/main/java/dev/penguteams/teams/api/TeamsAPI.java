package dev.penguteams.teams.api;

import dev.penguteams.teams.api.client.ClientTeamManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

import java.util.UUID;

/**
 * Entry point of the teams API.
 * <p>
 * Server: {@code TeamsAPI.api().getManager()} while a server is running ({@link API#isManagerLoaded()}).
 * Client: {@code TeamsAPI.api().getClientManager()} once the first team sync arrived
 * ({@link API#isClientManagerLoaded()}).
 */
public final class TeamsAPI {
    /** Namespace used for property ids, translation keys and data paths. */
    public static final String MOD_ID = "penguteams";
    public static final String MOD_NAME = "Pengu's Teams";

    private static API instance;

    private TeamsAPI() {
    }

    public static API api() {
        return instance;
    }

    /** {@code penguteams:<path>} */
    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @ApiStatus.Internal
    public static void _init(API api) {
        if (instance != null) {
            throw new IllegalStateException("TeamsAPI already initialised");
        }
        instance = api;
    }

    public interface API {
        boolean isManagerLoaded();

        /** Server team manager; throws if no server is running. */
        TeamManager getManager();

        boolean isClientManagerLoaded();

        /** Client team manager; throws if no sync has been received yet. */
        ClientTeamManager getClientManager();

        void addPartyCreationValidator(PartyCreationValidator validator);

        /** Runs all registered validators; the first non-PASS result wins, otherwise SUCCESS. */
        PartyCreationValidator.CreationResult validatePartyCreation(ServerPlayer player);

        TeamMessage createMessage(UUID sender, Component text);
    }
}
