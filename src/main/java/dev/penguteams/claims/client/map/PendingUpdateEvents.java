package dev.penguteams.claims.client.map;

import dev.penguteams.claims.api.client.event.ClaimsUpdatedFromServerEvent;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Collects claim updates and posts one {@link ClaimsUpdatedFromServerEvent} per (owner, dates) group. */
final class PendingUpdateEvents {
    private record Group(@Nullable Team team, @Nullable Date claimed, @Nullable Date forceLoaded, @Nullable Date expiry) {
    }

    private final Map<Group, Set<ChunkDimPos>> pending = new LinkedHashMap<>();

    void add(@Nullable Team team, ChunkDimPos pos, ChunkSyncInfo.DateInfo dates) {
        pending.computeIfAbsent(new Group(team, dates.claimed(), dates.forceLoaded(), dates.expiry()), g -> new HashSet<>()).add(pos);
    }

    void fire() {
        if (pending.isEmpty()) {
            return;
        }
        Map<Group, Set<ChunkDimPos>> copy = new LinkedHashMap<>(pending);
        pending.clear();
        copy.forEach((g, chunks) -> NeoForge.EVENT_BUS.post(new ClaimsUpdatedFromServerEvent(chunks, g.team(), g.claimed(), g.forceLoaded(), g.expiry())));
    }
}
