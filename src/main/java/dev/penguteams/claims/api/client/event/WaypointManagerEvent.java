package dev.penguteams.claims.api.client.event;

import dev.penguteams.claims.api.client.waypoint.WaypointManager;
import net.neoforged.bus.api.Event;

/** Client: events about waypoint managers, posted on {@code NeoForge.EVENT_BUS}. */
public abstract class WaypointManagerEvent extends Event {
    private final WaypointManager manager;

    protected WaypointManagerEvent(WaypointManager manager) {
        this.manager = manager;
    }

    public WaypointManager getManager() {
        return manager;
    }

    /** The manager became available: right after the client player enters a dimension (including login). */
    public static class Available extends WaypointManagerEvent {
        public Available(WaypointManager manager) {
            super(manager);
        }
    }
}
