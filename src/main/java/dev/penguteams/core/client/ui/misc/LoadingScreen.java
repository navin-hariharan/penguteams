package dev.penguteams.core.client.ui.misc;

import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;

/**
 * Placeholder screen showing an animated progress bar until another screen replaces it (or a subclass
 * reports {@link #isLoading()} false). {@link #startLoading()} runs on the first frame and
 * {@link #finishLoading()} after the screen closes itself.
 */
public class LoadingScreen extends BaseScreen {
    private static final int BAR_W = 96;
    private static final int BAR_H = 12;

    private boolean started = false;
    private boolean loading = true;
    private Component[] text;
    private final long openedAt = Util.getMillis();

    public LoadingScreen() {
        setSize(128, 128);
        text = new Component[0];
    }

    public LoadingScreen(Component title) {
        setSize(128, 128);
        text = new Component[]{title};
    }

    @Override
    public void addWidgets() {
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (!started) {
            started = true;
            startLoading();
        }
        if (!isLoading()) {
            closeGui();
            finishLoading();
            return;
        }
        int bx = x + (width - BAR_W) / 2;
        int by = y + (height - BAR_H) / 2;
        GuiHelper.drawHollowRect(graphics, bx, by, BAR_W, BAR_H, Color4I.WHITE, true);
        // a soft block sweeping left-to-right and back
        int inner = BAR_W - 2;
        int block = inner / 4;
        double phase = ((Util.getMillis() - openedAt) % 1600L) / 1600D;
        double tri = phase < 0.5 ? phase * 2 : 2 - phase * 2;
        int pos = (int) Math.round(tri * (inner - block));
        for (int i = 0; i < block; i++) {
            int a = 80 + (int) (150 * Math.sin(Math.PI * i / (block - 1D)));
            GuiHelper.fill(graphics, bx + 1 + pos + i, by + 1, 1, BAR_H - 2, Color4I.WHITE.withAlpha(a));
        }
        Component[] lines = getText();
        for (int i = 0; i < lines.length; i++) {
            theme.drawString(graphics, lines[i], x + width / 2, y - 26 + i * 12, Theme.CENTERED);
        }
    }

    public synchronized Component[] getText() {
        return text;
    }

    public synchronized void setText(Component... lines) {
        text = lines;
    }

    public synchronized boolean isLoading() {
        return loading;
    }

    public void startLoading() {
    }

    public void finishLoading() {
    }
}
