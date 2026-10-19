package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.net.PartialPackets;
import dev.penguteams.claims.net.RegionSyncKey;
import dev.penguteams.core.net.NetworkHelper;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Shares one region's scanned chunks with allies (relayed by the server). Payload, deflated: format version,
 * block id palette, biome id palette, then per chunk its position, age in ms and 256 column records (height,
 * water/light/local-biome, foliage, grass and water RGB, local block index). Palettes make the data independent of
 * each client's own index files.
 */
public final class SyncTXTask implements MapTask {
    static final int FORMAT = 1;

    private final MapRegion region;
    private final long now;

    public SyncTXTask(MapRegion region, long now) {
        this.region = region;
        this.now = now;
    }

    @Override
    public void runMapTask() {
        List<MapChunk> chunks = new ArrayList<>(region.getModifiedChunks());
        if (chunks.isEmpty()) {
            return;
        }
        MapRegionData data = region.getDataBlocking();
        MapManager manager = region.dimension.getManager();
        short[] height = data.height.clone();
        short[] wlb = data.waterLightAndBiome.clone();
        int[] foliage = data.foliage.clone();
        int[] grass = data.grass.clone();
        int[] water = data.water.clone();
        RegionSyncKey key = region.getSyncKey();
        ClaimsClientImpl.runOnMapThread(() -> {
            try {
                byte[] bytes = MapIOUtils.deflate(out -> encode(out, manager, chunks, height, wlb, foliage, grass, water));
                Minecraft.getInstance().execute(() -> PartialPackets.REGION_TX.write(key, bytes).forEach(NetworkHelper::sendToServer));
            } catch (Exception ex) {
                ClaimsModule.LOGGER.error("Could not share map region {}", region, ex);
            }
        });
    }

    private void encode(DataOutputStream out, MapManager manager, List<MapChunk> chunks, short[] height, short[] wlb,
                        int[] foliage, int[] grass, int[] water) throws IOException {
        Int2IntOpenHashMap blockLocal = new Int2IntOpenHashMap();
        Int2IntOpenHashMap biomeLocal = new Int2IntOpenHashMap();
        List<ResourceLocation> blocks = new ArrayList<>();
        List<ResourceLocation> biomes = new ArrayList<>();
        int n = chunks.size() * 256;
        int[] localBlock = new int[n];
        int[] localBiome = new int[n];
        int k = 0;
        for (MapChunk c : chunks) {
            for (int i = 0; i < 256; i++) {
                int idx = (c.getPos().x() * 16 + (i & 15)) + (c.getPos().z() * 16 + (i >> 4)) * 512;
                int b = ((foliage[idx] >>> 24) << 16) | ((grass[idx] >>> 24) << 8) | (water[idx] >>> 24);
                if (!blockLocal.containsKey(b)) {
                    blockLocal.put(b, blocks.size());
                    blocks.add(manager.getBlockId(b));
                }
                int bi = MapRegionData.biome(wlb[idx]);
                if (!biomeLocal.containsKey(bi)) {
                    biomeLocal.put(bi, biomes.size());
                    biomes.add(manager.getBiomeKey(bi).location());
                }
                localBlock[k] = blockLocal.get(b);
                localBiome[k] = biomeLocal.get(bi);
                k++;
            }
        }
        out.writeByte(FORMAT);
        out.writeInt(blocks.size());
        for (ResourceLocation id : blocks) {
            out.writeUTF(id.toString());
        }
        out.writeInt(biomes.size());
        for (ResourceLocation id : biomes) {
            out.writeUTF(id.toString());
        }
        out.writeShort(chunks.size());
        k = 0;
        for (MapChunk c : chunks) {
            out.writeByte(c.getPos().x());
            out.writeByte(c.getPos().z());
            out.writeLong(Math.max(0L, now - c.getModified()));
            for (int i = 0; i < 256; i++) {
                int idx = (c.getPos().x() * 16 + (i & 15)) + (c.getPos().z() * 16 + (i >> 4)) * 512;
                out.writeShort(height[idx]);
                out.writeShort((wlb[idx] & 0xF800) | (localBiome[k] & 0x7FF));
                out.writeInt(foliage[idx] & 0xFFFFFF);
                out.writeInt(grass[idx] & 0xFFFFFF);
                out.writeInt(water[idx] & 0xFFFFFF);
                out.writeInt(localBlock[k]);
                k++;
            }
        }
    }

    @Override
    public boolean cancelOtherTasks() {
        return true;
    }

    @Override
    public String toString() {
        return "SyncTXTask[" + region + "]";
    }
}
