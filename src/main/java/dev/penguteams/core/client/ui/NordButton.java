package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Flat Nord-coloured text button, 16 high. */
public abstract class NordButton extends SimpleTextButton {
    public NordButton(Panel parent, Component text, Icon icon) {
        super(parent, text, icon);
        setHeight(16);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        (isMouseOver() ? NordColors.POLAR_NIGHT_4 : NordColors.POLAR_NIGHT_2).draw(graphics, x, y, w, h);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        drawBackground(graphics, theme, x, y, w, h);
        drawTitleAndIcon(graphics, theme, x, y, w, h, 20, isMouseOver() ? NordColors.SNOW_STORM_3 : NordColors.SNOW_STORM_1, 0);
    }
}
