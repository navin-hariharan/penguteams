package dev.penguteams.claims.api.client;

import com.google.common.collect.ImmutableList;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import dev.penguteams.claims.api.client.waypoint.WaypointManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Client-side API, obtained with {@link dev.penguteams.claims.api.ClaimsAPI#clientApi()}.
 * Implemented by the client half of the module. Only use on the physical client.
 */
public interface ClaimsClientAPI {
    /** Waypoints of the dimension the map is currently showing, if the map data is loaded. */
    Optional<WaypointManager> getWaypointManager();

    Optional<WaypointManager> getWaypointManager(ResourceKey<Level> dimension);

    /** Ask for minimap icons to be rebuilt on the next client tick (they are refreshed periodically anyway). */
    void requestMinimapIconRefresh();

    /** Add a line of info under the minimap. Call during mod construction / client setup only. */
    void registerMinimapComponent(MinimapInfoComponent component);

    boolean isMinimapComponentEnabled(MinimapInfoComponent component);

    void setMinimapComponentEnabled(MinimapInfoComponent component, boolean enabled);

    /** All registered minimap components, in registration order. */
    ImmutableList<MinimapInfoComponent> getMinimapComponents();

    /** Current minimap font scale from the client config (used by {@link MinimapInfoComponent#computeLineHeight}). */
    default float getMinimapFontScale() {
        return 1F;
    }
}
