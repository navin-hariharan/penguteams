package dev.penguteams.claims.util;

import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.property.PrivacyMode;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Cross-claim checks for "environmental" block changes: pistons, flowing fluids and fire spread. A change that
 * crosses from one team's territory (or the wilderness) into another team's claim is blocked unless the target
 * claim's block edit mode is public.
 */
public final class ClaimBoundaryHelper {
    private ClaimBoundaryHelper() {
    }

    private static boolean active(BooleanSetting setting) {
        return setting.get() && !ClaimsWorldConfig.DISABLE_PROTECTION.get() && ClaimedChunkManagerImpl.getInstance() != null;
    }

    @FunctionalInterface
    private interface BooleanSetting {
        boolean get();
    }

    /** True if moving something from a place claimed by {@code src} into {@code dst} must be blocked. */
    public static boolean crossesProtectedBorder(@Nullable ClaimedChunk src, @Nullable ClaimedChunk dst) {
        if (dst == null || src == dst) {
            return false;
        }
        UUID srcTeam = src == null ? Util.NIL_UUID : src.getTeamData().getTeam().getTeamId();
        UUID dstTeam = dst.getTeamData().getTeam().getTeamId();
        return !srcTeam.equals(dstTeam) && dst.getTeamData().getTeam().getProperty(ChunkProperties.BLOCK_EDIT_MODE) != PrivacyMode.PUBLIC;
    }

    private static boolean sameChunk(BlockPos a, BlockPos b) {
        return (a.getX() >> 4) == (b.getX() >> 4) && (a.getZ() >> 4) == (b.getZ() >> 4);
    }

    // ---------------------------------------------------------------- fire

    public static boolean shouldPreventFireSpread(LevelReader levelReader, BlockPos fromPos, BlockPos toPos) {
        if (!active(ClaimsWorldConfig.FIRE_SPREAD_PROTECTION::get) || sameChunk(fromPos, toPos) || !(levelReader instanceof Level level)) {
            return false;
        }
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        ClaimedChunk dst = mgr.getChunk(new ChunkDimPos(level, toPos));
        if (dst == null) {
            return false;
        }
        return crossesProtectedBorder(mgr.getChunk(new ChunkDimPos(level, fromPos)), dst);
    }

    // ---------------------------------------------------------------- fluids

    /** Removes spread directions that would carry the fluid across a protected claim border. */
    public static void applyFluidSpreadRestrictions(Level level, BlockPos pos, Map<Direction, FluidState> spread) {
        if (spread.isEmpty() || !active(ClaimsWorldConfig.FLOWING_FLUID_PROTECTION::get)) {
            return;
        }
        int lx = pos.getX() & 15;
        int lz = pos.getZ() & 15;
        if (lx != 0 && lx != 15 && lz != 0 && lz != 15) {
            return;
        }
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        ClaimedChunk src = mgr.getChunk(new ChunkDimPos(level, pos));
        if (lx == 0) {
            checkDir(mgr, level, pos, src, Direction.WEST, spread);
        } else if (lx == 15) {
            checkDir(mgr, level, pos, src, Direction.EAST, spread);
        }
        if (lz == 0) {
            checkDir(mgr, level, pos, src, Direction.NORTH, spread);
        } else if (lz == 15) {
            checkDir(mgr, level, pos, src, Direction.SOUTH, spread);
        }
    }

    private static void checkDir(ClaimedChunkManagerImpl mgr, Level level, BlockPos pos, @Nullable ClaimedChunk src, Direction dir, Map<Direction, FluidState> spread) {
        if (spread.containsKey(dir) && crossesProtectedBorder(src, mgr.getChunk(new ChunkDimPos(level, pos.relative(dir))))) {
            spread.remove(dir);
        }
    }

    // ---------------------------------------------------------------- pistons

    public static boolean shouldPreventPistonMovement(Level level, BlockPos pistonPos, PistonStructureResolver resolver) {
        if (level.isClientSide() || !active(ClaimsWorldConfig.PISTON_PROTECTION::get)) {
            return false;
        }
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        ClaimedChunk src = mgr.getChunk(new ChunkDimPos(level, pistonPos));
        Direction dir = resolver.getPushDirection();
        for (BlockPos pos : resolver.getToPush()) {
            if (crossesProtectedBorder(src, mgr.getChunk(new ChunkDimPos(level, pos)))) {
                return true;
            }
            BlockPos dest = pos.relative(dir);
            if (!sameChunk(pos, dest) && crossesProtectedBorder(src, mgr.getChunk(new ChunkDimPos(level, dest)))) {
                return true;
            }
        }
        for (BlockPos pos : resolver.getToDestroy()) {
            if (crossesProtectedBorder(src, mgr.getChunk(new ChunkDimPos(level, pos)))) {
                return true;
            }
        }
        return false;
    }
}
