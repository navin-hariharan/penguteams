package dev.penguteams.web.map;

/**
 * The map data of one 16×16 chunk, index {@code z * 16 + x}: base colour {@code 0xRRGGBB} with bit 24 set when
 * known (0 = unknown column), surface height and water depth (0 = not water).
 */
public record ChunkSample(int chunkX, int chunkZ, int[] colors, short[] heights, byte[] waterDepth) {
    public static final int KNOWN = 0x01000000;

    public ChunkSample {
        if (colors.length != 256 || heights.length != 256 || waterDepth.length != 256) {
            throw new IllegalArgumentException("chunk samples need 256 columns");
        }
    }

    public static ChunkSample empty(int chunkX, int chunkZ) {
        return new ChunkSample(chunkX, chunkZ, new int[256], new short[256], new byte[256]);
    }

    public void set(int x, int z, int rgb, int height, int depth) {
        int i = (z & 15) * 16 + (x & 15);
        colors[i] = KNOWN | (rgb & 0xFFFFFF);
        heights[i] = (short) height;
        waterDepth[i] = (byte) Math.min(127, Math.max(0, depth));
    }

    public boolean isEmpty() {
        for (int c : colors) {
            if (c != 0) {
                return false;
            }
        }
        return true;
    }
}
