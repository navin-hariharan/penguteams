package dev.penguteams.core.client.integration;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;
import dev.penguteams.core.client.CoreClient;
import dev.penguteams.core.client.sidebar.SidebarGroupGuiButton;
import net.minecraft.client.renderer.Rect2i;

/** EMI plugin (only loaded by EMI): keeps EMI's overlay clear of the sidebar. */
@EmiEntrypoint
public class EMIIntegration implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        registry.addGenericExclusionArea((screen, consumer) -> {
            if (CoreClient.areButtonsVisible(screen)) {
                Rect2i a = SidebarGroupGuiButton.lastDrawnArea;
                consumer.accept(new Bounds(a.getX(), a.getY(), a.getWidth(), a.getHeight()));
            }
        });
    }
}
