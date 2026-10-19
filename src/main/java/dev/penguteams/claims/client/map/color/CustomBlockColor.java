package dev.penguteams.claims.client.map.color;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;

/** A fixed opaque colour. */
public final class CustomBlockColor implements BlockColor {
    private final Color4I color;
    private final int rgb;

    public CustomBlockColor(Color4I color) {
        this.color = color.withAlpha(255);
        this.rgb = this.color.rgb() & 0xFFFFFF;
    }

    public CustomBlockColor(int rgb) {
        this(Color4I.rgb(rgb));
    }

    public Color4I getColor() {
        return color;
    }

    public int rgb() {
        return rgb;
    }

    @Override
    public Color4I getBlockColor(BlockAndTintGetter level, BlockPos pos) {
        return color;
    }

    @Override
    public String toString() {
        return String.format("#%06X", rgb);
    }
}
