package dev.penguteams.claims.api.event;

import dev.penguteams.claims.api.ChunkTeamData;
import net.neoforged.bus.api.Event;

/**
 * Posted on {@code NeoForge.EVENT_BUS} (server thread) after the trust list of a team's claims changed: an entry
 * was added, changed or removed, by a command, the web panel, the API or automatically (for example when a
 * trusted player joins the team, or the team is deleted). Not posted while data is loaded from disk.
 * <p>
 * The team may be about to be deleted when this fires; listeners should only read from it.
 */
public class TrustChangedEvent extends Event {
    private final ChunkTeamData data;

    public TrustChangedEvent(ChunkTeamData data) {
        this.data = data;
    }

    public ChunkTeamData getTeamData() {
        return data;
    }
}
