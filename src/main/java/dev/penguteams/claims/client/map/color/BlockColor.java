package dev.penguteams.claims.client.map.color;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;

/** How a block is coloured on the map. */
@FunctionalInterface
public interface BlockColor {
    Color4I getBlockColor(BlockAndTintGetter level, BlockPos pos);

    /** Ignored blocks are see-through for the height scan (the block below is mapped instead). */
    default boolean isIgnored() {
        return false;
    }
}
