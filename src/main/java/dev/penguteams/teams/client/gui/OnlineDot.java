package dev.penguteams.teams.client.gui;

import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** Small green "online" marker drawn at the top-right corner of a face icon. */
final class OnlineDot {
    private OnlineDot() {
    }

    static void draw(GuiGraphics graphics, int x, int y, int w) {
        graphics.pose().pushPose();
        graphics.pose().translate(x + w - 1.5F, y - 0.5F, 0F);
        Color4I.GREEN.draw(graphics, 0, 0, 2, 2);
        graphics.pose().popPose();
    }
}
