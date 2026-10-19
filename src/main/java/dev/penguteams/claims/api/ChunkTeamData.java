package dev.penguteams.claims.api;

import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.property.PrivacyProperty;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Per-team chunk data: claims, force-loads, limits and the permission checks used by protection.
 * Persisted in {@code <world>/penguteams/claims/<team uuid>.snbt}.
 */
public interface ChunkTeamData {
    ClaimedChunkManager getManager();

    TeamManager getTeamManager();

    Team getTeam();

    Collection<? extends ClaimedChunk> getClaimedChunks();

    Collection<? extends ClaimedChunk> getForceLoadedChunks();

    ClaimResult claim(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly);

    /** @param adminOverride if true, a level-2 source may unclaim chunks of other teams */
    ClaimResult unclaim(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride);

    default ClaimResult unclaim(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly) {
        return unclaim(source, pos, checkOnly, true);
    }

    ClaimResult forceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride);

    default ClaimResult forceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly) {
        return forceLoad(source, pos, checkOnly, true);
    }

    ClaimResult unForceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly, boolean adminOverride);

    default ClaimResult unForceLoad(CommandSourceStack source, ChunkDimPos pos, boolean checkOnly) {
        return unForceLoad(source, pos, checkOnly, true);
    }

    boolean isTeamMember(UUID playerId);

    /** Ally check, honouring the server {@code ally_mode} setting. Members always count as allies. */
    boolean isAlly(UUID playerId);

    /** Checks the player against one of this team's privacy-mode properties (handles fake players). */
    boolean canPlayerUse(ServerPlayer player, PrivacyProperty property);

    /** The player's trust in this team's claims, or null if not trusted. A constant-time map lookup. */
    @Nullable
    TrustLevel getTrustLevel(UUID playerId);

    /** Trust of a real player; fake players never inherit trust (their own team settings apply). */
    @Nullable
    default TrustLevel getPlayerTrust(ServerPlayer player) {
        return player instanceof FakePlayer ? null : getTrustLevel(player.getUUID());
    }

    /** True if the (real) player has at least the given trust in this team's claims. */
    default boolean hasTrust(ServerPlayer player, TrustLevel required) {
        TrustLevel level = getPlayerTrust(player);
        return level != null && level.isAtLeast(required);
    }

    /** Read-only view of the trust list: player id -> entry. */
    Map<UUID, TrustedPlayer> getTrustedPlayers();

    /** Adds or replaces a trust entry ({@code level == null} removes it) and marks the data for saving. Returns the previous entry. */
    @Nullable
    TrustedPlayer setTrust(UUID playerId, String playerName, @Nullable TrustLevel level);

    int getExtraClaimChunks();

    void setExtraClaimChunks(int extraClaimChunks);

    /** True if claim visibility is not public (non-allies receive anonymised claim data). */
    boolean shouldHideClaims();

    int getMaxClaimChunks();

    boolean canDoOfflineForceLoading();

    int getExtraForceLoadChunks();

    void setExtraForceLoadChunks(int extraForceLoadChunks);

    int getMaxForceLoadChunks();

    boolean canExplosionsDamageTerrain();

    boolean allowMobGriefing();

    boolean allowPVP();

    long getLastLoginTime();

    /** Re-checks whether the (online) player may keep this team's chunks loaded while offline. */
    void checkMemberForceLoading(UUID playerId);
}
