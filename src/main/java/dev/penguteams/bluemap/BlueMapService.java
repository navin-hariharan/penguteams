package dev.penguteams.bluemap;

import de.bluecolored.bluemap.api.BlueMapAPI;
import dev.penguteams.bluemap.core.Cells;
import dev.penguteams.bluemap.core.ClaimDataStore;
import dev.penguteams.bluemap.core.ClaimRenderer;
import dev.penguteams.bluemap.core.TeamSnapshot;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamManager;
import dev.penguteams.teams.api.TeamsAPI;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Runtime of the BlueMap integration for one server run.
 *
 * <p>Threads: claim and team data is read only on the server thread, where it is copied into
 * {@link TeamSnapshot}s. Region grouping, outline tracing, BlueMap calls and file IO run on one worker thread that
 * owns the {@link ClaimRenderer} and the {@link ClaimDataStore}. BlueMap's enable/disable callbacks (BlueMap's
 * thread) only flip a flag and hand work to the other two.</p>
 */
final class BlueMapService {
    static final Logger LOGGER = LoggerFactory.getLogger("Pengu's Teams BlueMap");
    /** {@code <world>/penguteams/bluemap/claim_data.json}. */
    private static final LevelResource DATA_DIR = new LevelResource("penguteams/bluemap");
    private static final long DEBOUNCE_MS = 250L;
    private static final long AUTOSAVE_MS = 5 * 60_000L;

    @Nullable
    private static volatile BlueMapService instance;

    private final MinecraftServer server;
    private final ExecutorService worker;
    private final BlueMapMarkerSink sink = new BlueMapMarkerSink();
    private final ClaimRenderer renderer = new ClaimRenderer(sink);
    private final ClaimDataStore store;

    // server thread only
    private final Map<String, Map<UUID, Long>> touchTimes = new HashMap<>();
    private final Set<ResourceKey<Level>> dirtyDimensions = new HashSet<>();
    private boolean allDirty;
    private boolean syncStoreNext = true;
    private final long startAt;
    private long nextFullUpdate;
    private long nextAutosave;
    private long lastFlush;

    // shared
    private volatile boolean apiEnabled;
    private volatile boolean stopped;
    private final Map<String, String> mapIds = new ConcurrentHashMap<>();
    private final Consumer<BlueMapAPI> onEnable = this::blueMapEnabled;
    private final Consumer<BlueMapAPI> onDisable = this::blueMapDisabled;

    private BlueMapService(MinecraftServer server) {
        this.server = server;
        this.store = new ClaimDataStore(server.getWorldPath(DATA_DIR).resolve("claim_data.json"));
        ThreadPoolExecutor ex = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "Pengu's Teams BlueMap worker");
            t.setDaemon(true);
            return t;
        });
        this.worker = ex;
        long now = System.currentTimeMillis();
        this.startAt = now + BlueMapConfig.STARTUP_DELAY_MS.get();
        this.nextFullUpdate = startAt;
        this.nextAutosave = now + AUTOSAVE_MS;
    }

    @Nullable
    static BlueMapService get() {
        return instance;
    }

    static void info(String msg, Object... args) {
        if (BlueMapConfig.ENABLE_LOGS.get()) {
            LOGGER.info(msg, args);
        }
    }

    // ---------------------------------------------------------------- lifecycle (server thread)

    static void start(MinecraftServer server) {
        stop();
        if (!BlueMapConfig.SHOW_CLAIMS.get()) {
            info("Claim markers are disabled in {}.snbt", BlueMapConfig.KEY);
            return;
        }
        BlueMapService s = new BlueMapService(server);
        instance = s;
        s.worker.execute(s::loadStore);
        // called right away when BlueMap is already enabled
        BlueMapAPI.onEnable(s.onEnable);
        BlueMapAPI.onDisable(s.onDisable);
        info("BlueMap claim markers start in {} ms, full refresh every {} ms",
                BlueMapConfig.STARTUP_DELAY_MS.get(), BlueMapConfig.CLAIM_UPDATE_INTERVAL_MS.get());
    }

    static void stop() {
        BlueMapService s = instance;
        instance = null;
        if (s == null) {
            return;
        }
        s.stopped = true;
        BlueMapAPI.unregisterListener(s.onEnable);
        BlueMapAPI.unregisterListener(s.onDisable);
        s.worker.execute(() -> {
            if (s.store.isDirty()) {
                s.saveStore();
            }
        });
        s.worker.shutdown();
        try {
            if (!s.worker.awaitTermination(5, TimeUnit.SECONDS)) {
                s.worker.shutdownNow();
            }
        } catch (InterruptedException ex) {
            s.worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
        s.mapIds.clear();
    }

    // ---------------------------------------------------------------- BlueMap callbacks (BlueMap's thread)

    private void blueMapEnabled(BlueMapAPI api) {
        if (stopped) {
            return;
        }
        info("BlueMap {} enabled, placing claim markers", api.getBlueMapVersion());
        apiEnabled = true;
        worker.execute(renderer::forget); // a (re)loaded BlueMap starts with empty marker sets
        server.execute(() -> allDirty = true);
    }

    private void blueMapDisabled(BlueMapAPI api) {
        apiEnabled = false;
        if (!stopped) {
            worker.execute(() -> {
                renderer.forget();
                mapIds.clear();
            });
        }
    }

    Optional<String> mapId(String dimensionId) {
        return Optional.ofNullable(mapIds.get(dimensionId));
    }

    // ---------------------------------------------------------------- change tracking (server thread)

    void claimChanged(ChunkDimPos pos, UUID teamId) {
        touchTimes.computeIfAbsent(pos.dimension().location().toString(), k -> new HashMap<>()).put(teamId, System.nanoTime());
        dirtyDimensions.add(pos.dimension());
    }

    void markAllDirty() {
        allDirty = true;
    }

    void tick() {
        long now = System.currentTimeMillis();
        if (now < startAt) {
            return;
        }
        if (now >= nextFullUpdate) {
            allDirty = true;
            syncStoreNext = true;
            nextFullUpdate = now + BlueMapConfig.CLAIM_UPDATE_INTERVAL_MS.get();
        }
        if (now >= nextAutosave) {
            nextAutosave = now + AUTOSAVE_MS;
            worker.execute(() -> {
                if (store.isDirty()) {
                    saveStore();
                }
            });
        }
        if (!apiEnabled || (!allDirty && dirtyDimensions.isEmpty()) || now - lastFlush < DEBOUNCE_MS) {
            return;
        }
        lastFlush = now;
        Set<ResourceKey<Level>> dims = allDirty ? new LinkedHashSet<>(server.levelKeys()) : new LinkedHashSet<>(dirtyDimensions);
        boolean full = allDirty;
        boolean syncStore = syncStoreNext && full;
        allDirty = false;
        dirtyDimensions.clear();
        if (syncStore) {
            syncStoreNext = false;
        }
        Snapshot snap = snapshot(dims);
        if (snap == null) {
            return;
        }
        worker.execute(() -> {
            render(snap);
            if (syncStore) {
                store.sync(snap.teams);
            }
        });
    }

    // ---------------------------------------------------------------- snapshots (server thread)

    private record Snapshot(Map<String, List<TeamSnapshot>> teams, Map<String, ServerLevel> levels) {
        int chunkCount() {
            return teams.values().stream().flatMap(List::stream).mapToInt(t -> t.cells().size()).sum();
        }

        int teamCount() {
            Set<UUID> ids = new HashSet<>();
            teams.values().forEach(l -> l.forEach(t -> ids.add(t.teamId())));
            return ids.size();
        }
    }

    private static final class TeamCells {
        final Team team;
        final Set<Long> cells = new LinkedHashSet<>();
        final Set<Long> forceLoaded = new HashSet<>();
        final Map<Long, String> claimNames = new HashMap<>();
        final Map<Long, Integer> claimColors = new HashMap<>();

        TeamCells(Team team) {
            this.team = team;
        }
    }

    /** Copies the claims of the given dimensions; null while claims or teams aren't loaded. */
    @Nullable
    private Snapshot snapshot(Set<ResourceKey<Level>> dims) {
        if (!ClaimsAPI.api().isManagerLoaded() || !TeamsAPI.api().isManagerLoaded()) {
            return null;
        }
        TeamManager tm = TeamsAPI.api().getManager();
        Map<ResourceKey<Level>, Map<UUID, TeamCells>> byDim = new LinkedHashMap<>();
        for (ResourceKey<Level> d : dims) {
            byDim.put(d, new LinkedHashMap<>());
        }
        for (ClaimedChunk c : ClaimsAPI.api().getManager().getAllClaimedChunks()) {
            ChunkDimPos pos = c.getPos();
            Map<UUID, TeamCells> teams = byDim.get(pos.dimension());
            if (teams == null) {
                continue;
            }
            Team team = c.getTeamData().getTeam();
            TeamCells tc = teams.computeIfAbsent(team.getId(), k -> new TeamCells(team));
            long cell = Cells.pack(pos.x(), pos.z());
            tc.cells.add(cell);
            if (c.isForceLoaded()) {
                tc.forceLoaded.add(cell);
            }
            if (c instanceof dev.penguteams.claims.data.ClaimedChunkImpl impl && impl.getRegion() != null) {
                if (impl.getRegion().hasName()) {
                    tc.claimNames.put(cell, impl.getRegion().getName());
                }
                if (impl.getRegion().hasColor()) {
                    tc.claimColors.put(cell, impl.getRegion().getColor());
                }
            }
        }
        Map<String, List<TeamSnapshot>> out = new LinkedHashMap<>();
        Map<String, ServerLevel> levels = new HashMap<>();
        Map<UUID, List<TeamSnapshot.Member>> memberCache = new HashMap<>();
        for (Map.Entry<ResourceKey<Level>, Map<UUID, TeamCells>> e : byDim.entrySet()) {
            String dimId = e.getKey().location().toString();
            ServerLevel level = server.getLevel(e.getKey());
            if (level == null) {
                continue;
            }
            levels.put(dimId, level);
            Map<UUID, Long> touched = touchTimes.getOrDefault(dimId, Map.of());
            List<TeamSnapshot> list = new ArrayList<>();
            for (TeamCells tc : e.getValue().values()) {
                Team t = tc.team;
                List<TeamSnapshot.Member> members = memberCache.computeIfAbsent(t.getId(), k -> members(tm, t));
                list.add(new TeamSnapshot(t.getId(), teamName(t), t.getColor().rgb() & 0xFFFFFF, members,
                        tc.cells, tc.forceLoaded, touched.getOrDefault(t.getId(), 0L), tc.claimNames, tc.claimColors));
            }
            out.put(dimId, list);
        }
        return new Snapshot(out, levels);
    }

    /** Short name without its {@code #id} suffix. */
    private static String teamName(Team t) {
        String n = t.getShortName();
        if (n == null || n.isBlank()) {
            return "Unknown";
        }
        int hash = n.indexOf('#');
        return hash > 0 ? n.substring(0, hash) : n;
    }

    private static List<TeamSnapshot.Member> members(TeamManager tm, Team t) {
        Set<UUID> ids = new LinkedHashSet<>(t.getMembers());
        if (ids.isEmpty() && t.isPlayerTeam()) {
            ids.add(t.getId());
        }
        List<TeamSnapshot.Member> out = new ArrayList<>();
        for (UUID id : ids) {
            out.add(new TeamSnapshot.Member(id, tm.getPlayerNameString(id).orElse("Unknown player"), tm.isPlayerOnline(id)));
        }
        return out;
    }

    // ---------------------------------------------------------------- worker thread

    private void render(Snapshot snap) {
        if (stopped) {
            return;
        }
        long t0 = System.nanoTime();
        int[] totals = new int[4];
        for (Map.Entry<String, List<TeamSnapshot>> e : snap.teams.entrySet()) {
            String dim = e.getKey();
            sink.setWorld(dim, snap.levels.get(dim));
            try {
                if (renderer.render(dim, e.getValue())) {
                    int[] st = renderer.lastStats();
                    for (int i = 0; i < 4; i++) {
                        totals[i] += st[i];
                    }
                }
                sink.mapId(dim).ifPresentOrElse(id -> mapIds.put(dim, id), () -> mapIds.remove(dim));
            } catch (RuntimeException ex) {
                LOGGER.error("Could not update claim markers of {}", dim, ex);
            }
        }
        if (totals[0] + totals[1] + totals[2] + totals[3] > 0) {
            info("Claim markers updated in {} ms: {} added, {} updated, {} rebuilt, {} removed",
                    (System.nanoTime() - t0) / 1_000_000, totals[0], totals[1], totals[2], totals[3]);
        }
    }

    private boolean saveStore() {
        try {
            store.save();
            info("Saved claim data ({} chunks of {} teams) to {}", store.chunkCount(), store.teamCount(), store.file());
            return true;
        } catch (Exception ex) {
            LOGGER.error("Could not save {}: {}", store.file(), ex.toString());
            return false;
        }
    }

    private boolean loadStore() {
        try {
            store.load();
            return true;
        } catch (Exception ex) {
            LOGGER.warn("Could not read {}: {}", store.file(), ex.getMessage());
            store.clear();
            return false;
        }
    }
}
