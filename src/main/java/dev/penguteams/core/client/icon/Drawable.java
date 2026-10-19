package dev.penguteams.core.client.icon;

import net.minecraft.client.gui.GuiGraphics;

/** Anything that can paint itself into a GUI rectangle. */
public interface Drawable {
    void draw(GuiGraphics graphics, int x, int y, int w, int h);

    /** Like {@link #draw} but without animation/overlays (e.g. no item count). */
    default void drawStatic(GuiGraphics graphics, int x, int y, int w, int h) {
        draw(graphics, x, y, w, h);
    }

    /** Draws into a 1x1 unit square centred on the origin (used by in-world renderers). */
    default void draw3D(GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().scale(1F / 16F, 1F / 16F, 1F);
        draw(graphics, -8, -8, 16, 16);
        graphics.pose().popPose();
    }
}
