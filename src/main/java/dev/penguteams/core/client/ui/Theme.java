package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.PartIcon;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.Bits;
import dev.penguteams.PenguTeams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Visual style used to draw widgets. {@link ThemeManager} hands out the active one (Nord).
 * String drawing flags: {@link #DARK}, {@link #SHADOW}, {@link #CENTERED}, {@link #UNICODE},
 * {@link #MOUSE_OVER}, {@link #CENTERED_V} (the last is honoured by {@code TextField}).
 */
public class Theme {
    public static final int DARK = 1;
    public static final int SHADOW = 2;
    public static final int CENTERED = 4;
    public static final int UNICODE = 8;
    public static final int MOUSE_OVER = 16;
    public static final int CENTERED_V = 32;

    /** Toggled with F3+B inside toolkit screens: outlines every widget. */
    public static boolean renderDebugBoxes = false;

    private static final Color4I CONTENT_MOUSE_OVER = Color4I.rgb(0xFFFFA0);
    private static final Color4I CONTENT_DISABLED = Color4I.rgb(0xA0A0A0);

    private static final Icon PANEL = PartIcon.wholeTexture(PenguTeams.MOD_ID + ":textures/core/gui/background.png", 16, 16, 4);
    private static final Icon PANEL_MOUSE_OVER = PANEL.withTint(Color4I.rgb(0xB0B8DC));
    private static final Icon BUTTON = PartIcon.wholeTexture("minecraft:textures/gui/sprites/widget/button.png", 200, 20, 4);
    private static final Icon BUTTON_MOUSE_OVER = PartIcon.wholeTexture("minecraft:textures/gui/sprites/widget/button_highlighted.png", 200, 20, 4);
    private static final Icon BUTTON_DISABLED = PartIcon.wholeTexture("minecraft:textures/gui/sprites/widget/button_disabled.png", 200, 20, 4);
    private static final Icon SCROLLER = PartIcon.wholeTexture("minecraft:textures/gui/sprites/widget/slider_handle.png", 8, 20, 2);
    private static final Icon SCROLLER_MOUSE_OVER = PartIcon.wholeTexture("minecraft:textures/gui/sprites/widget/slider_handle_highlighted.png", 8, 20, 2);

    public Color4I getContentColor(WidgetType type) {
        return switch (type) {
            case MOUSE_OVER -> CONTENT_MOUSE_OVER;
            case DISABLED -> CONTENT_DISABLED;
            default -> Color4I.WHITE;
        };
    }

    /** Window/panel frame (drawn 3px outside the given rectangle). */
    public void drawGui(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        (type == WidgetType.MOUSE_OVER ? PANEL_MOUSE_OVER : PANEL).draw(graphics, x - 3, y - 3, w + 6, h + 6);
    }

    public void drawWidget(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        Color4I base = type == WidgetType.DISABLED ? Color4I.rgb(0x2A2A2A) : type == WidgetType.MOUSE_OVER ? Color4I.rgb(0x5A5A6E) : Color4I.rgb(0x46464F);
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, base, true);
    }

    public void drawSlot(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, Color4I.rgb(0x8B8B8B), false);
        if (type == WidgetType.MOUSE_OVER) {
            Color4I.WHITE.withAlpha(33).draw(graphics, x, y, w, h);
        }
    }

    public void drawButton(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        (type == WidgetType.MOUSE_OVER ? BUTTON_MOUSE_OVER : type == WidgetType.DISABLED ? BUTTON_DISABLED : BUTTON).draw(graphics, x, y, w, h);
    }

    public void drawScrollBarBackground(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type) {
        drawSlot(graphics, x, y, w, h, WidgetType.NORMAL);
        if (type == WidgetType.DISABLED) {
            Color4I.BLACK.withAlpha(100).draw(graphics, x, y, w, h);
        }
    }

    public void drawScrollBar(GuiGraphics graphics, int x, int y, int w, int h, WidgetType type, boolean vertical) {
        (type == WidgetType.MOUSE_OVER ? SCROLLER_MOUSE_OVER : SCROLLER).draw(graphics, x + 1, y + 1, w - 2, h - 2);
    }

    public void drawTextBox(GuiGraphics graphics, int x, int y, int w, int h) {
        GuiHelper.drawBorderedPanel(graphics, x, y, w, h, Color4I.rgb(0x202020), false);
    }

    public void drawPanelBackground(GuiGraphics graphics, int x, int y, int w, int h) {
        Color4I.rgb(0x8B8B8B).draw(graphics, x, y, w, h);
    }

    public void drawContextMenuBackground(GuiGraphics graphics, int x, int y, int w, int h) {
        drawGui(graphics, x, y, w, h, WidgetType.NORMAL);
        Color4I.BLACK.withAlpha(90).draw(graphics, x, y, w, h);
    }

    public Font getFont() {
        return Minecraft.getInstance().font;
    }

    public final int getStringWidth(FormattedText text) {
        return text == Component.EMPTY ? 0 : getFont().width(text);
    }

    public final int getStringWidth(FormattedCharSequence text) {
        return text == FormattedCharSequence.EMPTY ? 0 : getFont().width(text);
    }

    public final int getStringWidth(String text) {
        return text.isEmpty() ? 0 : getFont().width(text);
    }

    public final int getFontHeight() {
        return getFont().lineHeight;
    }

    public final String trimStringToWidth(String text, int width) {
        return text.isEmpty() || width <= 0 ? "" : getFont().plainSubstrByWidth(text, width, false);
    }

    public final FormattedText trimStringToWidth(FormattedText text, int width) {
        return getFont().substrByWidth(text, Math.max(0, width));
    }

    public final List<FormattedText> listFormattedStringToWidth(FormattedText text, int width) {
        if (width <= 0 || text == Component.EMPTY) {
            return Collections.emptyList();
        }
        return getFont().getSplitter().splitLines(text, width, Style.EMPTY);
    }

    /**
     * Draws a String, Component, FormattedText or FormattedCharSequence. Returns the x after the text.
     */
    public final int drawString(GuiGraphics graphics, @Nullable Object text, int x, int y, Color4I color, int flags) {
        if (text == null || color.isEmpty() || text == Component.EMPTY || text == FormattedCharSequence.EMPTY || (text instanceof String s && s.isEmpty())) {
            return x;
        }
        boolean shadow = Bits.getFlag(flags, SHADOW);
        boolean centered = Bits.getFlag(flags, CENTERED);
        int result;
        if (text instanceof FormattedCharSequence seq) {
            int dx = centered ? x - getStringWidth(seq) / 2 : x;
            result = graphics.drawString(getFont(), seq, dx, y, color.rgba(), shadow);
        } else if (text instanceof Component c) {
            int dx = centered ? x - getStringWidth(c) / 2 : x;
            result = graphics.drawString(getFont(), c, dx, y, color.rgba(), shadow);
        } else if (text instanceof FormattedText ft) {
            return drawString(graphics, Language.getInstance().getVisualOrder(ft), x, y, color, flags);
        } else {
            String s = String.valueOf(text);
            int dx = centered ? x - getStringWidth(s) / 2 : x;
            result = graphics.drawString(getFont(), s, dx, y, color.rgba(), shadow);
        }
        GuiHelper.setupDrawing();
        return result;
    }

    public final int drawString(GuiGraphics graphics, @Nullable Object text, int x, int y, int flags) {
        return drawString(graphics, text, x, y, getContentColor(WidgetType.mouseOver(Bits.getFlag(flags, MOUSE_OVER))), flags);
    }

    public final int drawString(GuiGraphics graphics, @Nullable Object text, int x, int y) {
        return drawString(graphics, text, x, y, getContentColor(WidgetType.NORMAL), 0);
    }
}
