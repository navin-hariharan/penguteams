package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * A right-click style popup listing {@link ContextMenuItem}s. Lays out in several columns if the
 * entries wouldn't fit the window height.
 */
public class ContextMenu extends ModalPanel implements PopupMenu {
    private static final int MARGIN = 3;
    private final List<ContextMenuItem> items;
    private final boolean hasIcons;
    private int columns = 1;
    private int columnWidth;

    public ContextMenu(Panel parent, List<ContextMenuItem> items) {
        super(parent);
        this.items = items;
        this.hasIcons = items.stream().anyMatch(i -> !i.getIcon().isEmpty());
    }

    public boolean hasIcons() {
        return hasIcons;
    }

    @Override
    public void addWidgets() {
        for (ContextMenuItem item : items) {
            add(item.createWidget(this));
        }
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        boolean handled = super.mousePressed(button);
        if (!handled && !isMouseOver()) {
            closeContextMenu();
            return true;
        }
        return handled;
    }

    @Override
    public void alignWidgets() {
        int widest = 0;
        int total = MARGIN * 2;
        for (Widget w : widgets) {
            widest = Math.max(widest, w.width);
            total += w.height + 1;
        }
        int screenH = getWindow().getGuiScaledHeight();
        columns = screenH > 0 ? total / screenH + 1 : 1;
        int rows = Math.max(1, (widgets.size() + columns - 1) / columns);
        columnWidth = widest + MARGIN * 2;
        setWidth(columnWidth * columns);
        int y = MARGIN;
        int col = 0;
        int bottom = 0;
        for (int i = 0; i < widgets.size(); i++) {
            int c = i / rows;
            if (c != col) {
                col = c;
                y = MARGIN;
            }
            Widget w = widgets.get(i);
            w.setPosAndSize(MARGIN + columnWidth * c, y, widest, w.height);
            y += w.height + 1;
            bottom = Math.max(bottom, y);
        }
        setHeight(bottom + MARGIN - 1);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawContextMenuBackground(graphics, x, y, w, h);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        GuiHelper.setupDrawing();
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, 900F);
        Color4I.BLACK.withAlpha(45).draw(graphics, x + 3, y + 3, w, h);
        super.draw(graphics, theme, x, y, w, h);
        for (int i = 1; i < columns; i++) {
            Color4I.WHITE.withAlpha(130).draw(graphics, x + columnWidth * i, y + MARGIN, 1, height - MARGIN * 2);
        }
        graphics.pose().popPose();
    }

    @Override
    public ModalPanel getModalPanel() {
        return this;
    }

    /** Horizontal rule row. */
    public static class CSeparator extends Button {
        public CSeparator(Panel parent) {
            super(parent);
            setHeight(5);
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            theme.getContentColor(WidgetType.NORMAL).withAlpha(100).draw(graphics, x + 2, y + 2, w - 4, 1);
            theme.getContentColor(WidgetType.DISABLED).withAlpha(100).draw(graphics, x + 3, y + 3, w - 4, 1);
        }

        @Override
        public void onClicked(MouseButton button) {
        }

        @Override
        public CursorType getCursor() {
            return null;
        }
    }
}
