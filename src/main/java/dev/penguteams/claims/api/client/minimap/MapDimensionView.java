package dev.penguteams.claims.api.client.minimap;

import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.Team;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Read-only view of the client's map data for one dimension, handed to minimap components.
 */
public interface MapDimensionView {
    ResourceKey<Level> dimension();

    /** Owner of the chunk at the given chunk coordinates as known to the client map, if claimed and visible. */
    Optional<Team> getChunkOwner(XZ chunkPos);
}
