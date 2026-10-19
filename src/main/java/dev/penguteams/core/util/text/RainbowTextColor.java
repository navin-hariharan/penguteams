package dev.penguteams.core.util.text;

import dev.penguteams.core.icon.Color4I;

/**
 * "pengu:rainbow" — a text colour that cycles through the hue wheel over time (about 6 seconds per
 * cycle). Uses wall-clock time so it needs no client classes.
 */
public final class RainbowTextColor extends CustomTextColor {
    public static final String NAME = "pengu:rainbow";
    private static final int STEPS = 256;
    private static int[] colors;

    public static final RainbowTextColor INSTANCE = new RainbowTextColor();

    private RainbowTextColor() {
        super(NAME);
    }

    private static int[] colors() {
        if (colors == null) {
            int[] c = new int[STEPS];
            for (int i = 0; i < STEPS; i++) {
                c[i] = Color4I.HSBtoRGB(i / (float) STEPS, 0.8F, 1F) & 0xFFFFFF;
            }
            colors = c;
        }
        return colors;
    }

    @Override
    public int getValue() {
        long ticks = System.currentTimeMillis() / 50L;
        return colors()[(int) ((ticks * 2L) % STEPS)];
    }
}
