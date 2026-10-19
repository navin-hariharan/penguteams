package dev.penguteams.claims.client.map.color;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Integer colour helpers used by the map renderer (RGB in the low 24 bits unless noted) and the generated palettes
 * for the topography, light and reduced-colour map modes.
 */
public final class ColorUtils {
    private static volatile int[] reducedPalette;
    private static final ConcurrentHashMap<Integer, Integer> REDUCED_CACHE = new ConcurrentHashMap<>();
    private static final int[] LAND_STOPS = {0x1E5B2A, 0x3F8A3A, 0x8FB04E, 0xD9C872, 0xB8874B, 0x7E5A3C, 0x9A9A9A, 0xF4F4F4};
    private static final int[] WATER_STOPS = {0x0A1A4A, 0x163F86, 0x2D6FC0, 0x67A9E4};

    private ColorUtils() {
    }

    /** ARGB to the ABGR layout used by {@link com.mojang.blaze3d.platform.NativeImage}. */
    public static int convertToNative(int argb) {
        return (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
    }

    /** Blends {@code tint} over {@code rgb} with the given opacity (0..1). */
    public static int tint(int rgb, int tint, float alpha) {
        if (alpha <= 0F) {
            return rgb & 0xFFFFFF;
        }
        if (alpha >= 1F) {
            return tint & 0xFFFFFF;
        }
        float ia = 1F - alpha;
        int r = (int) (((rgb >> 16) & 0xFF) * ia + ((tint >> 16) & 0xFF) * alpha);
        int g = (int) (((rgb >> 8) & 0xFF) * ia + ((tint >> 8) & 0xFF) * alpha);
        int b = (int) ((rgb & 0xFF) * ia + (tint & 0xFF) * alpha);
        return (r << 16) | (g << 8) | b;
    }

    /** Component-wise multiplication of two RGB colours. */
    public static int multiply(int a, int b) {
        int r = ((a >> 16) & 0xFF) * ((b >> 16) & 0xFF) / 255;
        int g = ((a >> 8) & 0xFF) * ((b >> 8) & 0xFF) / 255;
        int bl = (a & 0xFF) * (b & 0xFF) / 255;
        return (r << 16) | (g << 8) | bl;
    }

    /** Adds {@code f} (in 0..1 units) to each channel. */
    public static int addBrightness(int rgb, float f) {
        int d = (int) (f * 255F);
        int r = Mth.clamp(((rgb >> 16) & 0xFF) + d, 0, 255);
        int g = Mth.clamp(((rgb >> 8) & 0xFF) + d, 0, 255);
        int b = Mth.clamp((rgb & 0xFF) + d, 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    public static Color4I addBrightness(Color4I c, float f) {
        return Color4I.rgb(addBrightness(c.rgb(), f));
    }

    public static int desaturate(int rgb, float saturation, float[] hsb) {
        Color4I.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
        return Color4I.HSBtoRGB(hsb[0], hsb[1] * saturation, hsb[2]) & 0xFFFFFF;
    }

    private static int gradient(int[] stops, float t) {
        float p = Mth.clamp(t, 0F, 1F) * (stops.length - 1);
        int i = Math.min((int) p, stops.length - 2);
        return tint(stops[i], stops[i + 1], p - i);
    }

    /**
     * Topography colour for a surface height: land runs from dark green at the bottom of the world to snow at the
     * top, water from deep to shallow blue; every 16 blocks gets a slightly darker contour line.
     */
    public static int topography(int y, int minY, int maxY, boolean water) {
        float t = (y - minY) / (float) Math.max(1, maxY - minY);
        int c;
        if (water) {
            c = gradient(WATER_STOPS, Mth.clamp((y - minY) / (float) Math.max(1, 64 - minY), 0F, 1F));
        } else {
            c = gradient(LAND_STOPS, t);
        }
        if (Math.floorMod(y, 16) == 0) {
            c = tint(c, 0x000000, 0.18F);
        }
        return c;
    }

    /** Colour of a block light level for the light-source map mode: black (unlit) through orange to warm white. */
    public static int lightSource(int light) {
        float t = Mth.clamp(light, 0, 15) / 15F;
        int r = (int) (255 * Math.min(1F, t * 1.6F));
        int g = (int) (255 * Mth.clamp(t * 1.4F - 0.3F, 0F, 1F));
        int b = (int) (230 * Mth.clamp(t * 2F - 1.2F, 0F, 1F));
        return (r << 16) | (g << 8) | b;
    }

    /** Overlay used by the night map mode: deep blue in darkness, warm light near light sources. */
    public static int nightTint(int light) {
        return tint(0x0B1030, 0xFFD590, Mth.clamp(light, 0, 15) / 15F);
    }

    /** Snaps a colour to the nearest of the vanilla map item colours (all four shades). */
    public static int reduce(int rgb) {
        int[] palette = reducedPalette;
        if (palette == null) {
            palette = buildReducedPalette();
            reducedPalette = palette;
        }
        int[] p = palette;
        return REDUCED_CACHE.computeIfAbsent(rgb & 0xFFFFFF, c -> {
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            int best = 0;
            long bestDist = Long.MAX_VALUE;
            for (int col : p) {
                long dr = r - ((col >> 16) & 0xFF), dg = g - ((col >> 8) & 0xFF), db = b - (col & 0xFF);
                long d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
                if (d < bestDist) {
                    bestDist = d;
                    best = col;
                }
            }
            return best;
        });
    }

    private static int[] buildReducedPalette() {
        int[] shades = {180, 220, 255, 135};
        List<Integer> out = new ArrayList<>();
        for (int id = 1; id < 64; id++) {
            MapColor mc = MapColor.byId(id);
            if (mc == MapColor.NONE || mc.col == 0) {
                continue;
            }
            for (int s : shades) {
                int r = ((mc.col >> 16) & 0xFF) * s / 255;
                int g = ((mc.col >> 8) & 0xFF) * s / 255;
                int b = (mc.col & 0xFF) * s / 255;
                out.add((r << 16) | (g << 8) | b);
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }
}
