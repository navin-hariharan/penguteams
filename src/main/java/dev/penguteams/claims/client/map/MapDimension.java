package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.event.WaypointManagerEvent;
import dev.penguteams.claims.api.client.minimap.MapDimensionView;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.ClientTaskQueue;
import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.Team;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Map data of one dimension: its regions ({@code dimension.regions} index + region zips) and waypoints. */
public final class MapDimension implements MapTask, Comparable<MapDimension>, MapDimensionView {
    private static final Pattern REGION_FILE = Pattern.compile("([0-9A-F]{5})-([0-9A-F]{5})\\.zip");

    @Nullable
    private static volatile MapDimension current;

    private final MapManager manager;
    public final ResourceKey<Level> dimension;
    public final Path directory;
    private final String safeId;
    @Nullable
    private Map<XZ, MapRegion> regions;
    @Nullable
    private WaypointManagerImpl waypointManager;
    private volatile boolean needsSave;
    private volatile Long2IntMap loadedChunkView = new Long2IntOpenHashMap();

    MapDimension(MapManager manager, ResourceKey<Level> dimension, Path managerDirectory) {
        this.manager = manager;
        this.dimension = dimension;
        this.safeId = dimension.location().toString().replace(':', '_');
        this.directory = managerDirectory.resolve(safeId);
    }

    public static Optional<MapDimension> getCurrent() {
        MapDimension d = current;
        if (d == null) {
            Optional<MapManager> m = MapManager.getInstance();
            ClientLevel level = Minecraft.getInstance().level;
            if (m.isEmpty() || level == null) {
                return Optional.empty();
            }
            d = m.get().getDimension(level.dimension());
            current = d;
            NeoForge.EVENT_BUS.post(new WaypointManagerEvent.Available(d.getWaypointManager()));
        }
        return Optional.of(d);
    }

    public static void clearCurrentDimension() {
        current = null;
    }

    public MapManager getManager() {
        return manager;
    }

    @Override
    public ResourceKey<Level> dimension() {
        return dimension;
    }

    @Override
    public Optional<Team> getChunkOwner(XZ chunkPos) {
        MapRegion region = getRegions().get(XZ.regionFromChunk(chunkPos.x(), chunkPos.z()));
        if (region == null) {
            return Optional.empty();
        }
        MapChunk c = region.getMapChunk(XZ.of(chunkPos.x() & 31, chunkPos.z() & 31));
        return c == null ? Optional.empty() : c.getTeam();
    }

    public Collection<MapRegion> getLoadedRegions() {
        synchronized (manager.lock) {
            return regions == null ? List.of() : List.copyOf(regions.values());
        }
    }

    /**
     * Live region map. Concurrent because the map worker adds regions (chunk scans, renders) while the render thread
     * iterates it (large map, sharing) without holding the lock.
     */
    public Map<XZ, MapRegion> getRegions() {
        synchronized (manager.lock) {
            if (regions == null) {
                regions = new ConcurrentHashMap<>();
                loadRegionIndex(regions);
            }
            return regions;
        }
    }

    private void loadRegionIndex(Map<XZ, MapRegion> into) {
        try {
            Files.createDirectories(directory);
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Could not create map folder {}", directory, ex);
        }
        boolean ok = MapIOUtils.read(directory.resolve("dimension.regions"), in -> {
            in.readByte();
            in.readByte();
            int n = in.readShort() & 0xFFFF;
            for (int i = 0; i < n; i++) {
                int x = in.readByte();
                int z = in.readByte();
                into.computeIfAbsent(XZ.of(x, z), p -> new MapRegion(this, p));
            }
        });
        // the index stores coordinates as bytes; also pick up region files directly so far-away regions are not lost
        try (Stream<Path> files = Files.list(directory)) {
            files.forEach(f -> {
                Matcher m = REGION_FILE.matcher(f.getFileName().toString());
                if (m.matches()) {
                    XZ p = XZ.of(Integer.parseInt(m.group(1), 16) - XZ.REGION_NAME_OFFSET, Integer.parseInt(m.group(2), 16) - XZ.REGION_NAME_OFFSET);
                    into.computeIfAbsent(p, q -> new MapRegion(this, q));
                }
            });
        } catch (Exception ex) {
            ClaimsModule.LOGGER.debug("Could not list {}", directory, ex);
        }
        if (!ok) {
            needsSave = true;
        }
    }

    public MapRegion getRegion(XZ pos) {
        synchronized (manager.lock) {
            Map<XZ, MapRegion> map = getRegions();
            MapRegion r = map.get(pos);
            if (r == null) {
                r = new MapRegion(this, pos);
                map.put(pos, r);
                r.created();
            }
            return r;
        }
    }

    /** Colour layer of an existing region (loading it), or null if the region was never mapped. */
    @Nullable
    public int[] getColors(int regionX, int regionZ, ColorsFromRegion colors) {
        MapRegion r = getRegions().get(XZ.of(regionX, regionZ));
        return r == null ? null : colors.getColors(r.getDataBlocking());
    }

    public WaypointManagerImpl getWaypointManager() {
        synchronized (manager.lock) {
            if (waypointManager == null) {
                waypointManager = WaypointManagerImpl.load(this);
                ClaimsAPI.clientApi().requestMinimapIconRefresh();
            }
            return waypointManager;
        }
    }

    public int getLoadedView(MapRegion region, int cx, int cz) {
        return loadedChunkView.get(ChunkPos.asLong((region.pos.x() << 5) + cx, (region.pos.z() << 5) + cz));
    }

    public void updateLoadedChunkView(Long2IntMap view) {
        loadedChunkView = view;
        for (MapRegion r : getLoadedRegions()) {
            r.update(false);
        }
    }

    public void markDirty() {
        needsSave = true;
    }

    public void saveIfChanged() {
        if (needsSave) {
            needsSave = false;
            ClientTaskQueue.queue(this);
        }
    }

    public void release() {
        for (MapRegion r : getLoadedRegions()) {
            r.release(true);
        }
        synchronized (manager.lock) {
            regions = null;
            waypointManager = null;
        }
    }

    public void releaseStaleRegionData(long now, long maxAge) {
        for (MapRegion r : getLoadedRegions()) {
            r.releaseIfStale(now, maxAge);
        }
    }

    /** Queues all known regions for sharing with allies, nearest first. */
    public void sync() {
        long now = System.currentTimeMillis();
        getRegions().values().stream()
                .sorted(Comparator.comparingDouble(MapRegion::distToPlayer))
                .forEach(r -> ClientTaskQueue.queue(new SyncTXTask(r, now)));
    }

    @Override
    public void runMapTask() {
        List<WaypointImpl> waypoints = new ArrayList<>(getWaypointManager().getWaypointList());
        List<XZ> positions = getLoadedRegions().stream().map(r -> r.pos).toList();
        ClaimsClientImpl.runOnMapThread(() -> {
            try {
                WaypointManagerImpl.writeJson(this, waypoints);
                if (!positions.isEmpty()) {
                    byte[] bytes = MapIOUtils.deflate(out -> writeIndex(out, positions));
                    MapIOUtils.writeAtomically(directory.resolve("dimension.regions"), bytes);
                }
            } catch (Exception ex) {
                ClaimsModule.LOGGER.error("Could not save map dimension {}", this, ex);
            }
        });
    }

    private static void writeIndex(DataOutputStream out, List<XZ> positions) throws IOException {
        out.writeByte(0);
        out.writeByte(1);
        out.writeShort(positions.size());
        for (XZ p : positions) {
            out.writeByte(p.x());
            out.writeByte(p.z());
        }
    }

    @Override
    public int compareTo(MapDimension o) {
        return dimension.location().toString().compareTo(o.dimension.location().toString());
    }

    @Override
    public String toString() {
        return safeId;
    }
}
