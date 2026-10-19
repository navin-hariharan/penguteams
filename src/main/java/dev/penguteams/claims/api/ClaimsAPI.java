package dev.penguteams.claims.api;

import dev.penguteams.claims.api.client.ClaimsClientAPI;
import dev.penguteams.core.math.ChunkDimPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

/**
 * Static entry point to the chunk-claiming API.
 * <p>
 * Server side: {@link #api()} gives access to the {@link ClaimedChunkManager} while a server is running
 * (check {@link API#isManagerLoaded()} first). Client side: {@link #clientApi()} is available once the
 * client half of the module has initialised.
 */
public final class ClaimsAPI {
    /** Namespace used for team properties, tags, translation keys and data folders. */
    public static final String MOD_ID = "penguteams";
    public static final String MOD_NAME = "Pengu's Teams Claims";

    private static API instance;
    private static ClaimsClientAPI clientInstance;

    private ClaimsAPI() {
    }

    public static API api() {
        return Objects.requireNonNull(instance, "chunks API not initialised yet");
    }

    public static ClaimsClientAPI clientApi() {
        return Objects.requireNonNull(clientInstance, "chunks client API not initialised yet");
    }

    /** {@code penguteams:<path>} */
    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @ApiStatus.Internal
    public static void _init(API api) {
        if (instance != null) {
            throw new IllegalStateException("chunks API already initialised");
        }
        instance = api;
    }

    @ApiStatus.Internal
    public static void _initClient(ClaimsClientAPI api) {
        if (clientInstance != null) {
            throw new IllegalStateException("chunks client API already initialised");
        }
        clientInstance = api;
    }

    public interface API {
        /** True while a server is running and the claim data has been set up. */
        boolean isManagerLoaded();

        /** The claim manager; throws if {@link #isManagerLoaded()} is false. */
        ClaimedChunkManager getManager();

        /** Claims (or with {@code checkOnly} just tests claiming) a chunk on behalf of the player's current team. */
        ClaimResult claimAsPlayer(ServerPlayer player, ResourceKey<Level> dimension, ChunkPos pos, boolean checkOnly);

        /** True if the chunk is claimed, force-loaded and its team is currently allowed to keep it loaded. */
        boolean isChunkForceLoaded(ChunkDimPos chunkPos);
    }
}
