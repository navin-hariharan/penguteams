package dev.penguteams.bluemap.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Turns a set of chunk cells into polygons in block coordinates: one outer ring per 4-connected group plus the
 * rings of the holes inside it.
 *
 * <p>Every cell side that borders an empty cell becomes a directed unit edge, oriented so that the filled cell lies
 * on the left. The edges are then chained into closed rings. Where two filled cells only touch at a corner, a
 * vertex has two outgoing edges; the tracer then takes the sharpest left turn so that each ring keeps hugging its
 * own cells and never crosses itself. Finally collinear vertices are dropped.</p>
 *
 * <p>Orientation: x grows east, z grows south. Measured with the shoelace formula in (x, z), outer rings have a
 * negative signed area and holes a positive one.</p>
 */
public final class OutlineTracer {
    /** Directions in order: east, south, west, north (each step is a right turn on screen). */
    private static final int[] DX = {1, 0, -1, 0};
    private static final int[] DZ = {0, 1, 0, -1};

    private OutlineTracer() {
    }

    /** Outline of one connected region: the outer ring and the hole rings, each as x0,z0,x1,z1,... in blocks. */
    public record Outline(int[] outer, List<int[]> holes) {
        /** Order-independent fingerprint of the holes: a change means the marker has to be rebuilt. */
        public String holeSignature() {
            List<String> points = new ArrayList<>();
            for (int[] hole : holes) {
                for (int i = 0; i < hole.length; i += 2) {
                    points.add(hole[i] + "," + hole[i + 1]);
                }
            }
            points.sort(null);
            StringJoiner j = new StringJoiner(";");
            points.forEach(j::add);
            return j.toString();
        }
    }

    /**
     * Traces the outline of a 4-connected set of cells (scaled by {@code cellSize} blocks). Rings are returned
     * as a single outline; if the cells are not connected the largest ring is used as the outer one and the
     * other outer rings are dropped, so callers should group cells first.
     */
    public static Outline trace(Set<Long> cells, int cellSize) {
        if (cells.isEmpty()) {
            return new Outline(new int[0], List.of());
        }
        // edges keyed by start vertex; a vertex has at most two outgoing boundary edges
        Map<Long, int[]> outgoing = new HashMap<>();
        int edgeCount = 0;
        for (long c : cells) {
            int x = Cells.x(c);
            int z = Cells.z(c);
            // filled cell on the left of each edge: walk its border counter-clockwise on screen
            // (north side westward, west side southward, south side eastward, east side northward)
            if (!cells.contains(Cells.pack(x, z - 1))) {
                edgeCount += addEdge(outgoing, x + 1, z, 2);
            }
            if (!cells.contains(Cells.pack(x - 1, z))) {
                edgeCount += addEdge(outgoing, x, z, 1);
            }
            if (!cells.contains(Cells.pack(x, z + 1))) {
                edgeCount += addEdge(outgoing, x, z + 1, 0);
            }
            if (!cells.contains(Cells.pack(x + 1, z))) {
                edgeCount += addEdge(outgoing, x + 1, z + 1, 3);
            }
        }

        List<int[]> rings = new ArrayList<>();
        Set<Long> used = new HashSet<>(edgeCount * 2);
        for (Map.Entry<Long, int[]> start : new ArrayList<>(outgoing.entrySet())) {
            for (int dir : start.getValue()) {
                if (dir < 0 || used.contains(edgeKey(start.getKey(), dir))) {
                    continue;
                }
                rings.addAll(walk(outgoing, used, start.getKey(), dir, cellSize));
            }
        }

        int outerIndex = -1;
        long best = 0;
        for (int i = 0; i < rings.size(); i++) {
            long a = doubleArea(rings.get(i));
            if (a < best) { // most negative = largest outer ring
                best = a;
                outerIndex = i;
            }
        }
        if (outerIndex < 0) {
            return new Outline(new int[0], List.of());
        }
        int[] outer = rings.get(outerIndex);
        List<int[]> holes = new ArrayList<>();
        for (int i = 0; i < rings.size(); i++) {
            if (i != outerIndex && doubleArea(rings.get(i)) > 0) {
                holes.add(rings.get(i));
            }
        }
        return new Outline(outer, holes);
    }

    private static int addEdge(Map<Long, int[]> outgoing, int vx, int vz, int dir) {
        int[] dirs = outgoing.computeIfAbsent(Cells.pack(vx, vz), k -> new int[]{-1, -1});
        if (dirs[0] < 0) {
            dirs[0] = dir;
        } else {
            dirs[1] = dir;
        }
        return 1;
    }

    private static long edgeKey(long vertex, int dir) {
        return vertex * 4 + dir;
    }

    /** Follows one closed boundary and splits it into simple rings where it touches itself. */
    private static List<int[]> walk(Map<Long, int[]> outgoing, Set<Long> used, long startVertex, int startDir, int cellSize) {
        List<Long> path = new ArrayList<>();
        long v = startVertex;
        int dir = startDir;
        while (true) {
            used.add(edgeKey(v, dir));
            path.add(v);
            long next = Cells.pack(Cells.x(v) + DX[dir], Cells.z(v) + DZ[dir]);
            int[] options = outgoing.get(next);
            int chosen = -1;
            if (options != null) {
                // sharpest left turn first (left = counter-clockwise on screen = dir + 3), then straight, then right
                for (int turn : new int[]{3, 0, 1}) {
                    int d = (dir + turn) & 3;
                    if (options[0] == d || options[1] == d) {
                        chosen = d;
                        break;
                    }
                }
            }
            if (chosen < 0 || (next == startVertex && chosen == startDir) || used.contains(edgeKey(next, chosen))) {
                break; // ring closed
            }
            v = next;
            dir = chosen;
        }

        // A hole made of cells that only touch at corners comes out as one ring visiting a vertex twice:
        // cut such loops out so that every ring is simple.
        List<int[]> rings = new ArrayList<>();
        List<Long> stack = new ArrayList<>();
        Map<Long, Integer> position = new HashMap<>();
        for (long p : path) {
            Integer at = position.get(p);
            if (at != null) {
                List<Long> loop = new ArrayList<>(stack.subList(at, stack.size()));
                for (int i = stack.size() - 1; i > at; i--) {
                    position.remove(stack.remove(i));
                }
                addRing(rings, loop, cellSize);
            } else {
                position.put(p, stack.size());
                stack.add(p);
            }
        }
        addRing(rings, stack, cellSize);
        return rings;
    }

    /** Drops collinear vertices and scales to blocks. */
    private static void addRing(List<int[]> rings, List<Long> loop, int cellSize) {
        int n = loop.size();
        if (n < 4) {
            return;
        }
        List<Integer> pts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            long prev = loop.get((i + n - 1) % n);
            long cur = loop.get(i);
            long next = loop.get((i + 1) % n);
            int ax = Cells.x(cur) - Cells.x(prev);
            int az = Cells.z(cur) - Cells.z(prev);
            int bx = Cells.x(next) - Cells.x(cur);
            int bz = Cells.z(next) - Cells.z(cur);
            if (ax != bx || az != bz) {
                pts.add(Cells.x(cur) * cellSize);
                pts.add(Cells.z(cur) * cellSize);
            }
        }
        int[] ring = new int[pts.size()];
        for (int i = 0; i < ring.length; i++) {
            ring[i] = pts.get(i);
        }
        rings.add(ring);
    }

    /** Twice the signed shoelace area in (x, z). */
    public static long doubleArea(int[] ring) {
        long sum = 0;
        int n = ring.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            sum += (long) ring[2 * i] * ring[2 * j + 1] - (long) ring[2 * j] * ring[2 * i + 1];
        }
        return sum;
    }

}
