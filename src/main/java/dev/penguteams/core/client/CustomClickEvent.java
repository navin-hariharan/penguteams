package dev.penguteams.core.client;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Posted on {@code NeoForge.EVENT_BUS} (client side) when a GUI click action names a custom id:
 * {@code "custom:<ns>:<path>"} or any {@code "<ns>:<path>"} with an unknown scheme (sidebar buttons,
 * text components, ...). Handle it by checking {@link #id()} and calling {@code setCanceled(true)}.
 */
public class CustomClickEvent extends Event implements ICancellableEvent {
    private final ResourceLocation id;

    public CustomClickEvent(ResourceLocation id) {
        this.id = id;
    }

    public ResourceLocation id() {
        return id;
    }

    /** Same as {@code setCanceled(true)}: marks the click as consumed. */
    public void setHandled() {
        setCanceled(true);
    }
}
