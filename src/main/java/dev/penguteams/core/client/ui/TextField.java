package dev.penguteams.core.client.ui;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.Bits;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Read-only (wrapped) text label. The widget sizes itself to the text: width up to {@link #maxWidth},
 * height = lines x {@link #textSpacing}. Honours {@link Theme#CENTERED}, {@link Theme#CENTERED_V},
 * {@link Theme#SHADOW} and {@link Theme#MOUSE_OVER} flags.
 */
public class TextField extends Widget {
    public int textFlags = 0;
    public int minWidth = 0;
    public int maxWidth = 5000;
    public int textSpacing = 10;
    public float scale = 1F;
    public Color4I textColor = Color4I.empty();
    public boolean trim = false;
    private List<FormattedText> lines = List.of();
    private Component rawText = Component.empty();
    private boolean tooltip = false;

    public TextField(Panel parent) {
        super(parent);
    }

    public TextField addFlags(int flags) {
        textFlags |= flags;
        return this;
    }

    public TextField setMaxWidth(int w) {
        maxWidth = w;
        return this;
    }

    public TextField setColor(Color4I c) {
        textColor = c;
        return this;
    }

    /** Only show the first line. */
    public TextField setTrim() {
        trim = true;
        return this;
    }

    public Component getText() {
        return rawText;
    }

    public TextField setText(Component text) {
        rawText = text;
        return reflow();
    }

    public TextField setText(String text) {
        return setText(Component.literal(text));
    }

    /** Re-wraps the current text (call after changing max width or scale). */
    public TextField reflow() {
        Theme theme = getGui().getTheme();
        lines = theme.listFormattedStringToWidth(Component.empty().append(rawText), Math.max(1, (int) (maxWidth / scale)));
        return resize(theme);
    }

    public TextField resize(Theme theme) {
        int w = 0;
        for (FormattedText l : displayed()) {
            w = Math.max(w, (int) (theme.getStringWidth(l) * scale));
        }
        setWidth(Mth.clamp(w, minWidth, maxWidth));
        int n = Math.max(1, displayed().size());
        setHeight((int) ((n * textSpacing - (textSpacing - theme.getFontHeight() + 1)) * scale));
        return this;
    }

    private List<FormattedText> displayed() {
        return trim && !lines.isEmpty() ? lines.subList(0, 1) : lines;
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (tooltip && lines.size() > 1) {
            list.add(rawText);
        }
    }

    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        drawBackground(graphics, theme, x, y, w, h);
        List<FormattedText> shown = displayed();
        if (shown.isEmpty()) {
            return;
        }
        boolean centered = Bits.getFlag(textFlags, Theme.CENTERED);
        boolean centeredV = Bits.getFlag(textFlags, Theme.CENTERED_V);
        Color4I col = textColor.isEmpty() ? theme.getContentColor(WidgetType.mouseOver(Bits.getFlag(textFlags, Theme.MOUSE_OVER))) : textColor;
        int tx = x + (centered ? w / 2 : 0);
        int ty = y + (centeredV ? (h - (int) (theme.getFontHeight() * scale)) / 2 : 0);
        graphics.pose().pushPose();
        graphics.pose().translate(tx, ty, 0F);
        if (scale != 1F) {
            graphics.pose().scale(scale, scale, 1F);
        }
        for (int i = 0; i < shown.size(); i++) {
            theme.drawString(graphics, shown.get(i), 0, i * textSpacing, col, textFlags);
        }
        graphics.pose().popPose();
    }
}
