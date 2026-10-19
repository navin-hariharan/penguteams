package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Row widget for a {@link ContextMenuItem}. */
public class ContextButton extends Button {
    public final ContextMenuItem item;
    private final boolean hasIcons;

    public ContextButton(Panel parent, ContextMenuItem item, boolean hasIcons) {
        super(parent, item.getTitle(), item.getIcon());
        this.item = item;
        this.hasIcons = hasIcons;
        setSize(parent.getGui().getTheme().getStringWidth(item.getTitle()) + (hasIcons ? 14 : 4), 12);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        item.addMouseOverText(list);
    }

    @Override
    public WidgetType getWidgetType() {
        if (!item.isClickable()) {
            return WidgetType.NORMAL;
        }
        return item.isEnabled() ? super.getWidgetType() : WidgetType.DISABLED;
    }

    @Override
    public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        item.drawIcon(graphics, theme, x, y, w, h);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        GuiHelper.setupDrawing();
        int textX = x + 2;
        if (hasIcons) {
            drawIcon(graphics, theme, x + 1, y + 2, 8, 8);
            textX = x + 11;
        }
        theme.drawString(graphics, getTitle(), textX, y + 2, theme.getContentColor(getWidgetType()), Theme.SHADOW);
    }

    @Override
    public void onClicked(MouseButton button) {
        if (item.isClickable()) {
            playClickSound();
        }
        if (item.getYesNoText().getString().isEmpty()) {
            item.onClicked(this, parent, button);
        } else {
            getGui().openYesNo(item.getYesNoText(), Component.empty(), () -> item.onClicked(this, parent, button));
        }
    }
}
