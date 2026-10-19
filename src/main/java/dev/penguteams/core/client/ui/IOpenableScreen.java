package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.util.ClientUtils;

/**
 * Something that can be opened as (or within) the current screen. As a {@link Runnable} it re-opens
 * itself unless it's already the current screen, which makes it a handy "return here" callback.
 */
public interface IOpenableScreen extends Runnable {
    void openGui();

    default void closeGui() {
        closeGui(true);
    }

    default void closeGui(boolean openPrevScreen) {
    }

    default void closeContextMenu() {
        if (this instanceof Widget w) {
            w.getGui().closeContextMenu();
        }
    }

    @Override
    default void run() {
        if (ClientUtils.getCurrentGuiAs(IOpenableScreen.class) != this) {
            openGui();
        }
    }
}
