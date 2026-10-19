package dev.penguteams.claims.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.OptionalInt;

/**
 * Lets other mods tell the map scanner (and server-side height lookups such as teleport-from-map) the lowest Y it
 * should consider at a position, e.g. to skip a fake bedrock floor. Register via {@link dev.penguteams.claims.api.event.CustomMinYEvent}.
 */
@FunctionalInterface
public interface LevelMinYCalculator {
    /** @return a min Y, or empty to let the next calculator (or the level's min build height) decide */
    OptionalInt getLevelMinY(Level level, BlockPos pos);
}
