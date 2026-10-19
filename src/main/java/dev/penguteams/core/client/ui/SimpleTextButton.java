package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.util.PositionedIngredient;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

import java.util.Optional;
import java.util.function.Consumer;

/** A themed button showing an optional icon followed by its title. Auto-sized to the text, 20 high. */
public abstract class SimpleTextButton extends Button {
    public SimpleTextButton(Panel parent, Component text, Icon icon) {
        super(parent, text, icon);
        setWidth(preferredWidth(parent.getGui().getTheme()));
        setHeight(20);
    }

    public static SimpleTextButton create(Panel parent, Component text, Icon icon, Consumer<MouseButton> callback, Component... tooltip) {
        return new SimpleTextButton(parent, text, icon) {
            @Override
            public void onClicked(MouseButton button) {
                callback.accept(button);
            }

            @Override
            public void addMouseOverText(TooltipList list) {
                for (Component c : tooltip) {
                    list.add(c);
                }
            }
        };
    }

    public static SimpleTextButton accept(Panel parent, Consumer<MouseButton> callback, Component... tooltip) {
        return create(parent, Component.translatable("gui.accept"), Icons.ACCEPT, callback, tooltip);
    }

    public static SimpleTextButton cancel(Panel parent, Consumer<MouseButton> callback, Component... tooltip) {
        return create(parent, Component.translatable("gui.cancel"), Icons.CANCEL, callback, tooltip);
    }

    protected int preferredWidth(Theme theme) {
        return theme.getStringWidth(getTitle()) + (hasIcon() ? 28 : 8);
    }

    @Override
    public SimpleTextButton setTitle(Component text) {
        super.setTitle(text);
        setWidth(preferredWidth(getGui().getTheme()));
        return this;
    }

    public boolean renderTitleInCenter() {
        return false;
    }

    public boolean hasIcon() {
        return !icon.isEmpty();
    }

    @Override
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        return PositionedIngredient.of(icon.getIngredient(), this);
    }

    /** Shows the full title only when it had to be truncated. */
    @Override
    public void addMouseOverText(TooltipList list) {
        if (preferredWidth(getGui().getTheme()) > width) {
            list.add(getTitle());
        }
    }

    protected void drawTitleAndIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h, int iconSizeThreshold, Color4I textColor, int flags) {
        int s = h >= iconSizeThreshold ? 16 : 8;
        int off = (h - s) / 2;
        FormattedText text = getTitle();
        int textY = y + (h - theme.getFontHeight() + 1) / 2;
        int avail = w - (hasIcon() ? off + s : 0) - 6;
        int tw = theme.getStringWidth(text);
        if (tw > avail) {
            text = theme.trimStringToWidth(text, avail);
            tw = avail;
        }
        int textX = x + (renderTitleInCenter() ? (avail - tw + 6) / 2 : 4);
        if (hasIcon()) {
            drawIcon(graphics, theme, x + off, y + off, s, s);
            textX += off + s;
        }
        theme.drawString(graphics, text, textX, textY, textColor, flags);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        drawBackground(graphics, theme, x, y, w, h);
        drawTitleAndIcon(graphics, theme, x, y, w, h, 16, theme.getContentColor(getWidgetType()), Theme.SHADOW);
    }
}
