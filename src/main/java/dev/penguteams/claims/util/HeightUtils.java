package dev.penguteams.claims.util;

import dev.penguteams.claims.CustomMinYRegistryImpl;
import dev.penguteams.claims.client.ClaimsClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Column scanning shared by the client map and server-side teleport-from-map. */
public final class HeightUtils {
    /** Marker for "no height known". */
    public static final int UNKNOWN = Short.MIN_VALUE + 1;

    private HeightUtils() {
    }

    public static boolean isWater(@Nullable BlockState state) {
        return state != null && (state.getBlock() == Blocks.WATER || state.getFluidState().getType().isSame(Fluids.WATER));
    }

    /** On the client, blocks the map ignores (air, plants...) are skipped; the server counts every block. */
    public static boolean skipBlock(Level level, BlockState state) {
        return level.isClientSide() && (state.isAir() || ClaimsClientHooks.skipBlockForMapHeight(state));
    }

    /**
     * Scans down from {@code pos.getY()} and leaves {@code pos} at the first solid (non-skipped, non-water) block,
     * or sets its Y to {@link #UNKNOWN} if none was found.
     *
     * @return the Y of the top water block above the solid block, or {@link #UNKNOWN} if there was no water
     */
    public static int getHeight(Level level, @Nullable ChunkAccess chunk, BlockPos.MutableBlockPos pos) {
        if (chunk == null) {
            return UNKNOWN;
        }
        int minY = CustomMinYRegistryImpl.getInstance(level.isClientSide()).getMinYAt(level, pos);
        int bottom = Mth.clamp(minY, chunk.getMinBuildHeight(), chunk.getMaxBuildHeight());
        int top = pos.getY();
        boolean ceiling = level.dimensionType().hasCeiling();
        int waterY = UNKNOWN;
        int y = top;
        while (y >= bottom) {
            pos.setY(y);
            BlockState state = chunk.getBlockState(pos);
            if (ceiling && (y == top || state.getBlock() == Blocks.BEDROCK)) {
                // skip down through the roof until we reach open space again
                boolean foundGap = false;
                while (y > bottom) {
                    pos.setY(y);
                    state = chunk.getBlockState(pos);
                    if (skipBlock(level, state)) {
                        foundGap = true;
                        break;
                    }
                    y--;
                }
                if (foundGap) {
                    y--;
                    continue;
                }
            }
            boolean water = isWater(state);
            if (water && waterY == UNKNOWN) {
                waterY = y;
            }
            if (!water && !skipBlock(level, state)) {
                return waterY;
            }
            y--;
        }
        pos.setY(UNKNOWN);
        return UNKNOWN;
    }
}
