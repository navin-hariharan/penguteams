package dev.penguteams.core.client.ui;

/** Marker for modal panels that behave like popups (closed by {@link BaseScreen#closeContextMenu()}). */
public interface PopupMenu {
    ModalPanel getModalPanel();
}
