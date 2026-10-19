package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.util.PositionedIngredient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Optional;

/** A clickable widget with a title (tooltip) and an icon. Default size 16x16. */
public abstract class Button extends Widget {
    protected Component title;
    protected Icon icon;
    private boolean forceButtonSize;

    public Button(Panel parent, Component title, Icon icon) {
        super(parent);
        setSize(16, 16);
        this.title = title;
        this.icon = icon;
    }

    public Button(Panel parent) {
        this(parent, Component.empty(), Icon.empty());
    }

    @Override
    public Component getTitle() {
        return title;
    }

    public Button setTitle(Component title) {
        this.title = title;
        return this;
    }

    public Icon getIcon() {
        return icon;
    }

    public Button setIcon(Icon icon) {
        this.icon = icon;
        return this;
    }

    /** Draw the icon at 16x16 (or 8x8 if the button is shorter) centred, instead of stretched. */
    public Button setForceButtonSize(boolean force) {
        forceButtonSize = force;
        return this;
    }

    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawButton(graphics, x, y, w, h, getWidgetType());
    }

    public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        icon.draw(graphics, x, y, w, h);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        GuiHelper.setupDrawing();
        drawBackground(graphics, theme, x, y, w, h);
        if (forceButtonSize) {
            int s = h >= 16 ? 16 : 8;
            drawIcon(graphics, theme, x + (w - s) / 2, y + (h - s) / 2, s, s);
        } else {
            drawIcon(graphics, theme, x, y, w, h);
        }
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (!isMouseOver()) {
            return false;
        }
        if (getWidgetType() != WidgetType.DISABLED) {
            onClicked(button);
        }
        return true;
    }

    public abstract void onClicked(MouseButton button);

    @Override
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        return PositionedIngredient.of(icon.getIngredient(), this, true);
    }

    @Override
    public CursorType getCursor() {
        return CursorType.HAND;
    }
}
