package dev.penguteams.core.client.ui;

/** An invisible spacer for vertical layouts. */
public class VerticalSpaceWidget extends Widget {
    public VerticalSpaceWidget(Panel parent, int height) {
        super(parent);
        setSize(1, height);
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public boolean shouldDraw() {
        return false;
    }
}
