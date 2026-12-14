package dev.penguteams.claims.api;

import dev.penguteams.core.math.ChunkDimPos;
import net.minecraft.commands.CommandSourceStack;

/**
 * One claimed chunk. Also acts as the successful {@link ClaimResult} of a claim operation.
 * Times are wall-clock milliseconds ({@link System#currentTimeMillis()}).
 */
public interface ClaimedChunk extends ClaimResult {
    ChunkTeamData getTeamData();

    ChunkDimPos getPos();

    long getTimeClaimed();

    /** When force-loading started, or 0 if not force-loaded. */
    long getForceLoadedTime();

    boolean isForceLoaded();

    /** Removes the claim (dropping any force-load); when {@code sync} is true clients are told immediately. */
    void unclaim(CommandSourceStack source, boolean sync);

    /** Force-loaded and the owning team is currently allowed to keep chunks loaded (online / offline rules). */
    boolean isActuallyForceLoaded();

    /** Stops force-loading this chunk (no-op if not force-loaded). */
    void unload(CommandSourceStack source);

    /** Absolute expiry time of force-loading, or 0 for "never". */
    long getForceLoadExpiryTime();

    void setForceLoadExpiryTime(long forceLoadExpiryTime);

    boolean hasForceLoadExpired(long now);

    /**
     * The player's trust in this chunk: the best of the team-wide trust and the trust of the named claim the chunk
     * belongs to (including the claim's public trust). Null if none; fake players only get public trust.
     */
    @org.jetbrains.annotations.Nullable
    default TrustLevel getPlayerTrust(net.minecraft.server.level.ServerPlayer player) {
        return getTeamData().getPlayerTrust(player);
    }

    default boolean hasTrust(net.minecraft.server.level.ServerPlayer player, TrustLevel required) {
        TrustLevel level = getPlayerTrust(player);
        return level != null && level.isAtLeast(required);
    }

    /** Explosions breaking blocks here: the claim's setting if it has one, else the team's. */
    default boolean allowExplosions() {
        return getTeamData().canExplosionsDamageTerrain();
    }

    /** Mob griefing here: the claim's setting if it has one, else the team's. */
    default boolean allowMobGriefing() {
        return getTeamData().allowMobGriefing();
    }
}
