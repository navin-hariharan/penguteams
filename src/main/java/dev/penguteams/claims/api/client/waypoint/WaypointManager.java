package dev.penguteams.claims.api.client.waypoint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

import java.util.Collection;
import java.util.Optional;

/** The waypoints of one dimension. */
public interface WaypointManager {
    /** Adds a saved waypoint (no duplicate is added when one already exists at {@code pos}). */
    Waypoint addWaypointAt(BlockPos pos, String name);

    /** Like {@link #addWaypointAt} but forgotten on dimension change / logout. Add it from {@code WaypointManagerEvent.Available}. */
    Waypoint addTransientWaypointAt(BlockPos pos, String name);

    boolean removeWaypointAt(BlockPos pos);

    boolean removeWaypoint(Waypoint waypoint);

    /** Unmodifiable view (the waypoints themselves may be edited). */
    Collection<Waypoint> getAllWaypoints();

    Optional<? extends Waypoint> getNearestDeathpoint(Player player);
}
