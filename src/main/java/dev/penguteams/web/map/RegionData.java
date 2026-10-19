package dev.penguteams.web.map;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Map data of one 512×512 block region (32×32 chunks): per column base colour, height and water depth.
 * Rendering applies map-style shading: land is lit by comparing each column with the one to its north,
 * water is darkened with depth, both with a light checkerboard dither (like held maps at scale 1:1).
 */
public final class RegionData {
    public static final int SIZE = 512;
    private static final int MAGIC = 0x4654574D; // "FTWM"
    private static final int VERSION = 1;

    /** Brightness factors (out of 255) for darker, normal and brighter shades. */
    static final int LOW = 180;
    static final int NORMAL = 220;
    static final int HIGH = 255;

    private final int[] colors = new int[SIZE * SIZE];
    private final short[] heights = new short[SIZE * SIZE];
    private final byte[] depths = new byte[SIZE * SIZE];
    private int knownChunks = 0;
    private final boolean[] chunkKnown = new boolean[32 * 32];

    /** Copies a chunk sample into this region; chunk coordinates are absolute. */
    public void put(ChunkSample s) {
        int lx = s.chunkX() & 31;
        int lz = s.chunkZ() & 31;
        for (int z = 0; z < 16; z++) {
            int row = (lz * 16 + z) * SIZE + lx * 16;
            for (int x = 0; x < 16; x++) {
                int src = z * 16 + x;
                int c = s.colors()[src];
                if (c == 0) {
                    continue; // keep older knowledge of unknown columns
                }
                colors[row + x] = c;
                heights[row + x] = s.heights()[src];
                depths[row + x] = s.waterDepth()[src];
            }
        }
        int ci = lz * 32 + lx;
        if (!chunkKnown[ci] && !s.isEmpty()) {
            chunkKnown[ci] = true;
            knownChunks++;
        }
    }

    public boolean isEmpty() {
        return knownChunks == 0;
    }

    public int knownChunks() {
        return knownChunks;
    }

    /** Renders the region as {@code 0xAARRGGBB} pixels; unknown columns are fully transparent. */
    public int[] render() {
        int[] out = new int[SIZE * SIZE];
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int i = z * SIZE + x;
                int c = colors[i];
                if (c == 0) {
                    continue;
                }
                int checker = (x + z) & 1;
                int factor;
                int depth = depths[i];
                if (depth > 0) {
                    double f = depth * 0.1 + checker * 0.2;
                    factor = f < 0.5 ? HIGH : f > 0.9 ? LOW : NORMAL;
                } else {
                    int north = z > 0 && colors[i - SIZE] != 0 ? heights[i - SIZE] : heights[i];
                    double d = (heights[i] - north) * 4.0 / 5.0 + (checker - 0.5) * 0.4;
                    factor = d > 0.6 ? HIGH : d < -0.6 ? LOW : NORMAL;
                }
                int r = ((c >> 16) & 0xFF) * factor / 255;
                int g = ((c >> 8) & 0xFF) * factor / 255;
                int b = (c & 0xFF) * factor / 255;
                out[i] = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }
        return out;
    }

    public byte[] toPng() {
        return PngCodec.encode(SIZE, SIZE, render());
    }

    // ---------------------------------------------------------------- persistence (.dat)

    public byte[] serialize() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream head = new DataOutputStream(bytes);
            head.writeInt(MAGIC);
            head.writeInt(VERSION);
            try (DataOutputStream d = new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(bytes), 1 << 16))) {
                for (boolean k : chunkKnown) {
                    d.writeBoolean(k);
                }
                for (int i = 0; i < colors.length; i++) {
                    d.writeInt(colors[i]);
                    d.writeShort(heights[i]);
                    d.writeByte(depths[i]);
                }
            }
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static RegionData deserialize(byte[] data) throws IOException {
        DataInputStream head = new DataInputStream(new ByteArrayInputStream(data));
        if (head.readInt() != MAGIC || head.readInt() != VERSION) {
            throw new IOException("not a web map region file");
        }
        RegionData r = new RegionData();
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(new InflaterInputStream(head), 1 << 16))) {
            for (int i = 0; i < r.chunkKnown.length; i++) {
                r.chunkKnown[i] = d.readBoolean();
                if (r.chunkKnown[i]) {
                    r.knownChunks++;
                }
            }
            for (int i = 0; i < r.colors.length; i++) {
                r.colors[i] = d.readInt();
                r.heights[i] = d.readShort();
                r.depths[i] = d.readByte();
            }
        }
        return r;
    }
}
