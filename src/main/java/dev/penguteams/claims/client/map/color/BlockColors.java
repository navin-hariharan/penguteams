package dev.penguteams.claims.client.map.color;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Named colour types usable as values in {@code penguteams_block_colors.json}: {@code ignored}, {@code grass},
 * {@code foliage}, {@code error}, {@code bop_rainbow}, or a {@code #RRGGBB} literal.
 */
public final class BlockColors {
    private static final Map<String, BlockColor> TYPES = new HashMap<>();

    public static final BlockColor ERROR = register("error", (level, pos) -> Color4I.RED);
    public static final BlockColor IGNORED = register("ignored", new BlockColor() {
        @Override
        public Color4I getBlockColor(BlockAndTintGetter level, BlockPos pos) {
            return Color4I.BLACK;
        }

        @Override
        public boolean isIgnored() {
            return true;
        }
    });
    public static final BlockColor GRASS = register("grass", (level, pos) -> darken(BiomeColors.getAverageGrassColor(level, pos)));
    public static final BlockColor FOLIAGE = register("foliage", (level, pos) -> darken(BiomeColors.getAverageFoliageColor(level, pos)));

    private BlockColors() {
    }

    private static Color4I darken(int rgb) {
        return Color4I.rgb(ColorUtils.tint(rgb, 0x000000, 50 / 255F));
    }

    public static BlockColor register(String type, BlockColor color) {
        TYPES.put(type, color);
        return color;
    }

    @Nullable
    public static BlockColor getFromType(String value) {
        String v = value.trim();
        if (v.startsWith("#")) {
            Color4I c = Color4I.fromString(v);
            return c.isEmpty() ? null : new CustomBlockColor(c);
        }
        return TYPES.get(v.toLowerCase(Locale.ROOT));
    }
}
