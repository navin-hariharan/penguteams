package dev.penguteams.core.client.ui;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.KeyModifiers;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.util.PositionedIngredient;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A widget containing other widgets. Subclasses implement {@link #addWidgets()} (create children
 * with {@code add(...)}) and {@link #alignWidgets()} (position them). {@link #refreshWidgets()} rebuilds
 * the children recursively.
 * <p>
 * Panels can be scrolled ({@link #setScrollX}/{@link #setScrollY}); while children are drawn or
 * receive events the panel is "offset" by the scroll amount. By default children are clipped to the
 * panel and only receive input while the mouse is inside it.
 */
public abstract class Panel extends Widget {
    protected final List<Widget> widgets = new ArrayList<>();
    private double scrollX = 0;
    private double scrollY = 0;
    private int offsetX = 0;
    private int offsetY = 0;
    private boolean onlyRenderWidgetsInside = true;
    private boolean onlyInteractWithWidgetsInside = true;
    private double scrollStep = 20;
    private int contentWidth = -1;
    private int contentHeight = -1;
    private int contentWidthExtra = 0;
    private int contentHeightExtra = 0;
    @Nullable
    private PanelScrollBar attachedScrollbar = null;

    public Panel(Panel parent) {
        super(parent);
    }

    public abstract void addWidgets();

    public abstract void alignWidgets();

    public boolean getOnlyRenderWidgetsInside() {
        return onlyRenderWidgetsInside;
    }

    public void setOnlyRenderWidgetsInside(boolean v) {
        onlyRenderWidgetsInside = v;
    }

    public boolean getOnlyInteractWithWidgetsInside() {
        return onlyInteractWithWidgetsInside;
    }

    public void setOnlyInteractWithWidgetsInside(boolean v) {
        onlyInteractWithWidgetsInside = v;
    }

    public List<Widget> getWidgets() {
        return widgets;
    }

    public void clearWidgets() {
        widgets.clear();
    }

    public void refreshWidgets() {
        contentWidth = -1;
        contentHeight = -1;
        clearWidgets();
        try {
            addWidgets();
        } catch (Exception ex) {
            PenguTeams.LOGGER.error("Error while adding widgets to {}", this, ex);
        }
        widgets.sort(null);
        for (Widget w : widgets) {
            if (w instanceof Panel p) {
                p.refreshWidgets();
            }
        }
        alignWidgets();
    }

    public void add(Widget widget) {
        if (widget.parent != this) {
            throw new MismatchingParentPanelException(this, widget);
        }
        if (widget instanceof PanelScrollBar sb) {
            attachedScrollbar = sb;
        }
        widgets.add(widget);
        contentWidth = -1;
        contentHeight = -1;
    }

    public void addAll(Iterable<? extends Widget> list) {
        for (Widget w : list) {
            add(w);
        }
    }

    /** Applies the layout and returns the length it used. */
    public final int align(WidgetLayout layout) {
        contentWidth = -1;
        contentHeight = -1;
        int used = layout.align(this);
        WidgetLayout.Padding p = layout.getLayoutPadding();
        contentWidthExtra = p.horizontal();
        contentHeightExtra = p.vertical();
        return used;
    }

    @Override
    public int getX() {
        return super.getX() + offsetX;
    }

    @Override
    public int getY() {
        return super.getY() + offsetY;
    }

    /** Width spanned by the children (plus layout padding); cached until widgets change. */
    public int getContentWidth() {
        if (contentWidth == -1) {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (Widget w : widgets) {
                min = Math.min(min, w.posX);
                max = Math.max(max, w.posX + w.width);
            }
            contentWidth = widgets.isEmpty() ? contentWidthExtra : max - min + contentWidthExtra;
        }
        return contentWidth;
    }

    public int getContentHeight() {
        if (contentHeight == -1) {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (Widget w : widgets) {
                min = Math.min(min, w.posY);
                max = Math.max(max, w.posY + w.height);
            }
            contentHeight = widgets.isEmpty() ? contentHeightExtra : max - min + contentHeightExtra;
        }
        return contentHeight;
    }

    public boolean isOffset() {
        return offsetX != 0 || offsetY != 0;
    }

    /** While true, children see coordinates shifted by the current scroll. */
    public void setOffset(boolean on) {
        if (on) {
            offsetX = (int) -scrollX;
            offsetY = (int) -scrollY;
        } else {
            offsetX = 0;
            offsetY = 0;
        }
    }

    public double getScrollX() {
        return scrollX;
    }

    public void setScrollX(double v) {
        scrollX = v;
    }

    public double getScrollY() {
        return scrollY;
    }

    public void setScrollY(double v) {
        scrollY = v;
    }

    public double getScrollStep() {
        return scrollStep;
    }

    public void setScrollStep(double v) {
        scrollStep = v;
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        boolean clip = getOnlyRenderWidgetsInside();
        drawBackground(graphics, theme, x, y, w, h);
        if (clip) {
            GuiHelper.pushScissor(getWindow(), x, y, w, h);
        }
        setOffset(true);
        int ox = x + offsetX;
        int oy = y + offsetY;
        for (Widget widget : widgets) {
            if (widget.shouldRenderInLayer(DrawLayer.BACKGROUND, x, y, w, h)) {
                drawWidget(graphics, theme, widget, ox, oy, w, h);
            }
        }
        drawOffsetBackground(graphics, theme, ox, oy, w, h);
        for (Widget widget : widgets) {
            if (widget.shouldRenderInLayer(DrawLayer.FOREGROUND, x, y, w, h)) {
                drawWidget(graphics, theme, widget, ox, oy, w, h);
            }
        }
        setOffset(false);
        if (clip) {
            GuiHelper.popScissor(getWindow());
        }
    }

    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    /** Drawn between the background-layer and foreground-layer children, in scrolled coordinates. */
    public void drawOffsetBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
    }

    public void drawWidget(GuiGraphics graphics, Theme theme, Widget widget, int x, int y, int w, int h) {
        int wx = widget.getX();
        int wy = widget.getY();
        widget.draw(graphics, theme, wx, wy, widget.width, widget.height);
        if (Theme.renderDebugBoxes) {
            Color4I c = Color4I.hsb((widget.hashCode() & 255) / 255F, 1F, 1F);
            GuiHelper.drawHollowRect(graphics, wx, wy, widget.width, widget.height, c.withAlpha(150), false);
            c.withAlpha(30).draw(graphics, wx + 1, wy + 1, widget.width - 2, widget.height - 2);
        }
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (!shouldAddMouseOverText() || (getOnlyInteractWithWidgetsInside() && !isMouseOver())) {
            return;
        }
        setOffset(true);
        for (int i = widgets.size() - 1; i >= 0; i--) {
            Widget w = widgets.get(i);
            if (w.shouldAddMouseOverText()) {
                w.addMouseOverText(list);
                if (Theme.renderDebugBoxes) {
                    list.styledString(w + "#" + (i + 1) + ": " + w.width + "x" + w.height, ChatFormatting.DARK_GRAY);
                }
            }
        }
        setOffset(false);
    }

    @Override
    public void updateMouseOver(int mouseX, int mouseY) {
        super.updateMouseOver(mouseX, mouseY);
        setOffset(true);
        for (Widget w : widgets) {
            w.updateMouseOver(mouseX, mouseY);
        }
        setOffset(false);
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (getOnlyInteractWithWidgetsInside() && !isMouseOver()) {
            return false;
        }
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.shouldDraw() && w.mousePressed(button)) {
                    return true;
                }
            }
            return false;
        } finally {
            setOffset(false);
        }
    }

    @Override
    public boolean mouseDoubleClicked(MouseButton button) {
        if (getOnlyInteractWithWidgetsInside() && !isMouseOver()) {
            return false;
        }
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.mouseDoubleClicked(button)) {
                    return true;
                }
            }
            return false;
        } finally {
            setOffset(false);
        }
    }

    @Override
    public void mouseReleased(MouseButton button) {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled()) {
                    w.mouseReleased(button);
                }
            }
        } finally {
            setOffset(false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
                    return true;
                }
            }
            return scrollPanel(scrollX, scrollY);
        } finally {
            setOffset(false);
        }
    }

    @Override
    public boolean mouseDragged(int button, double dragX, double dragY) {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.mouseDragged(button, dragX, dragY)) {
                    return true;
                }
            }
            return false;
        } finally {
            setOffset(false);
        }
    }

    /** Scrolls this panel by the wheel when it has no attached scrollbar (shift = horizontal). */
    public boolean scrollPanel(double scrollX, double scrollY) {
        if (attachedScrollbar != null || !isMouseOver()) {
            return false;
        }
        double amount = scrollY != 0 ? scrollY : scrollX;
        if (amount == 0) {
            return false;
        }
        if (isShiftKeyDown()) {
            return movePanelScroll(-getScrollStep() * amount, 0);
        }
        return movePanelScroll(-getScrollStep() * scrollX, -getScrollStep() * scrollY);
    }

    public boolean movePanelScroll(double dx, double dy) {
        if (dx == 0 && dy == 0) {
            return false;
        }
        double oldX = getScrollX();
        double oldY = getScrollY();
        if (dx != 0) {
            int cw = getContentWidth();
            if (cw > width) {
                setScrollX(Math.max(0, Math.min(cw - width, oldX + dx)));
            }
        }
        if (dy != 0) {
            int ch = getContentHeight();
            if (ch > height) {
                setScrollY(Math.max(0, Math.min(ch - height, oldY + dy)));
            }
        }
        return getScrollX() != oldX || getScrollY() != oldY;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.keyPressed(key)) {
                    return true;
                }
            }
            return false;
        } finally {
            setOffset(false);
        }
    }

    @Override
    public void keyReleased(Key key) {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled()) {
                    w.keyReleased(key);
                }
            }
        } finally {
            setOffset(false);
        }
    }

    @Override
    public boolean charTyped(char c, KeyModifiers modifiers) {
        if (super.charTyped(c, modifiers)) {
            return true;
        }
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.charTyped(c, modifiers)) {
                    return true;
                }
            }
            return false;
        } finally {
            setOffset(false);
        }
    }

    @Override
    public void onClosed() {
        for (Widget w : widgets) {
            w.onClosed();
        }
    }

    @Override
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.isMouseOver()) {
                    Optional<PositionedIngredient> r = w.getIngredientUnderMouse();
                    if (r.isPresent()) {
                        return r;
                    }
                }
            }
            return Optional.empty();
        } finally {
            setOffset(false);
        }
    }

    @Override
    public void tick() {
        setOffset(true);
        try {
            for (Widget w : List.copyOf(widgets)) {
                if (w.isEnabled()) {
                    w.tick();
                }
            }
        } finally {
            setOffset(false);
        }
    }

    @Override
    @Nullable
    public CursorType getCursor() {
        setOffset(true);
        try {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget w = widgets.get(i);
                if (w.isEnabled() && w.isMouseOver()) {
                    CursorType c = w.getCursor();
                    if (c != null) {
                        return c;
                    }
                }
            }
            return null;
        } finally {
            setOffset(false);
        }
    }
}
