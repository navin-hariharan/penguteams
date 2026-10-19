package dev.penguteams.claims;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.ClaimResult;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Objects;

/** Implementation behind {@link ClaimsAPI#api()}. */
public enum ClaimsAPIImpl implements ClaimsAPI.API {
    INSTANCE;

    @Override
    public boolean isManagerLoaded() {
        return ClaimedChunkManagerImpl.getInstance() != null;
    }

    @Override
    public ClaimedChunkManagerImpl getManager() {
        return Objects.requireNonNull(ClaimedChunkManagerImpl.getInstance(), "claim manager not loaded");
    }

    @Override
    public ClaimResult claimAsPlayer(ServerPlayer player, ResourceKey<Level> dimension, ChunkPos pos, boolean checkOnly) {
        ChunkTeamDataImpl data = getManager().getOrCreateData(player);
        if (data == null) {
            return ClaimResult.customProblem("penguteams.claims.claim_result.other");
        }
        return data.claim(player.createCommandSourceStack(), new ChunkDimPos(dimension, pos), checkOnly);
    }

    @Override
    public boolean isChunkForceLoaded(ChunkDimPos chunkPos) {
        return isManagerLoaded() && getManager().isChunkForceLoaded(chunkPos);
    }
}
