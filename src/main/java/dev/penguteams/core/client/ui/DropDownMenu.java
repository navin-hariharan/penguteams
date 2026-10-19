package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** A searchable, scrollable popup list of {@link ContextMenuItem}s. */
public class DropDownMenu extends ModalPanel implements PopupMenu {
    private final TextBox searchBox;
    private final MainPanel mainPanel;
    private final PanelScrollBar scrollBar;
    private float maxHeightPercent = 0.5F;

    public DropDownMenu(Panel parent, List<ContextMenuItem> items) {
        super(parent);
        searchBox = new TextBox(this) {
            @Override
            public void onTextChanged() {
                DropDownMenu.this.refreshWidgets();
                scrollBar.setValue(0);
                super.onTextChanged();
            }
        };
        searchBox.ghostText = Component.translatable("penguteams.core.gui.search").getString();
        boolean hasIcons = items.stream().anyMatch(i -> !i.getIcon().isEmpty());
        mainPanel = new MainPanel(this, items, hasIcons, searchBox::getText);
        scrollBar = new PanelScrollBar(this, ScrollBar.Plane.VERTICAL, mainPanel);
    }

    @Override
    public void addWidgets() {
        add(searchBox);
        add(mainPanel);
        add(scrollBar);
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
        mainPanel.setPos(0, 14);
        mainPanel.alignWidgets();
        setWidth(mainPanel.width + 10);
        setHeight(mainPanel.height + 14);
        scrollBar.setPosAndSize(width - 10, 14, 10, mainPanel.height);
        searchBox.setPosAndSize(0, 0, width, 12);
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
        graphics.pose().popPose();
    }

    @Override
    public ModalPanel getModalPanel() {
        return this;
    }

    public class MainPanel extends Panel {
        private final List<ContextMenuItem> items;
        private final boolean hasIcons;
        private final Supplier<String> filter;
        private final List<ContextButton> shown = new ArrayList<>();

        public MainPanel(Panel parent, List<ContextMenuItem> items, boolean hasIcons, Supplier<String> filter) {
            super(parent);
            this.items = items;
            this.hasIcons = hasIcons;
            this.filter = filter;
        }

        @Override
        public void addWidgets() {
            shown.clear();
            String f = filter.get().toLowerCase(Locale.ROOT);
            for (ContextMenuItem item : items) {
                if (f.isEmpty() || item.getTitle().getString().toLowerCase(Locale.ROOT).contains(f)) {
                    ContextButton b = new ContextButton(this, item, hasIcons);
                    shown.add(b);
                    add(b);
                }
            }
        }

        @Override
        public void alignWidgets() {
            int widest = 0;
            int total = 0;
            for (Widget w : shown) {
                widest = Math.max(widest, w.width);
                total += 12;
            }
            setWidth(Math.max(widest + 4, 128));
            int max = (int) (getWindow().getGuiScaledHeight() * maxHeightPercent);
            setHeight(Math.max(Math.min(total, max), 32));
            for (int i = 0; i < shown.size(); i++) {
                Widget w = shown.get(i);
                w.setPosAndSize(0, i * 12, width, 12);
            }
        }
    }
}
