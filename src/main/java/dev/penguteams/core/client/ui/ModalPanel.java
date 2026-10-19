package dev.penguteams.core.client.ui;

/** A panel pushed on top of a screen with {@link BaseScreen#pushModalPanel}. Positioned relative to the screen. */
public abstract class ModalPanel extends Panel {
    private int extraZlevel = 1;

    public ModalPanel(Panel parent) {
        super(parent);
    }

    /** Ignores the parent: modal panels may extend outside the screen's rectangle. */
    @Override
    public boolean checkMouseOver(int mouseX, int mouseY) {
        int ax = getX();
        int ay = getY();
        return mouseX >= ax && mouseY >= ay && mouseX < ax + width && mouseY < ay + height;
    }

    public int getExtraZlevel() {
        return extraZlevel;
    }

    public void setExtraZlevel(int z) {
        extraZlevel = z;
    }
}
