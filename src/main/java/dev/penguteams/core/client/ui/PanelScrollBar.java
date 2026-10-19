package dev.penguteams.core.client.ui;

/** A scroll bar bound to a panel's scroll offset; its range follows the panel's content size. */
public class PanelScrollBar extends ScrollBar {
    private final Panel panel;

    public PanelScrollBar(Panel parent, Plane plane, Panel panel) {
        super(parent, plane, 0);
        this.panel = panel;
    }

    public PanelScrollBar(Panel parent, Panel panel) {
        this(parent, Plane.VERTICAL, panel);
    }

    @Override
    public double getMinValue() {
        return 0;
    }

    @Override
    public void setMinValue(double v) {
    }

    @Override
    public double getMaxValue() {
        return plane.isVertical ? panel.getContentHeight() - panel.height : panel.getContentWidth() - panel.width;
    }

    /** The range is derived from the panel and can't be set. */
    @Override
    public void setMaxValue(double v) {
        throw new UnsupportedOperationException("PanelScrollBar range follows its panel");
    }

    @Override
    public double getScrollStep() {
        return panel.getScrollStep();
    }

    @Override
    public void setScrollStep(double s) {
        panel.setScrollStep(s);
    }

    @Override
    public int getScrollBarSize() {
        double max = getMaxValue();
        if (max <= 0) {
            return 0;
        }
        double view = plane.isVertical ? panel.height : panel.width;
        double track = plane.isVertical ? height : width;
        return Math.max((int) (view / (max + view) * track), 10);
    }

    @Override
    public void onMoved() {
        double v = getMaxValue() <= 0 ? 0 : getValue();
        if (plane.isVertical) {
            panel.setScrollY(v);
        } else {
            panel.setScrollX(v);
        }
    }

    @Override
    public boolean canMouseScroll() {
        return super.canMouseScroll() || panel.isMouseOver();
    }

    @Override
    public boolean shouldDraw() {
        return getScrollBarSize() > 0;
    }

    @Override
    public boolean isEnabled() {
        return getScrollBarSize() > 0;
    }
}
