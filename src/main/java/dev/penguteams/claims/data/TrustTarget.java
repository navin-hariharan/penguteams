package dev.penguteams.claims.data;

import dev.penguteams.claims.api.TrustLevel;
import dev.penguteams.claims.api.TrustedPlayer;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Something that holds a trust list: all claims of a team ({@link ChunkTeamDataImpl}) or one named claim
 * ({@link ClaimRegion}). Trust commands and the web panel work on either through this interface.
 */
public interface TrustTarget {
    /** The team that owns the claims. */
    ChunkTeamDataImpl ownerData();

    @Nullable
    TrustLevel getTrustLevel(UUID playerId);

    Map<UUID, TrustedPlayer> getTrustedPlayers();

    @Nullable
    TrustedPlayer setTrust(UUID playerId, String playerName, @Nullable TrustLevel level);

    int removeTrust(Predicate<TrustedPlayer> filter);

    /** "the claims of Team" or "claim Base of Team", for messages. */
    Component describe();

    default boolean isRegion() {
        return this instanceof ClaimRegion;
    }
}
