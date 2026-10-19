package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.net.RegionSyncKey;
import dev.penguteams.core.math.XZ;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;

/** Imports a region shared by an ally (format of {@link SyncTXTask}); only chunks newer than ours are taken. */
public final class SyncRXTask implements MapTask {
    private static final int MAX_PALETTE = 1 << 20;

    private final RegionSyncKey key;
    private final byte[] bytes;
    private final long now = System.currentTimeMillis();

    public SyncRXTask(RegionSyncKey key, byte[] bytes) {
        this.key = key;
        this.bytes = bytes;
    }

    @Override
    public void runMapTask() {
        MapManager manager = MapManager.getInstance().orElse(null);
        if (manager == null) {
            return;
        }
        MapRegion region = manager.getDimension(key.dim()).getRegion(XZ.of(key.x(), key.z()));
        ClaimsClientImpl.runOnMapThread(() -> {
            try {
                apply(manager, region);
            } catch (Exception ex) {
                ClaimsModule.LOGGER.warn("Ignoring bad shared map data for {}: {}", key, ex.toString());
            }
        });
    }

    private void apply(MapManager manager, MapRegion region) throws Exception {
        MapRegionData data = region.getDataBlocking();
        boolean changed = false;
        try (DataInputStream in = MapIOUtils.inflate(new ByteArrayInputStream(bytes))) {
            if (in.readByte() != SyncTXTask.FORMAT) {
                return;
            }
            int nb = in.readInt();
            if (nb < 0 || nb > MAX_PALETTE) {
                throw new IllegalArgumentException("bad block palette");
            }
            int[] blocks = new int[nb];
            for (int i = 0; i < nb; i++) {
                ResourceLocation id = ResourceLocation.tryParse(in.readUTF());
                blocks[i] = id == null ? 0 : manager.getBlockColorIndex(id);
            }
            int nbi = in.readInt();
            if (nbi < 0 || nbi > MAX_PALETTE) {
                throw new IllegalArgumentException("bad biome palette");
            }
            int[] biomes = new int[nbi];
            for (int i = 0; i < nbi; i++) {
                ResourceLocation id = ResourceLocation.tryParse(in.readUTF());
                biomes[i] = id == null ? 0 : manager.getBiomeColorIndex(ResourceKey.create(Registries.BIOME, id));
            }
            int chunks = in.readShort() & 0xFFFF;
            short[] h = new short[256], w = new short[256];
            int[] f = new int[256], g = new int[256], wa = new int[256], b = new int[256];
            for (int c = 0; c < chunks; c++) {
                int cx = in.readByte() & 31;
                int cz = in.readByte() & 31;
                long modified = now - in.readLong();
                for (int i = 0; i < 256; i++) {
                    h[i] = in.readShort();
                    w[i] = in.readShort();
                    f[i] = in.readInt();
                    g[i] = in.readInt();
                    wa[i] = in.readInt();
                    b[i] = in.readInt();
                }
                MapChunk chunk = region.getChunkForAbsoluteChunkPos(XZ.of(cx, cz));
                if (modified <= chunk.getModified()) {
                    continue;
                }
                synchronized (manager.lock) {
                    for (int i = 0; i < 256; i++) {
                        int idx = (cx * 16 + (i & 15)) + (cz * 16 + (i >> 4)) * 512;
                        int localBiome = w[i] & 0x7FF;
                        int localBlock = b[i];
                        data.height[idx] = h[i];
                        data.waterLightAndBiome[idx] = (short) ((w[i] & 0xF800) | (localBiome < biomes.length ? biomes[localBiome] : 0));
                        data.foliage[idx] = (data.foliage[idx] & 0xFF000000) | (f[i] & 0xFFFFFF);
                        data.grass[idx] = (data.grass[idx] & 0xFF000000) | (g[i] & 0xFFFFFF);
                        data.water[idx] = (data.water[idx] & 0xFF000000) | (wa[i] & 0xFFFFFF);
                        data.setBlockIndex(idx, localBlock >= 0 && localBlock < blocks.length ? blocks[localBlock] : 0);
                    }
                }
                chunk.setVersion(MapChunk.VERSION);
                chunk.setModified(modified);
                changed = true;
            }
        }
        if (changed) {
            region.update(true);
        }
    }

    @Override
    public boolean cancelOtherTasks() {
        return true;
    }
}
