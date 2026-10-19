package dev.penguteams.core.client.integration;

import dev.penguteams.core.client.sidebar.SidebarGroupGuiButton;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.forge.REIPluginClient;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;

import java.util.List;

/** REI client plugin (only loaded by REI): keeps REI's overlay clear of the sidebar. */
@REIPluginClient
public class REIIntegration implements REIClientPlugin {
    @Override
    public void registerExclusionZones(ExclusionZones zones) {
        zones.register(AbstractContainerScreen.class, screen -> {
            Rect2i a = SidebarGroupGuiButton.lastDrawnArea;
            return List.of(new Rectangle(a.getX(), a.getY(), a.getWidth(), a.getHeight()));
        });
    }
}
