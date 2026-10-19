package dev.penguteams.web.map;

import dev.penguteams.web.server.WebLog;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Region tile cache for the web map. Chunk samples are merged on one background thread; dirty regions are written
 * to {@code <root>/<dim>/<rx>,<rz>.png} (plus a {@code .dat} file with the raw column data so later updates can be
 * merged after a restart) at most every {@code flushSeconds}. A bounded number of regions stays in memory.
 */
public final class TileStore {
    private static final int MAX_QUEUE = 4096;

    private final Path root;
    private final int maxCached;
    private final Map<String, Region> cache = new LinkedHashMap<>(32, 0.75F, true);
    private final ThreadPoolExecutor worker;
    private final ScheduledExecutorService flusher;
    private final AtomicInteger dropped = new AtomicInteger();

    private static final class Region {
        final String dim;
        final int rx;
        final int rz;
        final RegionData data;
        boolean dirty;
        @Nullable
        byte[] png;

        Region(String dim, int rx, int rz, RegionData data) {
            this.dim = dim;
            this.rx = rx;
            this.rz = rz;
            this.data = data;
        }
    }

    public TileStore(Path root, int maxCached, int flushSeconds) {
        this.root = root;
        this.maxCached = Math.max(2, maxCached);
        this.worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "PenguTeams Web Map");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY + 1);
            return t;
        });
        this.flusher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "PenguTeams Web Map Flush");
            t.setDaemon(true);
            return t;
        });
        int every = Math.max(1, flushSeconds);
        flusher.scheduleWithFixedDelay(() -> worker.execute(this::flushDirty), every, every, TimeUnit.SECONDS);
    }

    /** Folder name for a dimension id: {@code minecraft:overworld} → {@code minecraft~overworld}. */
    public static String folderName(String dimensionId) {
        return dimensionId.replace(':', '~').replace('/', '~').replaceAll("[^a-z0-9_.~-]", "_");
    }

    /** True when the background queue is long; callers should slow down. */
    public boolean isBusy() {
        return worker.getQueue().size() > MAX_QUEUE / 2;
    }

    /** Queues a sample for merging. Returns false (and drops it) when the queue is full. */
    public boolean submit(String dimensionId, ChunkSample sample) {
        return submitTask(() -> apply(dimensionId, sample));
    }

    /** Queues arbitrary work on the map thread (e.g. sampling a detached chunk). */
    public boolean submitTask(Runnable task) {
        if (worker.isShutdown() || worker.getQueue().size() >= MAX_QUEUE) {
            dropped.incrementAndGet();
            return false;
        }
        worker.execute(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                WebLog.error("Web map task failed", t);
            }
        });
        return true;
    }

    private void apply(String dimensionId, ChunkSample sample) {
        if (sample.isEmpty()) {
            return;
        }
        synchronized (this) {
            Region r = region(folderName(dimensionId), sample.chunkX() >> 5, sample.chunkZ() >> 5, true);
            if (r != null) {
                r.data.put(sample);
                r.dirty = true;
                r.png = null;
            }
        }
    }

    /** The PNG of a region, or null if nothing is known about it. Safe to call from any thread. */
    @Nullable
    public byte[] getTile(String dimensionId, int rx, int rz) {
        String dim = folderName(dimensionId);
        synchronized (this) {
            Region r = cache.get(key(dim, rx, rz));
            if (r != null) {
                if (r.data.isEmpty()) {
                    return null;
                }
                if (r.png == null) {
                    r.png = r.data.toPng();
                }
                return r.png;
            }
        }
        Path png = file(dim, rx, rz, ".png");
        try {
            return Files.isRegularFile(png) ? Files.readAllBytes(png) : null;
        } catch (IOException ex) {
            return null;
        }
    }

    /** Writes all dirty regions now (runs on the calling thread). */
    public void flushDirty() {
        List<Region> dirty = new ArrayList<>();
        synchronized (this) {
            for (Region r : cache.values()) {
                if (r.dirty) {
                    dirty.add(r);
                }
            }
        }
        for (Region r : dirty) {
            write(r);
        }
    }

    /** Flushes everything and stops the background threads. */
    public void shutdown() {
        flusher.shutdownNow();
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) {
                worker.shutdownNow();
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
        flushDirty();
        synchronized (this) {
            cache.clear();
        }
    }

    // ---------------------------------------------------------------- internals

    private static String key(String dim, int rx, int rz) {
        return dim + "/" + rx + "," + rz;
    }

    private Path file(String dim, int rx, int rz, String ext) {
        return root.resolve(dim).resolve(rx + "," + rz + ext);
    }

    /** Must hold the monitor. */
    @Nullable
    private Region region(String dim, int rx, int rz, boolean create) {
        String k = key(dim, rx, rz);
        Region r = cache.get(k);
        if (r != null || !create) {
            return r;
        }
        RegionData data = null;
        Path dat = file(dim, rx, rz, ".dat");
        if (Files.isRegularFile(dat)) {
            try {
                data = RegionData.deserialize(Files.readAllBytes(dat));
            } catch (IOException ex) {
                WebLog.warn("Ignoring unreadable web map file " + dat + ": " + ex.getMessage());
            }
        }
        r = new Region(dim, rx, rz, data == null ? new RegionData() : data);
        cache.put(k, r);
        evict();
        return r;
    }

    /** Must hold the monitor. */
    private void evict() {
        while (cache.size() > maxCached) {
            var it = cache.entrySet().iterator();
            Region eldest = it.next().getValue();
            it.remove();
            if (eldest.dirty) {
                write(eldest);
            }
        }
    }

    private void write(Region r) {
        byte[] dat;
        byte[] png;
        synchronized (this) {
            if (!r.dirty) {
                return;
            }
            r.dirty = false;
            dat = r.data.serialize();
            if (r.png == null) {
                r.png = r.data.toPng();
            }
            png = r.png;
        }
        try {
            Path dir = root.resolve(r.dim);
            Files.createDirectories(dir);
            atomicWrite(file(r.dim, r.rx, r.rz, ".dat"), dat);
            atomicWrite(file(r.dim, r.rx, r.rz, ".png"), png);
        } catch (IOException ex) {
            WebLog.warn("Could not write web map tile " + r.dim + " " + r.rx + "," + r.rz + ": " + ex.getMessage());
        }
    }

    private static void atomicWrite(Path target, byte[] data) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, data);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
