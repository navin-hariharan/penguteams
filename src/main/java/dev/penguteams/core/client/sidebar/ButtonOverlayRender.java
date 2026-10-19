package dev.penguteams.core.client.sidebar;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Extra drawing on top of a sidebar button; the pose is translated to the button's top-left corner. */
@FunctionalInterface
public interface ButtonOverlayRender {
    void render(GuiGraphics graphics, Font font, int buttonSize);
}
