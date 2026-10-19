package dev.penguteams.claims.api.client.event;

import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Date;
import java.util.Optional;
import java.util.Set;

/**
 * Client: posted on {@code NeoForge.EVENT_BUS} after the client map applied claim / force-load updates from the
 * server. One event groups all chunks sharing owner and dates. May arrive a few ticks after the server change.
 */
public class ClaimsUpdatedFromServerEvent extends Event {
    private final Set<ChunkDimPos> chunks;
    @Nullable
    private final Team team;
    @Nullable
    private final Date claimed;
    @Nullable
    private final Date forceLoaded;
    @Nullable
    private final Date expiry;

    public ClaimsUpdatedFromServerEvent(Set<ChunkDimPos> chunks, @Nullable Team team, @Nullable Date claimed, @Nullable Date forceLoaded, @Nullable Date expiry) {
        this.chunks = chunks;
        this.team = team;
        this.claimed = claimed;
        this.forceLoaded = forceLoaded;
        this.expiry = expiry;
    }

    /** Owning team; empty when the chunks are (now) unclaimed or hidden. */
    public Optional<Team> getTeam() {
        return Optional.ofNullable(team);
    }

    public Collection<ChunkDimPos> getChunks() {
        return chunks;
    }

    public Optional<Date> getClaimTime() {
        return Optional.ofNullable(claimed);
    }

    public Optional<Date> getForceloadedTime() {
        return Optional.ofNullable(forceLoaded);
    }

    public Optional<Date> getForceLoadExpiryTime() {
        return Optional.ofNullable(expiry);
    }

    public boolean isClaimed() {
        return team != null;
    }
}
