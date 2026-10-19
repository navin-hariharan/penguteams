package dev.penguteams.core.icon;

/**
 * A colour whose channels can be changed in place; handy for per-frame tweaks in rendering code.
 */
public class MutableColor4I extends Color4I {
    public MutableColor4I(int r, int g, int b, int a) {
        super(r, g, b, a);
    }

    @Override
    public MutableColor4I copy() {
        return new MutableColor4I(redi(), greeni(), bluei(), alphai());
    }

    @Override
    public boolean isMutable() {
        return true;
    }

    @Override
    public MutableColor4I mutable() {
        return this;
    }

    @Override
    public Color4I withAlpha(int a) {
        return rgba(redi(), greeni(), bluei(), a);
    }

    public MutableColor4I set(int r, int g, int b, int a) {
        red = r & 255;
        green = g & 255;
        blue = b & 255;
        alpha = a & 255;
        return this;
    }

    public MutableColor4I set(Color4I col, int a) {
        return set(col.redi(), col.greeni(), col.bluei(), a);
    }

    public MutableColor4I set(Color4I col) {
        return set(col, col.alphai());
    }

    public MutableColor4I set(int rgb, int a) {
        return set(rgb >> 16, rgb >> 8, rgb, a);
    }

    public MutableColor4I set(int argb) {
        return set(argb, argb >>> 24);
    }

    public MutableColor4I setAlpha(int a) {
        alpha = a & 255;
        return this;
    }

    /** Adds {@code b} (0..255 scale) to every channel, clamped. */
    public MutableColor4I addBrightness(int b) {
        return set(clamp(redi() + b), clamp(greeni() + b), clamp(bluei() + b), alphai());
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    @Override
    public boolean equals(Object o) {
        return o == this;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }

    /** Mutable counterpart of the empty colour: ignores all writes. */
    static final class None extends MutableColor4I {
        None() {
            super(255, 255, 255, 255);
        }

        @Override
        public MutableColor4I set(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public MutableColor4I setAlpha(int a) {
            return this;
        }

        @Override
        public boolean isEmpty() {
            return true;
        }

        @Override
        public String toString() {
            return "";
        }
    }
}
