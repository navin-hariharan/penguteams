package dev.penguteams.bluemap.core;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the renderer needs about one team in one dimension, copied on the server thread so rendering can
 * run elsewhere. {@code cells} and {@code forceLoaded} hold {@link Cells#pack packed} chunk coordinates.
 */
public record TeamSnapshot(UUID teamId, String name, int color, List<Member> members, Set<Long> cells,
                           Set<Long> forceLoaded, long touched, java.util.Map<Long, String> claimNames,
                           java.util.Map<Long, Integer> claimColors) {
    /** Without claim names (tests, older callers). */
    public TeamSnapshot(UUID teamId, String name, int color, List<Member> members, Set<Long> cells, Set<Long> forceLoaded, long touched) {
        this(teamId, name, color, members, cells, forceLoaded, touched, java.util.Map.of(), java.util.Map.of());
    }

    /** Without per-claim colours. */
    public TeamSnapshot(UUID teamId, String name, int color, List<Member> members, Set<Long> cells, Set<Long> forceLoaded, long touched,
                        java.util.Map<Long, String> claimNames) {
        this(teamId, name, color, members, cells, forceLoaded, touched, claimNames, java.util.Map.of());
    }

    public record Member(UUID id, String name, boolean online) {
    }

    public TeamSnapshot withCells(Set<Long> newCells) {
        return new TeamSnapshot(teamId, name, color, members, newCells, forceLoaded, touched, claimNames, claimColors);
    }
}
