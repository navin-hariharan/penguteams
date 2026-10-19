package dev.penguteams.claims.client.map;

import dev.penguteams.claims.util.HeightUtils;
import dev.penguteams.core.math.XZ;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * Scans the columns of one loaded chunk (all 256, or the given subset after block updates) into its region's map
 * data. Runs on the map thread.
 */
public final class ChunkUpdateTask implements MapTask {
    private static final int[] ALL = new int[256];
    private static volatile long lastDurationNanos;

    static {
        for (int i = 0; i < 256; i++) {
            ALL[i] = i;
        }
    }

    @Nullable
    private final MapManager manager;
    private final Level level;
    private final ChunkAccess chunk;
    private final int[] columns;
    private final long created;

    public ChunkUpdateTask(@Nullable MapManager manager, Level level, ChunkAccess chunk) {
        this(manager, level, chunk, ALL);
    }

    /** {@code columns} are {@code x + z * 16} indices within the chunk. */
    public ChunkUpdateTask(@Nullable MapManager manager, Level level, ChunkAccess chunk, int[] columns) {
        this.manager = manager;
        this.level = level;
        this.chunk = chunk;
        this.columns = columns;
        this.created = System.currentTimeMillis();
    }

    /** Waits (up to 30 s after creation) for the map manager when the task was queued before login data arrived. */
    @Nullable
    private MapManager awaitManager() {
        MapManager m = manager;
        while (m == null) {
            m = MapManager.getInstance().orElse(null);
            if (m == null) {
                if (System.currentTimeMillis() - created >= 30000L) {
                    return null;
                }
                try {
                    Thread.sleep(1L);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        return m;
    }

    public static long getLastDurationNanos() {
        return lastDurationNanos;
    }

    @Override
    public void runMapTask() {
        MapManager m = awaitManager();
        if (m == null || m.isInvalid()) {
            return;
        }
        long start = System.nanoTime();
        int cx = chunk.getPos().x;
        int cz = chunk.getPos().z;
        MapRegion region = m.getDimension(level.dimension()).getRegion(XZ.regionFromChunk(cx, cz));
        MapRegionData data = region.getDataBlocking();
        MapChunk mapChunk = data.getChunk(XZ.of(cx, cz));
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int baseX = cx << 4;
        int baseZ = cz << 4;
        boolean upgrade = mapChunk.getVersion() != MapChunk.VERSION;
        boolean changed = upgrade;
        if (upgrade) {
            mapChunk.setVersion(MapChunk.VERSION);
        }
        for (int column : columns) {
            int lx = column & 15;
            int lz = (column >> 4) & 15;
            int wx = baseX + lx;
            int wz = baseZ + lz;
            pos.set(wx, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz) + 2, wz);
            int waterY = Mth.clamp(HeightUtils.getHeight(level, chunk, pos), Short.MIN_VALUE, Short.MAX_VALUE);
            int height = Mth.clamp(pos.getY(), Short.MIN_VALUE, Short.MAX_VALUE);
            BlockState state = chunk.getBlockState(pos);
            int index = MapRegionData.index(wx, wz);

            int oldWlb = data.waterLightAndBiome[index] & 0xFFFF;
            int oldBlock = data.getBlockIndex(index);
            int oldHeight = data.height[index];

            boolean water = waterY != HeightUtils.UNKNOWN;
            pos.setY(water ? waterY : height);
            int light = level.getBrightness(LightLayer.BLOCK, pos);
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            int blockIndex = m.getBlockColorIndex(blockId);
            Biome biome = chunk.getNoiseBiome(wx >> 2, pos.getY() >> 2, wz >> 2).value();
            int biomeIndex = m.getBiomeColorIndex(biomes, biome);
            int wlb = MapRegionData.packWaterLightAndBiome(water, light, biomeIndex) & 0xFFFF;

            if (upgrade || oldHeight != height) {
                data.height[index] = (short) height;
                changed = true;
            }
            if (upgrade || oldWlb != wlb) {
                data.waterLightAndBiome[index] = (short) wlb;
                if (upgrade || (oldWlb & 0x7FF) != biomeIndex) {
                    data.foliage[index] = (data.foliage[index] & 0xFF000000) | (BiomeColors.FOLIAGE_COLOR_RESOLVER.getColor(biome, wx, wz) & 0xFFFFFF);
                    data.grass[index] = (data.grass[index] & 0xFF000000) | (BiomeColors.GRASS_COLOR_RESOLVER.getColor(biome, wx, wz) & 0xFFFFFF);
                    data.water[index] = (data.water[index] & 0xFF000000) | (BiomeColors.WATER_COLOR_RESOLVER.getColor(biome, wx, wz) & 0xFFFFFF);
                }
                changed = true;
            }
            if (upgrade || oldBlock != blockIndex) {
                data.setBlockIndex(index, blockIndex);
                changed = true;
            }
        }
        if (changed) {
            mapChunk.forceUpdate();
        }
        lastDurationNanos = System.nanoTime() - start;
    }

    @Override
    public String toString() {
        return "ChunkUpdateTask[" + chunk.getPos() + "]";
    }
}
