package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** A draggable scroll bar mapping a value range onto its length. */
public class ScrollBar extends Widget {
    private static final double NOT_GRABBED = -10000D;

    protected final Plane plane;
    private final int scrollBarSize;
    private double value = 0;
    private double scrollStep = 20;
    private double grab = NOT_GRABBED;
    private double minValue = 0;
    private double maxValue = 100;
    private boolean canAlwaysScroll = false;
    private boolean canAlwaysScrollPlane = true;

    public ScrollBar(Panel parent, Plane plane, int scrollBarSize) {
        super(parent);
        this.plane = plane;
        this.scrollBarSize = Math.max(scrollBarSize, 0);
    }

    /** Scroll with the wheel even when the mouse isn't over the bar. */
    public void setCanAlwaysScroll(boolean v) {
        canAlwaysScroll = v;
    }

    public double getMinValue() {
        return minValue;
    }

    public void setMinValue(double v) {
        minValue = v;
        setValue(getValue());
    }

    public double getMaxValue() {
        return maxValue;
    }

    public void setMaxValue(double v) {
        maxValue = v;
        setValue(getValue());
    }

    public int getScrollBarSize() {
        return scrollBarSize;
    }

    public boolean isGrabbed() {
        return grab != NOT_GRABBED;
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (!isMouseOver()) {
            return false;
        }
        int size = getScrollBarSize();
        if (plane.isVertical) {
            grab = getMouseY() - (getY() + getMappedValue(height - size));
        } else {
            grab = getMouseX() - (getX() + getMappedValue(width - size));
        }
        // clicking the track outside the handle jumps the handle to the cursor
        if (grab < 0 || grab > size) {
            grab = size / 2D;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double delta = scrollY == 0 ? scrollX : scrollY;
        if (delta != 0 && canMouseScrollPlane() && canMouseScroll()) {
            setValue(getValue() - getScrollStep() * delta);
            return true;
        }
        return false;
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (showValueOnMouseOver()) {
            String t = getTitle().getString();
            list.string(t.isEmpty() ? Double.toString(getValue()) : t + ": " + getValue());
        }
        if (Theme.renderDebugBoxes) {
            list.styledString("Size: " + getScrollBarSize() + ", max: " + getMaxValue() + ", value: " + getValue(), ChatFormatting.DARK_GRAY);
        }
    }

    public boolean showValueOnMouseOver() {
        return false;
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        int size = getScrollBarSize();
        if (size > 0 && isGrabbed()) {
            if (isMouseButtonDown(MouseButton.LEFT)) {
                double track = (plane.isVertical ? height : width) - size;
                double pos = plane.isVertical ? getMouseY() - (y + grab) : getMouseX() - (x + grab);
                if (track > 0) {
                    setValue(MathUtils.map(0, track, getMinValue(), getMaxValue(), pos));
                }
            } else {
                grab = NOT_GRABBED;
            }
        }
        drawBackground(graphics, theme, x, y, width, height);
        if (size > 0) {
            if (plane.isVertical) {
                drawScrollBar(graphics, theme, x, (int) (y + getMappedValue(height - size)), width, size);
            } else {
                drawScrollBar(graphics, theme, (int) (x + getMappedValue(width - size)), y, size, height);
            }
        }
    }

    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawScrollBarBackground(graphics, x, y, w, h, getWidgetType());
    }

    public void drawScrollBar(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawScrollBar(graphics, x, y, w, h, WidgetType.mouseOver(isGrabbed()), plane.isVertical);
    }

    /** Called whenever the value changes. */
    public void onMoved() {
    }

    public boolean canMouseScrollPlane() {
        return canAlwaysScrollPlane || isShiftKeyDown() != plane.isVertical;
    }

    public boolean canMouseScroll() {
        return canAlwaysScroll || isMouseOver();
    }

    public double getValue() {
        return value;
    }

    public void setValue(double v) {
        double max = Math.max(getMinValue(), getMaxValue());
        v = Mth.clamp(v, getMinValue(), max);
        if (value != v) {
            value = v;
            onMoved();
        }
    }

    /** Value mapped onto 0..max (e.g. pixels along the track). */
    public double getMappedValue(double max) {
        double range = getMaxValue() - getMinValue();
        return range <= 0 ? 0 : MathUtils.map(getMinValue(), getMaxValue(), 0, max, value);
    }

    public double getScrollStep() {
        return scrollStep;
    }

    public void setScrollStep(double s) {
        scrollStep = Math.max(0D, s);
    }

    public enum Plane {
        HORIZONTAL(false),
        VERTICAL(true);

        public final boolean isVertical;

        Plane(boolean vertical) {
            isVertical = vertical;
        }
    }
}
