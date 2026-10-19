package dev.penguteams.core.client;

import dev.penguteams.core.client.sidebar.SidebarButtonManager;
import net.minecraft.resources.ResourceLocation;

/** Client halves of the core module's S2C payloads (only reached on the physical client). */
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    public static void sidebarVisibility(ResourceLocation id, boolean visible) {
        SidebarButtonManager.INSTANCE.getButton(id).ifPresent(b -> b.setForceHidden(!visible));
    }
}
