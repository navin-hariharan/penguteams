package dev.penguteams.claims.client.map;

import dev.penguteams.core.config.NameMap;

import java.util.Arrays;

/**
 * Averaging of biome tints (grass / foliage / water) over a roughly circular neighbourhood of the given radius.
 * Larger kernels look smoother but cost more render time.
 */
public enum BiomeBlendMode {
    NONE(0),
    BLEND_3X3(1),
    BLEND_5X5(2),
    BLEND_7X7(3),
    BLEND_9X9(4),
    BLEND_11X11(5),
    BLEND_13X13(6),
    BLEND_15X15(7);

    public static final NameMap<BiomeBlendMode> NAME_MAP = NameMap.of(BLEND_5X5, values()).baseNameKey("penguteams.claims.biome_blend").create();

    private final int radius;
    private final int[] offsetX;
    private final int[] offsetZ;

    BiomeBlendMode(int radius) {
        this.radius = radius;
        int side = radius * 2 + 1;
        int[] ox = new int[side * side];
        int[] oz = new int[side * side];
        int n = 0;
        double limit = (radius + 0.45D) * (radius + 0.45D);
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx * dx + dz * dz <= limit) {
                    ox[n] = dx;
                    oz[n] = dz;
                    n++;
                }
            }
        }
        offsetX = Arrays.copyOf(ox, n);
        offsetZ = Arrays.copyOf(oz, n);
    }

    public int getBlendRadius() {
        return radius;
    }

    /**
     * Averages the RGB values around {@code (x, z)} in a padded colour grid ({@code grid[x + radius][z + radius]} is
     * the pixel itself). Zero entries (unknown) are skipped. Returns 0xRRGGBB.
     */
    public int blend(int[][] grid, int x, int z) {
        int cx = x + radius;
        int cz = z + radius;
        if (radius == 0) {
            return grid[cx][cz] & 0xFFFFFF;
        }
        int r = 0, g = 0, b = 0, count = 0;
        for (int i = 0; i < offsetX.length; i++) {
            int c = grid[cx + offsetX[i]][cz + offsetZ[i]] & 0xFFFFFF;
            if (c != 0) {
                r += (c >> 16) & 0xFF;
                g += (c >> 8) & 0xFF;
                b += c & 0xFF;
                count++;
            }
        }
        if (count == 0) {
            return grid[cx][cz] & 0xFFFFFF;
        }
        return ((r / count) << 16) | ((g / count) << 8) | (b / count);
    }
}
