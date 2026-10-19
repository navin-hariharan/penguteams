import dev.penguteams.bluemap.core.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** Standalone tests of the MC-free BlueMap core (outline tracing, region numbering, marker diffing). */
public class BlueMapCoreTest {
    static int passed, failed;

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS " + name); }
        else { failed++; System.out.println("FAIL " + name); }
    }

    static Set<Long> cells(String... rows) {
        Set<Long> s = new LinkedHashSet<>();
        for (int z = 0; z < rows.length; z++)
            for (int x = 0; x < rows[z].length(); x++)
                if (rows[z].charAt(x) == '#') s.add(Cells.pack(x, z));
        return s;
    }

    static long area(int[] ring) { return Math.abs(OutlineTracer.doubleArea(ring)) / 2; }

    static boolean simple(int[] ring) {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < ring.length; i += 2) if (!seen.add(ring[i] + "," + ring[i + 1])) return false;
        return true;
    }

    static TeamSnapshot team(UUID id, int color, long touched, Set<Long> c) {
        return new TeamSnapshot(id, "Team <A>", color, List.of(new TeamSnapshot.Member(UUID.randomUUID(), "Bob", true)), c, Set.of(), touched);
    }

    static final class Recorder implements MarkerSink {
        final Map<String, Region> markers = new HashMap<>();
        final List<String> log = new ArrayList<>();
        boolean available = true;
        public boolean isAvailable(String d) { return available; }
        public void create(String d, Region r) { markers.put(r.markerId(), r); log.add("create " + r.number()); }
        public void update(String d, Region r) { markers.put(r.markerId(), r); log.add("update " + r.number()); }
        public void remove(String d, Collection<String> ids) { ids.forEach(markers::remove); log.add("remove " + ids.size()); }
        public void removeAll(String d) { markers.clear(); log.add("removeAll"); }
    }

    public static void main(String[] args) {
        // single cell
        OutlineTracer.Outline o = OutlineTracer.trace(cells("#"), 16);
        check("single cell is a 4-point square", o.outer().length == 8 && area(o.outer()) == 256 && o.holes().isEmpty());

        // rectangle: collinear points dropped
        o = OutlineTracer.trace(cells("####", "####"), 16);
        check("rectangle has 4 corners", o.outer().length == 8 && area(o.outer()) == 64 * 32);

        // L shape
        o = OutlineTracer.trace(cells("#..", "###"), 1);
        check("L shape has 6 corners and area 4", o.outer().length == 12 && area(o.outer()) == 4 && simple(o.outer()));

        // ring with hole
        o = OutlineTracer.trace(cells("###", "#.#", "###"), 16);
        check("ring has one hole", o.holes().size() == 1 && area(o.holes().get(0)) == 256 && area(o.outer()) == 9 * 256);
        check("outer ring negative, hole positive", OutlineTracer.doubleArea(o.outer()) < 0 && OutlineTracer.doubleArea(o.holes().get(0)) > 0);

        // hole made of two diagonal empty cells (pinch inside)
        o = OutlineTracer.trace(cells("####", "#.##", "##.#", "####"), 1);
        long holeArea = o.holes().stream().mapToLong(BlueMapCoreTest::area).sum();
        check("diagonal hole cells traced as simple rings", holeArea == 2 && o.holes().stream().allMatch(BlueMapCoreTest::simple) && area(o.outer()) == 16);

        // hole touching the outside at a corner
        o = OutlineTracer.trace(cells("###.", "#.##", "####"), 1);
        check("outer ring simple at a pinch", simple(o.outer()) && o.holes().size() == 1 && area(o.outer()) - o.holes().stream().mapToLong(BlueMapCoreTest::area).sum() == 10);

        // negative coordinates
        Set<Long> neg = new HashSet<>(List.of(Cells.pack(-1, -1), Cells.pack(-2, -1)));
        o = OutlineTracer.trace(neg, 16);
        int minX = Integer.MAX_VALUE; for (int i = 0; i < o.outer().length; i += 2) minX = Math.min(minX, o.outer()[i]);
        check("negative chunks map to negative blocks", minX == -32 && area(o.outer()) == 512);
        check("pack roundtrip", Cells.x(Cells.pack(-5, 7)) == -5 && Cells.z(Cells.pack(-5, 7)) == 7 && Cells.z(Cells.pack(3, -9)) == -9);

        // big random blob: area matches cell count for every component
        Random rnd = new Random(42);
        Set<Long> blob = new HashSet<>();
        for (int i = 0; i < 3000; i++) blob.add(Cells.pack(rnd.nextInt(60) - 30, rnd.nextInt(60) - 30));
        boolean allOk = true;
        for (Set<Long> comp : RegionGrouper.components(blob)) {
            OutlineTracer.Outline out = OutlineTracer.trace(comp, 1);
            long a = area(out.outer()) - out.holes().stream().mapToLong(BlueMapCoreTest::area).sum();
            if (a != comp.size() || !simple(out.outer()) || !out.holes().stream().allMatch(BlueMapCoreTest::simple)) allOk = false;
        }
        check("random blobs: area = cells, all rings simple", allOk);

        // grouping
        List<Set<Long>> comps = RegionGrouper.components(cells("##.#", "....", "#..."));
        check("three components, largest first", comps.size() == 3 && comps.get(0).size() == 2);

        RegionGrouper g = new RegionGrouper();
        Map<Integer, Set<Long>> r1 = g.group(cells("##...#"));
        int bigNo = r1.entrySet().stream().filter(e -> e.getValue().size() == 2).findFirst().get().getKey();
        Map<Integer, Set<Long>> r2 = g.group(cells("###..#"));
        int bigNo2 = r2.entrySet().stream().filter(e -> e.getValue().size() == 3).findFirst().get().getKey();
        check("grown region keeps its number", bigNo == bigNo2 && r2.size() == 2);
        Map<Integer, Set<Long>> r3 = g.group(cells(".....#"));
        check("remaining region keeps number", r3.size() == 1 && r3.values().iterator().next().size() == 1
                && r3.keySet().iterator().next().equals(r2.entrySet().stream().filter(e -> e.getValue().size() == 1).findFirst().get().getKey()));
        Map<Integer, Set<Long>> r4 = g.group(cells("#....#"));
        check("new region takes lowest free number", r4.size() == 2 && r4.containsKey(1) && r4.containsKey(2));

        // label/detail
        UUID tid = UUID.fromString("00000000-0000-0000-0000-000000000001");
        Region reg = new Region(team(tid, 0xFF0000, 0, cells("#")), "minecraft:the_nether", 3, cells("#"));
        check("label format", reg.label().equals("Team <A> • Region 3 • The Nether (8, 8)"));
        check("detail escapes html", reg.detail().contains("Team &lt;A&gt;") && !reg.detail().contains("<A>"));
        check("marker id", reg.markerId().equals("region_" + tid + "_minecraft:the_nether_3"));
        check("dimension names", Region.dimensionName("minecraft:overworld").equals("Overworld") && Region.dimensionName("aether:the_aether").equals("Aether The Aether"));

        // renderer diffing
        Recorder rec = new Recorder();
        ClaimRenderer cr = new ClaimRenderer(rec);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        cr.render("d", List.of(team(a, 0x00FF00, 1, cells("##...#"))));
        check("first render creates both regions", rec.markers.size() == 2 && rec.log.equals(List.of("create 1", "create 2")) || rec.markers.size() == 2 && rec.log.size() == 2);
        rec.log.clear();
        cr.render("d", List.of(team(a, 0x00FF00, 1, cells("##...#"))));
        check("unchanged render does nothing", rec.log.isEmpty());
        cr.render("d", List.of(team(a, 0x00FF00, 1, cells("###..#"))));
        check("grown region updated in place", rec.log.size() == 1 && rec.log.get(0).startsWith("update"));
        rec.log.clear();
        cr.render("d", List.of(team(a, 0x00FF00, 1, cells("###", "#.#", "###"))));
        check("region gaining a hole is rebuilt, other removed", rec.log.contains("remove 1") && rec.log.stream().filter(s -> s.startsWith("create")).count() == 1);
        rec.log.clear();
        cr.render("d", List.of(team(a, 0x0000FF, 1, cells("###", "#.#", "###"))));
        check("colour change rebuilds", rec.log.size() == 2 && rec.log.get(1).startsWith("create"));
        rec.log.clear();
        cr.render("d", List.of(team(a, 0x0000FF, 1, cells("#")), team(b, 0xFFFFFF, 5, cells("#"))));
        check("overlap goes to most recently touched team", rec.markers.values().stream().allMatch(r -> r.team().teamId().equals(b)) && rec.markers.size() == 1);
        rec.log.clear();
        cr.render("d", List.of());
        check("teams without claims lose their markers", rec.markers.isEmpty());
        rec.available = false;
        check("unavailable map reports false", !cr.render("d", List.of(team(a, 1, 1, cells("#")))) && rec.markers.isEmpty());

        // data store roundtrip
        try {
            Path f = Path.of(args.length > 0 ? args[0] : ".", "bm", "claim_data.json");
            ClaimDataStore st = new ClaimDataStore(f);
            int ch = st.sync(Map.of("minecraft:overworld", List.of(team(a, 0x123456, 1, cells("##", "#.")))));
            st.save();
            ClaimDataStore st2 = new ClaimDataStore(f);
            st2.load();
            check("store roundtrip", ch == 1 && !st.isDirty() && st2.chunkCount() == 3 && st2.teamCount() == 1 && st2.dimensionCount() == 1 && st2.lastSaved() > 0);
            check("unchanged sync reports no changes", st2.sync(Map.of("minecraft:overworld", List.of(team(a, 0x123456, 1, cells("##", "#."))))) == 0);
            check("emptied dimension removed", st2.sync(Map.of("minecraft:overworld", List.of())) == 1 && st2.dimensionCount() == 0);
        } catch (IOException ex) {
            check("store io: " + ex, false);
        }

        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
