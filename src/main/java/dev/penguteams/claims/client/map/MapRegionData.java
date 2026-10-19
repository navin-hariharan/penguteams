package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.util.HeightUtils;
import dev.penguteams.core.math.XZ;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Raw per-block map data of one 512x512 region, stored as {@code <region>.zip}: {@code chunks.dat} plus five PNG
 * layers. {@code height} is the top block Y; {@code waterLightAndBiome} packs water flag (bit 15), block light
 * (bits 11-14) and biome index (bits 0-10). The three colour layers keep the tinted RGB in their low 24 bits and one
 * byte of the 24-bit block index in their top byte (foliage: bits 16-23, grass: 8-15, water: 0-7).
 */
public final class MapRegionData {
    public static final int SIZE = 512;
    private static final int FILE_VERSION = 3;

    public final MapRegion region;
    public final short[] height = new short[SIZE * SIZE];
    public final short[] waterLightAndBiome = new short[SIZE * SIZE];
    public final int[] foliage = new int[SIZE * SIZE];
    public final int[] grass = new int[SIZE * SIZE];
    public final int[] water = new int[SIZE * SIZE];

    public MapRegionData(MapRegion region) {
        this.region = region;
        Arrays.fill(height, (short) HeightUtils.UNKNOWN);
    }

    public static int index(int x, int z) {
        return (x & 511) + (z & 511) * SIZE;
    }

    public int getBlockIndex(int index) {
        return combineBlockIndex(foliage[index], grass[index], water[index]);
    }

    private static int combineBlockIndex(int f, int g, int w) {
        return ((f >>> 24) << 16) | ((g >>> 24) << 8) | (w >>> 24);
    }

    public void setBlockIndex(int index, int block) {
        foliage[index] = (foliage[index] & 0xFFFFFF) | (((block >> 16) & 0xFF) << 24);
        grass[index] = (grass[index] & 0xFFFFFF) | (((block >> 8) & 0xFF) << 24);
        water[index] = (water[index] & 0xFFFFFF) | ((block & 0xFF) << 24);
    }

    public static boolean hasWater(short wlb) {
        return (wlb & 0x8000) != 0;
    }

    public static int light(short wlb) {
        return (wlb >> 11) & 15;
    }

    public static int biome(short wlb) {
        return wlb & 0x7FF;
    }

    public static short packWaterLightAndBiome(boolean water, int light, int biome) {
        return (short) ((water ? 0x8000 : 0) | ((light & 15) << 11) | (biome & 0x7FF));
    }

    public MapChunk getChunk(XZ pos) {
        return region.getChunkForAbsoluteChunkPos(pos);
    }

    private Path file() {
        return region.dimension.directory.resolve(region.pos.toRegionString() + ".zip");
    }

    public void read() throws IOException {
        Path file = file();
        if (!Files.isReadable(file)) {
            return;
        }
        BufferedImage data = null, fol = null, gr = null, wat = null, blocks = null;
        int version = 0;
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(file)); ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                switch (entry.getName()) {
                    case "chunks.dat" -> version = readChunks(new DataInputStream(zip));
                    case "data.png" -> data = ImageIO.read(zip);
                    case "foliage.png" -> fol = ImageIO.read(zip);
                    case "grass.png" -> gr = ImageIO.read(zip);
                    case "water.png" -> wat = ImageIO.read(zip);
                    case "blocks.png" -> blocks = ImageIO.read(zip);
                    default -> ClaimsModule.LOGGER.debug("Ignoring unknown entry {} in {}", entry.getName(), file);
                }
            }
        }
        if (data == null || fol == null || gr == null || wat == null || blocks == null) {
            ClaimsModule.LOGGER.warn("Map region file {} is incomplete, ignoring its image data", file);
            return;
        }
        int[] dataPx = data.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        int[] folPx = fol.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        int[] grPx = gr.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        int[] watPx = wat.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        int[] blockPx = blocks.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
        boolean upgraded = false;
        for (int i = 0; i < SIZE * SIZE; i++) {
            short h = (short) (dataPx[i] >>> 16);
            if (version < 3 && h == 0) {
                // old files used 0 for "never scanned"
                h = (short) HeightUtils.UNKNOWN;
                upgraded = true;
            }
            height[i] = h;
            waterLightAndBiome[i] = (short) (dataPx[i] & 0xFFFF);
            foliage[i] = folPx[i];
            grass[i] = grPx[i];
            water[i] = watPx[i];
            setBlockIndex(i, blockPx[i] & 0xFFFFFF);
        }
        if (upgraded) {
            region.markDirty();
        }
    }

    private int readChunks(DataInputStream in) throws IOException {
        in.readByte();
        int version = in.readByte();
        int count = in.readShort() & 0xFFFF;
        for (int i = 0; i < count; i++) {
            int chunkVersion = version >= 2 ? in.readByte() : 0;
            int x = in.readByte();
            int z = in.readByte();
            long modified = in.readLong();
            MapChunk chunk = region.loadChunkEntry(XZ.of(x & 31, z & 31));
            chunk.setVersion(chunkVersion);
            chunk.setModified(modified);
        }
        return version;
    }

    /** Snapshots the arrays and writes the zip on the map thread. Regions without scanned chunks are not written. */
    public void write() {
        Collection<MapChunk> chunks = region.getModifiedChunks();
        if (chunks.isEmpty()) {
            return;
        }
        short[] h = height.clone();
        short[] wlb = waterLightAndBiome.clone();
        int[] f = foliage.clone();
        int[] g = grass.clone();
        int[] w = water.clone();
        Path file = file();
        ClaimsClientImpl.runOnMapThread(() -> {
            try {
                MapIOUtils.writeAtomically(file, encode(chunks, h, wlb, f, g, w));
            } catch (Exception ex) {
                ClaimsModule.LOGGER.error("Could not write map region {} of {}", region, region.dimension, ex);
            }
        });
    }

    private static byte[] encode(Collection<MapChunk> chunks, short[] h, short[] wlb, int[] f, int[] g, int[] w) throws IOException {
        int n = SIZE * SIZE;
        int[] dataPx = new int[n], folPx = new int[n], grPx = new int[n], watPx = new int[n], blockPx = new int[n];
        for (int i = 0; i < n; i++) {
            dataPx[i] = ((h[i] & 0xFFFF) << 16) | (wlb[i] & 0xFFFF);
            folPx[i] = 0xFF000000 | (f[i] & 0xFFFFFF);
            grPx[i] = 0xFF000000 | (g[i] & 0xFFFFFF);
            watPx[i] = 0xFF000000 | (w[i] & 0xFFFFFF);
            blockPx[i] = 0xFF000000 | combineBlockIndex(f[i], g[i], w[i]);
        }
        Map<String, BufferedImage> images = new LinkedHashMap<>();
        images.put("data.png", image(dataPx, BufferedImage.TYPE_INT_ARGB));
        images.put("foliage.png", image(folPx, BufferedImage.TYPE_INT_RGB));
        images.put("grass.png", image(grPx, BufferedImage.TYPE_INT_RGB));
        images.put("water.png", image(watPx, BufferedImage.TYPE_INT_RGB));
        images.put("blocks.png", image(blockPx, BufferedImage.TYPE_INT_RGB));

        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 20);
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("chunks.dat"));
            DataOutputStream out = new DataOutputStream(zip);
            out.writeByte(0);
            out.writeByte(FILE_VERSION);
            out.writeShort(chunks.size());
            for (MapChunk c : chunks) {
                c.writeData(out);
            }
            out.flush();
            zip.closeEntry();
            for (Map.Entry<String, BufferedImage> e : images.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                ImageIO.write(e.getValue(), "PNG", zip);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static BufferedImage image(int[] px, int type) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, type);
        img.setRGB(0, 0, SIZE, SIZE, px, 0, SIZE);
        return img;
    }
}
