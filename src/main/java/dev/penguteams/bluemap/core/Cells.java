package dev.penguteams.bluemap.core;

/** Packs chunk coordinates into one {@code long} (x in the high half, z in the low half). */
public final class Cells {
    private Cells() {
    }

    public static long pack(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    public static int x(long cell) {
        return (int) (cell >> 32);
    }

    public static int z(long cell) {
        return (int) cell;
    }
}
