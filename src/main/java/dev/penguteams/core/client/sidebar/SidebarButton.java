package dev.penguteams.core.client.sidebar;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** The part of a sidebar button other mods may customise (see {@link SidebarButtonCreatedEvent}). */
public interface SidebarButton {
    ResourceLocation getId();

    /** The button is shown only while all conditions hold. */
    void addVisibilityCondition(BooleanSupplier condition);

    void addOverlayRender(ButtonOverlayRender renderer);

    /** Replaces the default tooltip lines. */
    void setTooltipOverride(Supplier<List<Component>> tooltipOverride);
}
