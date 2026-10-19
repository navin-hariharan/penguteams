package dev.penguteams.web;

import dev.penguteams.web.map.ChunkSample;
import dev.penguteams.web.map.TileStore;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Feeds the {@link TileStore} from the game.
 * <ul>
 * <li>Chunk load: the position is queued and sampled later on the server thread, within a small time budget per
 * tick, so big loads (joins, teleports, generation) never cause lag spikes.</li>
 * <li>Chunk unload: the detached chunk is sampled on the map thread (nothing writes to it any more).</li>
 * <li>Every minute the chunks around online players are re-queued so long-loaded areas stay current.</li>
 * </ul>
 * Columns are coloured like vanilla maps: the top block with a non-empty map colour, water with its depth.
 */
public final class MapTileService {
    private static final long TICK_BUDGET_NANOS = 2_000_000L;
    private static final int MAX_PENDING = 50_000;
    private static final int REFRESH_TICKS = 1200;
    private static final int REFRESH_RADIUS = 5;

    private record Pending(ResourceKey<Level> dim, long pos) {
    }

    private final TileStore store;
    private final Queue<Pending> queue = new ConcurrentLinkedQueue<>();
    private final Set<Pending> queued = ConcurrentHashMap.newKeySet();
    private int tick;

    public MapTileService(TileStore store) {
        this.store = store;
    }

    public TileStore store() {
        return store;
    }

    /** ChunkEvent.Load (any thread). */
    public void onChunkLoad(ServerLevel level, ChunkAccess chunk) {
        if (chunk instanceof LevelChunk) {
            enqueue(level.dimension(), chunk.getPos().toLong());
        }
    }

    /** ChunkEvent.Unload (server thread). */
    public void onChunkUnload(ServerLevel level, ChunkAccess chunk) {
        if (chunk instanceof LevelChunk lc) {
            String dim = level.dimension().location().toString();
            boolean ceiling = level.dimensionType().hasCeiling();
            int minY = level.getMinBuildHeight();
            store.submitTask(() -> store.submit(dim, sample(lc, ceiling, minY)));
        }
    }

    private void enqueue(ResourceKey<Level> dim, long pos) {
        if (queued.size() >= MAX_PENDING) {
            return;
        }
        Pending p = new Pending(dim, pos);
        if (queued.add(p)) {
            queue.add(p);
        }
    }

    /** ServerTickEvent.Post: samples queued chunks within the per-tick budget. */
    public void onServerTick(MinecraftServer server) {
        if (++tick % REFRESH_TICKS == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                ChunkPos c = p.chunkPosition();
                for (int dx = -REFRESH_RADIUS; dx <= REFRESH_RADIUS; dx++) {
                    for (int dz = -REFRESH_RADIUS; dz <= REFRESH_RADIUS; dz++) {
                        enqueue(p.level().dimension(), ChunkPos.asLong(c.x + dx, c.z + dz));
                    }
                }
            }
        }
        if (queue.isEmpty() || store.isBusy()) {
            return;
        }
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        int done = 0;
        while (done < 64 && System.nanoTime() < deadline) {
            Pending p = queue.poll();
            if (p == null) {
                break;
            }
            queued.remove(p);
            ServerLevel level = server.getLevel(p.dim);
            if (level == null) {
                continue;
            }
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(p.pos), ChunkPos.getZ(p.pos));
            if (chunk == null) {
                continue;
            }
            store.submit(p.dim.location().toString(), sample(chunk, level.dimensionType().hasCeiling(), level.getMinBuildHeight()));
            done++;
        }
    }

    public void clear() {
        queue.clear();
        queued.clear();
    }

    /** Reads the 256 surface columns of a chunk. Uses the chunk itself as block getter (safe for detached chunks). */
    static ChunkSample sample(LevelChunk chunk, boolean ceiling, int minY) {
        ChunkPos cp = chunk.getPos();
        ChunkSample s = ChunkSample.empty(cp.x, cp.z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int bx = cp.getMinBlockX() + x;
                int bz = cp.getMinBlockZ() + z;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                if (y < minY) {
                    continue;
                }
                if (ceiling) {
                    // look below the roof (nether-like dimensions): first air gap, then the floor below it
                    boolean air = false;
                    y--; // the heightmap points at the air above the roof; start on the roof itself
                    while (y > minY) {
                        if (chunk.getBlockState(pos.set(bx, y, bz)).isAir()) {
                            air = true;
                            break;
                        }
                        y--;
                    }
                    if (!air) {
                        continue;
                    }
                }
                MapColor color = MapColor.NONE;
                while (y >= minY) {
                    BlockState state = chunk.getBlockState(pos.set(bx, y, bz));
                    try {
                        color = state.getMapColor(chunk, pos);
                    } catch (RuntimeException ex) {
                        color = MapColor.NONE;
                    }
                    if (color != MapColor.NONE) {
                        break;
                    }
                    y--;
                }
                if (color == MapColor.NONE || y < minY) {
                    continue;
                }
                int depth = 0;
                if (color == MapColor.WATER) {
                    int yy = y;
                    while (yy >= minY && depth < 64 && !chunk.getBlockState(pos.set(bx, yy, bz)).getFluidState().isEmpty()) {
                        depth++;
                        yy--;
                    }
                    depth = Math.max(1, depth);
                }
                s.set(x, z, color.col, y, depth);
            }
        }
        return s;
    }
}
