package dev.penguteams.core.client.sidebar;

import net.neoforged.bus.api.Event;

/**
 * Posted on {@code NeoForge.EVENT_BUS} (client) for every sidebar button each time the button
 * definitions are (re)loaded from resource packs.
 */
public class SidebarButtonCreatedEvent extends Event {
    private final RegisteredSidebarButton button;

    public SidebarButtonCreatedEvent(RegisteredSidebarButton button) {
        this.button = button;
    }

    public RegisteredSidebarButton getButton() {
        return button;
    }
}
