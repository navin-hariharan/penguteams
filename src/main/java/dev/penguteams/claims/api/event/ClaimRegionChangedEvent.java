package dev.penguteams.claims.api.event;

import net.neoforged.bus.api.Event;

/**
 * Posted on {@code NeoForge.EVENT_BUS} (server thread) after a named claim was renamed or its settings changed,
 * or claims were merged or split. The argument is the server-side claim object (or null after a regroup).
 */
public class ClaimRegionChangedEvent extends Event {
    private final Object region;

    public ClaimRegionChangedEvent(Object region) {
        this.region = region;
    }

    public Object getRegion() {
        return region;
    }
}
