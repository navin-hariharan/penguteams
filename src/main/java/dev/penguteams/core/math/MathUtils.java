package dev.penguteams.core.math;

import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * Assorted numeric helpers.
 */
public final class MathUtils {
    public static final Random RAND = new Random();

    private MathUtils() {
    }

    public static double sq(double v) {
        return v * v;
    }

    public static double sqrt(double v) {
        return v == 0D ? 0D : Math.sqrt(v);
    }

    public static double distSq(double x1, double y1, double z1, double x2, double y2, double z2) {
        return sq(x2 - x1) + sq(y2 - y1) + sq(z2 - z1);
    }

    public static double dist(double x1, double y1, double z1, double x2, double y2, double z2) {
        return sqrt(distSq(x1, y1, z1, x2, y2, z2));
    }

    public static double distSq(double x1, double y1, double x2, double y2) {
        return sq(x2 - x1) + sq(y2 - y1);
    }

    public static double dist(double x1, double y1, double x2, double y2) {
        return sqrt(distSq(x1, y1, x2, y2));
    }

    /** Block coordinate → chunk coordinate. */
    public static int chunk(int i) {
        return i >> 4;
    }

    public static int chunk(double d) {
        return chunk((int) Math.floor(d));
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    public static Vec3 lerp(double x1, double y1, double z1, double x2, double y2, double z2, double t) {
        return new Vec3(lerp(x1, x2, t), lerp(y1, y2, t), lerp(z1, z2, t));
    }

    public static Vec3 lerp(Vec3 a, Vec3 b, double t) {
        return lerp(a.x, a.y, a.z, b.x, b.y, b.z, t);
    }

    /** Re-maps {@code value} from range [min1, max1] to [min2, max2]. */
    public static double map(double min1, double max1, double min2, double max2, double value) {
        return lerp(min2, max2, (value - min1) / (max1 - min1));
    }

    /** Non-negative modulo. */
    public static double mod(double i, double n) {
        double r = i % n;
        return r < 0 ? r + n : r;
    }

    public static int mod(int i, int n) {
        int r = i % n;
        return r < 0 ? r + n : r;
    }

    public static long clamp(long v, long min, long max) {
        return v < min ? min : Math.min(v, max);
    }
}
