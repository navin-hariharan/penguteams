package dev.penguteams.claims.api.client.waypoint;

import dev.penguteams.claims.api.client.icon.WaypointIcon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** A client-side waypoint (player-made or a death point). Setters return {@code this}. */
public interface Waypoint {
    ResourceKey<Level> getDimension();

    BlockPos getPos();

    boolean isHidden();

    Waypoint setHidden(boolean hidden);

    /** Raw name as typed; may be a translation key. */
    String getName();

    default Component getDisplayName() {
        return Component.translatable(getName());
    }

    Waypoint setName(String name);

    /** RGB colour. */
    int getColor();

    Waypoint setColor(int color);

    boolean isDeathpoint();

    /** Transient waypoints are not saved between sessions. */
    boolean isTransient();

    Waypoint setTransient(boolean isTransient);

    double getDistanceSq(Entity entity);

    WaypointIcon getMapIcon();
}
