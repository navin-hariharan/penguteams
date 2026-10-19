package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.property.TeamProperty;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Consumer;

/**
 * Posted (both sides) whenever the set of team properties is needed: each time a team object is
 * constructed and when commands parse/suggest property ids. Listeners add their properties:
 * <pre>NeoForge.EVENT_BUS.addListener((TeamCollectPropertiesEvent e) -&gt; e.add(MY_PROPERTY));</pre>
 * Must be registered before teams are loaded (mod construction / common setup).
 */
public class TeamCollectPropertiesEvent extends Event {
    private final Consumer<TeamProperty<?>> callback;

    public TeamCollectPropertiesEvent(Consumer<TeamProperty<?>> callback) {
        this.callback = callback;
    }

    public void add(TeamProperty<?> property) {
        callback.accept(property);
    }

    /** Posts a new event and feeds every added property to {@code callback}. */
    public static void post(Consumer<TeamProperty<?>> callback) {
        NeoForge.EVENT_BUS.post(new TeamCollectPropertiesEvent(callback));
    }
}
