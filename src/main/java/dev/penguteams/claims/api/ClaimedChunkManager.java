package dev.penguteams.claims.api;

import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Server-side registry of all claimed chunks and team chunk data. */
public interface ClaimedChunkManager {
    ChunkTeamData getOrCreateData(Team team);

    /** Data of the player's effective team (party if in one); null if the player has no team yet. */
    @Nullable
    ChunkTeamData getOrCreateData(ServerPlayer player);

    /** Data of the player's personal team, regardless of party membership; null if unknown. */
    @Nullable
    ChunkTeamData getPersonalData(UUID id);

    @Nullable
    ClaimedChunk getChunk(ChunkDimPos pos);

    Collection<? extends ClaimedChunk> getAllClaimedChunks();

    /** Claimed chunks matching the predicate, grouped by owning team id. */
    Map<UUID, Collection<ClaimedChunk>> getClaimedChunksByTeam(Predicate<ClaimedChunk> predicate);

    boolean getBypassProtection(UUID player);

    void setBypassProtection(UUID player, boolean bypass);

    /**
     * The central protection check. Returns true if the actor (normally a player) must be stopped from doing
     * the action described by {@code protection} at {@code pos}. Also notifies the player.
     */
    boolean shouldPreventInteraction(@Nullable Entity actor, InteractionHand hand, BlockPos pos, Protection protection, @Nullable Entity targetEntity);

    /** dimension -> (packed chunk pos -> owning team id) for every chunk that is actually force-loaded. */
    Map<ResourceKey<Level>, Long2ObjectMap<UUID>> getForceLoadedChunks();

    Long2ObjectMap<UUID> getForceLoadedChunks(ResourceKey<Level> dimension);

    boolean isChunkForceLoaded(ChunkDimPos chunkDimPos);
}
