package dev.penguteams.core.client.ui.misc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.PanelScrollBar;
import dev.penguteams.core.client.ui.ScrollBar;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.SimpleTextButton;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.ThemeManager;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TextComponentUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Screen layout made of a header strip, a scrollable main panel and an optional footer holding
 * Accept / Cancel buttons. Shift+Enter triggers {@link #doAccept()}.
 */
public abstract class AbstractThreePanelScreen<T extends Panel> extends BaseScreen {
    /** Horizontal/vertical gap between the main panel and the screen edges. */
    public record Inset(int horizontal, int vertical) {
    }

    public static final Inset NO_INSET = new Inset(0, 0);
    protected static final int BOTTOM_PANEL_H = 25;
    private static final int DEFAULT_SCROLLBAR_W = 12;

    protected final Panel topPanel;
    protected final T mainPanel;
    protected final Panel bottomPanel;
    protected final PanelScrollBar scrollBar;
    private boolean showBottomPanel = true;
    private boolean showCloseButton = false;
    private boolean showScrollBar = true;

    protected AbstractThreePanelScreen() {
        topPanel = createTopPanel();
        mainPanel = createMainPanel();
        bottomPanel = createBottomPanel();
        scrollBar = new PanelScrollBar(this, ScrollBar.Plane.VERTICAL, mainPanel);
    }

    protected abstract void doCancel();

    protected abstract void doAccept();

    protected abstract int getTopPanelHeight();

    protected abstract T createMainPanel();

    protected Inset mainPanelInset() {
        return NO_INSET;
    }

    protected int getBottomPanelHeight() {
        return BOTTOM_PANEL_H;
    }

    protected int getScrollbarWidth() {
        return DEFAULT_SCROLLBAR_W;
    }

    protected Panel createTopPanel() {
        return new TopPanel();
    }

    protected Panel createBottomPanel() {
        return new BottomPanel();
    }

    public void showBottomPanel(boolean show) {
        showBottomPanel = show;
    }

    public void showCloseButton(boolean show) {
        showCloseButton = show;
    }

    public boolean shouldShowCloseButton() {
        return showCloseButton;
    }

    public void showScrollBar(boolean show) {
        showScrollBar = show;
    }

    @Override
    public Theme getTheme() {
        return ThemeManager.INSTANCE.getActiveTheme();
    }

    @Override
    public void addWidgets() {
        add(topPanel);
        add(mainPanel);
        if (showScrollBar) {
            add(scrollBar);
        }
        if (showBottomPanel) {
            add(bottomPanel);
        }
    }

    @Override
    public void alignWidgets() {
        int topH = getTopPanelHeight();
        topPanel.setPosAndSize(0, 0, width, topH);
        topPanel.alignWidgets();

        Inset inset = mainPanelInset();
        int bottomH = showBottomPanel ? getBottomPanelHeight() : 0;
        int mainH = height - topH - inset.vertical() * 2 - (showBottomPanel ? bottomH + inset.vertical() : 0);
        mainPanel.setPosAndSize(inset.horizontal(), topH + inset.vertical(), width - inset.horizontal() * 2, mainH);
        mainPanel.alignWidgets();

        if (showBottomPanel) {
            bottomPanel.setPosAndSize(0, height - bottomH, width, bottomH);
            bottomPanel.alignWidgets();
        }
        if (showScrollBar) {
            int sw = getScrollbarWidth();
            scrollBar.setPosAndSize(mainPanel.getPosX() + mainPanel.getWidth() - sw, mainPanel.getPosY(), sw, mainPanel.getHeight());
        }
    }

    @Override
    public void tick() {
        super.tick();
        // shrink the main panel while the scroll bar is visible so rows never sit underneath it
        int available = showScrollBar && scrollBar.shouldDraw() ? width - getScrollbarWidth() - 2 : width;
        int wanted = available - mainPanelInset().horizontal() * 2;
        if (mainPanel.width != wanted) {
            mainPanel.setWidth(wanted);
            mainPanel.alignWidgets();
        }
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if ((key.is(InputConstants.KEY_RETURN) || key.is(InputConstants.KEY_NUMPADENTER)) && key.modifiers.shift()) {
            doAccept();
            return true;
        }
        return false;
    }

    /** Header strip; shows a close button at the right when {@link #showCloseButton(boolean)} is on. */
    protected class TopPanel extends Panel {
        private final SimpleButton closeButton;

        public TopPanel() {
            super(AbstractThreePanelScreen.this);
            closeButton = new SimpleButton(this, Component.translatable("gui.close"), Icons.CANCEL, (b, mb) -> doCancel());
        }

        @Override
        public void addWidgets() {
            if (showCloseButton) {
                add(closeButton);
            }
        }

        @Override
        public void alignWidgets() {
            if (showCloseButton) {
                closeButton.setPosAndSize(width - 16, (height - 14) / 2, 14, 14);
            }
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawPanelBackground(graphics, x, y, w, h);
            Color4I.BLACK.withAlpha(80).draw(graphics, x, y + h - 1, w, 1);
        }
    }

    private class BottomPanel extends Panel {
        private final Button accept;
        private final Button cancel;

        BottomPanel() {
            super(AbstractThreePanelScreen.this);
            accept = SimpleTextButton.accept(this, mb -> doAccept(), TextComponentUtils.hotkeyTooltip("Shift + Enter"));
            cancel = SimpleTextButton.cancel(this, mb -> doCancel(), TextComponentUtils.hotkeyTooltip("Esc"));
        }

        @Override
        public void addWidgets() {
            add(accept);
            add(cancel);
        }

        @Override
        public void alignWidgets() {
            cancel.setPos(width - cancel.width - 5, 2);
            accept.setPos(cancel.posX - accept.width - 5, 2);
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.drawPanelBackground(graphics, x, y, w, h);
            Color4I.GRAY.withAlpha(64).draw(graphics, x, y, w, 1);
        }
    }
}
