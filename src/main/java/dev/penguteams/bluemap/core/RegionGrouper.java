package dev.penguteams.bluemap.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Splits a team's claims in one dimension into 4-connected regions and gives every region a number that stays
 * the same while the region exists: a changed region keeps the number of the previous region it overlaps most,
 * so growing or shrinking a claim area updates the existing marker instead of replacing it.
 *
 * <p>One instance per (team, dimension). Not thread-safe.</p>
 */
public final class RegionGrouper {
    private static final int[][] NEIGHBOURS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Map<Integer, Set<Long>> previous = new HashMap<>();

    /** 4-connected components, largest first (ties: smallest packed cell first, for a stable order). */
    public static List<Set<Long>> components(Collection<Long> cells) {
        Set<Long> todo = new HashSet<>(cells);
        List<Set<Long>> out = new ArrayList<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        while (!todo.isEmpty()) {
            Long seed = todo.iterator().next();
            todo.remove(seed);
            Set<Long> comp = new LinkedHashSet<>();
            comp.add(seed);
            queue.add(seed);
            while (!queue.isEmpty()) {
                long c = queue.poll();
                for (int[] n : NEIGHBOURS) {
                    long nb = Cells.pack(Cells.x(c) + n[0], Cells.z(c) + n[1]);
                    if (todo.remove(nb)) {
                        comp.add(nb);
                        queue.add(nb);
                    }
                }
            }
            out.add(comp);
        }
        out.sort(Comparator.comparingInt((Set<Long> s) -> -s.size()).thenComparingLong(RegionGrouper::minCell));
        return out;
    }

    private static long minCell(Set<Long> s) {
        long m = Long.MAX_VALUE;
        for (long c : s) {
            m = Math.min(m, c);
        }
        return m;
    }

    /** Groups the cells and returns region number → cells. Remembers the result for the next call. */
    public Map<Integer, Set<Long>> group(Collection<Long> cells) {
        List<Set<Long>> comps = components(cells);
        Map<Integer, Set<Long>> result = new HashMap<>();
        Set<Integer> taken = new HashSet<>();
        List<Set<Long>> unmatched = new ArrayList<>();

        // 1. unchanged regions keep their number
        Map<Set<Long>, Integer> exact = new HashMap<>();
        previous.forEach((n, s) -> exact.put(s, n));
        for (Set<Long> comp : comps) {
            Integer n = exact.get(comp);
            if (n != null && taken.add(n)) {
                result.put(n, comp);
            } else {
                unmatched.add(comp);
            }
        }
        // 2. changed regions take the free previous number they overlap most (bigger regions choose first)
        List<Set<Long>> stillUnmatched = new ArrayList<>();
        for (Set<Long> comp : unmatched) {
            int bestNumber = -1;
            int bestOverlap = 0;
            for (Map.Entry<Integer, Set<Long>> e : previous.entrySet()) {
                if (taken.contains(e.getKey())) {
                    continue;
                }
                int overlap = 0;
                Set<Long> small = comp.size() < e.getValue().size() ? comp : e.getValue();
                Set<Long> big = small == comp ? e.getValue() : comp;
                for (long c : small) {
                    if (big.contains(c)) {
                        overlap++;
                    }
                }
                if (overlap > bestOverlap || (overlap == bestOverlap && overlap > 0 && e.getKey() < bestNumber)) {
                    bestOverlap = overlap;
                    bestNumber = e.getKey();
                }
            }
            if (bestNumber > 0) {
                taken.add(bestNumber);
                result.put(bestNumber, comp);
            } else {
                stillUnmatched.add(comp);
            }
        }
        // 3. new regions get the lowest free number
        int next = 1;
        for (Set<Long> comp : stillUnmatched) {
            while (taken.contains(next)) {
                next++;
            }
            taken.add(next);
            result.put(next, comp);
        }
        previous.clear();
        previous.putAll(result);
        return result;
    }

    public void clear() {
        previous.clear();
    }
}
