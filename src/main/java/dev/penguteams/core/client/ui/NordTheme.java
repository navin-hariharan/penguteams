package dev.penguteams.core.client.ui;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.PartIcon;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

/** The default theme: a flat dark palette based on the Nord colour scheme. */
public class NordTheme extends Theme {
    public static final Theme THEME = new NordTheme();

    private static final Color4I FRAME = Color4I.rgb(0x101010);
    private static final Icon BUTTON = PartIcon.wholeTexture(PenguTeams.MOD_ID + ":textures/core/gui/nord_button.png", 200, 20, 4);
    private static final Icon BUTTON_MOUSE_OVER = PartIcon.wholeTexture(PenguTeams.MOD_ID + ":textures/core/gui/nord_button_hovered.png", 200, 20, 4);
    private static final Icon BUTTON_DISABLED = PartIcon.wholeTexture(PenguTeams.MOD_ID + ":textures/core/gui/nord_button_disabled.png", 200, 20, 4);

    @Override
    public Color4I getContentColor(WidgetType type) {
        return switch (type) {
            case MOUSE_OVER -> NordColors.YELLOW;
            case DISABLED -> NordColors.POLAR_NIGHT_3;
            default -> NordColors.SNOW_STORM_0;
        };
    }

    @Override
    public void drawGui(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        GuiHelper.drawBorderedPanel(graphics, x - 1, y - 1, w + 2, h + 2, NordColors.POLAR_NIGHT_1, true);
        GuiHelper.drawHollowRect(graphics, x - 2, y - 2, w + 4, h + 4, FRAME, true);
    }

    @Override
    public void drawContextMenuBackground(GuiGraphics graphics, int x, int y, int w, int h) {
        NordColors.POLAR_NIGHT_1.draw(graphics, x, y, w, h);
        GuiHelper.drawHollowRect(graphics, x - 1, y - 1, w + 2, h + 2, FRAME, false);
    }

    @Override
    public void drawButton(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        (type == WidgetType.MOUSE_OVER ? BUTTON_MOUSE_OVER : type == WidgetType.DISABLED ? BUTTON_DISABLED : BUTTON).draw(graphics, x, y, w, h);
    }

    @Override
    public void drawWidget(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, NordColors.POLAR_NIGHT_2, true);
    }

    @Override
    public void drawSlot(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, type == WidgetType.NORMAL ? NordColors.POLAR_NIGHT_1 : NordColors.POLAR_NIGHT_3, false);
    }

    @Override
    public void drawTextBox(GuiGraphics graphics, int x, int y, int w, int h) {
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, NordColors.FROST_3, false);
    }

    @Override
    public void drawScrollBarBackground(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        NordColors.POLAR_NIGHT_1.draw(graphics, x, y, w, h);
        GuiHelper.drawRectWithShade(graphics, x, y, w, h, NordColors.POLAR_NIGHT_2, -16);
    }

    @Override
    public void drawScrollBar(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type, boolean vertical) {
        NordColors.FROST_3.withAlpha(type == WidgetType.MOUSE_OVER ? 170 : 128).draw(graphics, x + 2, y + 1, w - 4, h - 2);
        GuiHelper.drawRectWithShade(graphics, x + 2, y + 1, w - 4, h - 2, NordColors.FROST_3, 16);
    }

    @Override
    public void drawPanelBackground(GuiGraphics graphics, int x, int y, int w, int h) {
        NordColors.POLAR_NIGHT_2.draw(graphics, x, y, w, h);
    }
}
