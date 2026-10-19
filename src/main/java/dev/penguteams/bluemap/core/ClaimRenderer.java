package dev.penguteams.bluemap.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Turns claim snapshots into marker changes: regions are diffed against what was placed last time, so only new,
 * changed and removed regions touch the map. A region whose holes changed (or whose team colour changed) is
 * rebuilt; any other change is applied in place. Chunks claimed by two teams (stale data) go to the team that
 * changed most recently.
 *
 * <p>Confined to one thread (the BlueMap module's worker).</p>
 */
public final class ClaimRenderer {
    private final MarkerSink sink;
    private final Map<String, Map<UUID, TeamState>> dimensions = new HashMap<>();
    private int lastAdded;
    private int lastUpdated;
    private int lastRebuilt;
    private int lastRemoved;

    public ClaimRenderer(MarkerSink sink) {
        this.sink = sink;
    }

    private static final class TeamState {
        final RegionGrouper grouper = new RegionGrouper();
        final Map<String, String> holeSignatures = new HashMap<>();
        final Map<String, Integer> contentHashes = new HashMap<>();
        int color = -1;
    }

    /** Statistics of the last {@link #render} call: added, updated, rebuilt, removed. */
    public int[] lastStats() {
        return new int[]{lastAdded, lastUpdated, lastRebuilt, lastRemoved};
    }

    /** Number of markers placed per dimension. */
    public Map<String, Integer> markerCounts() {
        Map<String, Integer> out = new HashMap<>();
        dimensions.forEach((dim, teams) -> out.put(dim, teams.values().stream().mapToInt(t -> t.holeSignatures.size()).sum()));
        return out;
    }

    /**
     * Brings the markers of one dimension in line with the snapshot (every team with claims there).
     *
     * @return false when the map isn't available; nothing was changed and the next call retries everything
     */
    public boolean render(String dimensionId, List<TeamSnapshot> teams) {
        lastAdded = lastUpdated = lastRebuilt = lastRemoved = 0;
        if (!sink.isAvailable(dimensionId)) {
            return false;
        }
        Map<UUID, TeamState> states = dimensions.computeIfAbsent(dimensionId, k -> new HashMap<>());
        List<TeamSnapshot> resolved = resolveOverlaps(teams);
        Set<UUID> present = new HashSet<>();
        for (TeamSnapshot team : resolved) {
            present.add(team.teamId());
            renderTeam(dimensionId, team, states.computeIfAbsent(team.teamId(), k -> new TeamState()));
        }
        for (UUID gone : new ArrayList<>(states.keySet())) {
            if (!present.contains(gone)) {
                TeamState st = states.remove(gone);
                if (!st.holeSignatures.isEmpty()) {
                    sink.remove(dimensionId, st.holeSignatures.keySet());
                    lastRemoved += st.holeSignatures.size();
                }
            }
        }
        if (states.isEmpty()) {
            dimensions.remove(dimensionId);
        }
        return true;
    }

    /** Most recently touched team first; a chunk already taken by an earlier team is dropped from later ones. */
    static List<TeamSnapshot> resolveOverlaps(List<TeamSnapshot> teams) {
        List<TeamSnapshot> sorted = new ArrayList<>(teams);
        sorted.sort(Comparator.comparingLong(TeamSnapshot::touched).reversed().thenComparing(t -> t.teamId().toString()));
        Set<Long> taken = new HashSet<>();
        List<TeamSnapshot> out = new ArrayList<>();
        for (TeamSnapshot t : sorted) {
            Set<Long> own = new LinkedHashSet<>();
            for (long c : t.cells()) {
                if (taken.add(c)) {
                    own.add(c);
                }
            }
            if (!own.isEmpty()) {
                out.add(own.size() == t.cells().size() ? t : t.withCells(own));
            }
        }
        return out;
    }

    private void renderTeam(String dim, TeamSnapshot team, TeamState st) {
        Map<Integer, Set<Long>> groups = st.grouper.group(team.cells());
        Map<String, Region> regions = new HashMap<>();
        groups.forEach((n, cells) -> {
            Region r = new Region(team, dim, n, cells);
            regions.put(r.markerId(), r);
        });
        boolean colorChanged = st.color != -1 && st.color != (team.color() & 0xFFFFFF);
        st.color = team.color() & 0xFFFFFF;

        Set<String> toRemove = new HashSet<>(st.holeSignatures.keySet());
        toRemove.removeAll(regions.keySet());
        if (!toRemove.isEmpty()) {
            sink.remove(dim, toRemove);
            lastRemoved += toRemove.size();
            toRemove.forEach(id -> {
                st.holeSignatures.remove(id);
                st.contentHashes.remove(id);
            });
        }
        for (Region r : regions.values()) {
            String id = r.markerId();
            String sig = r.outline().holeSignature();
            int hash = r.contentHash();
            String oldSig = st.holeSignatures.get(id);
            if (oldSig == null) {
                sink.create(dim, r);
                lastAdded++;
            } else if (colorChanged || !Objects.equals(oldSig, sig)) {
                sink.remove(dim, List.of(id));
                sink.create(dim, r);
                lastRebuilt++;
            } else if (!Objects.equals(st.contentHashes.get(id), hash)) {
                sink.update(dim, r);
                lastUpdated++;
            }
            st.holeSignatures.put(id, sig);
            st.contentHashes.put(id, hash);
        }
    }

    /** Forgets what was placed (after the map mod reloaded, its marker sets are new and empty). */
    public void forget() {
        dimensions.clear();
    }

    /** Removes every marker and forgets the state. */
    public void clearMap(Iterable<String> dimensionIds) {
        for (String dim : dimensionIds) {
            if (sink.isAvailable(dim)) {
                sink.removeAll(dim);
            }
        }
        dimensions.clear();
    }
}
