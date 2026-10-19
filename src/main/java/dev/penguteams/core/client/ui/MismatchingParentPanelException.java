package dev.penguteams.core.client.ui;

/** Thrown when a widget is added to a panel other than the one it was constructed with. */
public class MismatchingParentPanelException extends IllegalArgumentException {
    public MismatchingParentPanelException(Panel panel, Widget widget) {
        super("Widget " + widget + " was created for panel " + widget.getParent() + " but added to " + panel);
    }
}
