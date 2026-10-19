package dev.penguteams.core.math;

/**
 * Bit-flag and byte-packing helpers (big-endian).
 */
public final class Bits {
    private Bits() {
    }

    public static boolean getFlag(int flags, int flag) {
        return (flags & flag) != 0;
    }
}
