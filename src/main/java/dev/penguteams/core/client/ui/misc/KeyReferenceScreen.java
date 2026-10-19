package dev.penguteams.core.client.ui.misc;

import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.PanelScrollBar;
import dev.penguteams.core.client.ui.SimpleTextButton;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.WidgetType;
import dev.penguteams.core.client.ui.NordTheme;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A scrollable two-column "key: what it does" help screen.
 * <p>
 * Built from translation keys whose values hold lines separated by {@code \n}. A line of the form
 * {@code key;description} becomes a row; a line without {@code ;} becomes a centred heading.
 */
public class KeyReferenceScreen extends BaseScreen {
    public record Entry(Component key, Component description) {
        public boolean isHeading() {
            return description.getString().isEmpty();
        }
    }

    private static final int SCROLLBAR_W = 16;
    private static final int GAP = 2;

    private final TextPanel textPanel;
    private final PanelScrollBar scrollBar;
    private final SimpleTextButton closeButton;

    public KeyReferenceScreen(String... translationKeys) {
        this(parse(translationKeys));
    }

    public KeyReferenceScreen(List<Entry> entries) {
        textPanel = new TextPanel(entries);
        scrollBar = new PanelScrollBar(this, textPanel);
        closeButton = SimpleTextButton.create(this, Component.translatable("gui.close"), Icons.CANCEL, mb -> onBack());
    }

    public static List<Entry> parse(String... translationKeys) {
        List<Entry> out = new ArrayList<>();
        for (String tk : translationKeys) {
            for (String line : I18n.get(tk).split("\\n")) {
                int semi = line.indexOf(';');
                if (line.isBlank()) {
                    out.add(new Entry(Component.empty(), Component.empty()));
                } else if (semi < 0) {
                    out.add(new Entry(Component.literal(line).withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE), Component.empty()));
                } else {
                    out.add(new Entry(Component.literal(line.substring(0, semi)),
                            Component.literal(line.substring(semi + 1)).withStyle(ChatFormatting.GRAY)));
                }
            }
            out.add(new Entry(Component.empty(), Component.empty()));
        }
        return out;
    }

    @Override
    public boolean onInit() {
        return setSizeProportional(0.75f, 0.8f);
    }

    @Override
    public Theme getTheme() {
        return NordTheme.THEME;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("penguteams.core.gui.key_reference");
    }

    @Override
    public void addWidgets() {
        add(textPanel);
        add(scrollBar);
        add(closeButton);
    }

    @Override
    public void alignWidgets() {
        textPanel.setPosAndSize(GAP, GAP, width - GAP * 3 - SCROLLBAR_W, height - GAP * 2);
        textPanel.alignWidgets();
        scrollBar.setPosAndSize(width - GAP - SCROLLBAR_W, textPanel.getPosY(), SCROLLBAR_W, textPanel.getHeight());
        closeButton.setPosAndSize(width + 2, 0, 20, 20);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawGui(graphics, x, y, w, h, WidgetType.NORMAL);
        Component t = getTitle();
        theme.drawString(graphics, t, x + (w - theme.getStringWidth(t)) / 2, y - theme.getFontHeight() - 1, Color4I.rgb(0x88C0D0), Theme.SHADOW);
    }

    protected void drawTextBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawPanelBackground(graphics, x, y, w, h);
    }

    private class TextPanel extends Panel {
        private final Columns columns;

        TextPanel(List<Entry> entries) {
            super(KeyReferenceScreen.this);
            columns = new Columns(this, entries);
        }

        @Override
        public void addWidgets() {
            add(columns);
        }

        @Override
        public void alignWidgets() {
            columns.setPos(4, 2);
            columns.setWidth(width - 8);
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            drawTextBackground(graphics, theme, x, y, w, h);
        }
    }

    /** Keys right-aligned in the left column, wrapped descriptions in the right one. */
    private static class Columns extends Widget {
        private record Line(Component left, @Nullable FormattedCharSequence right) {
        }

        private final List<Entry> entries;
        private final List<Line> lines = new ArrayList<>();
        private int keyColumn;

        Columns(Panel parent, List<Entry> entries) {
            super(parent);
            this.entries = entries;
        }

        @Override
        public void setWidth(int w) {
            super.setWidth(w);
            layout();
        }

        private void layout() {
            Theme theme = getGui().getTheme();
            keyColumn = 0;
            for (Entry e : entries) {
                if (!e.isHeading()) {
                    keyColumn = Math.max(keyColumn, theme.getStringWidth(e.key()));
                }
            }
            int textW = Math.max(20, width - keyColumn - 10);
            int fh = theme.getFontHeight();
            int h = 0;
            lines.clear();
            for (Entry e : entries) {
                if (e.isHeading()) {
                    lines.add(new Line(e.key(), null));
                    h += fh + 3;
                } else {
                    List<FormattedCharSequence> wrapped = theme.getFont().split(e.description(), textW);
                    for (int i = 0; i < wrapped.size(); i++) {
                        lines.add(new Line(i == 0 ? e.key() : Component.empty(), wrapped.get(i)));
                    }
                    h += (fh + 1) * wrapped.size();
                }
            }
            height = h;
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            int fh = theme.getFontHeight();
            int cy = y;
            for (Line line : lines) {
                int lw = theme.getStringWidth(line.left());
                if (line.right() == null) {
                    theme.drawString(graphics, line.left(), x + (width - lw) / 2, cy);
                    cy += fh + 3;
                } else {
                    theme.drawString(graphics, line.left(), x + keyColumn - lw, cy);
                    theme.drawString(graphics, line.right(), x + keyColumn + 10, cy);
                    cy += fh + 1;
                }
            }
        }
    }
}
