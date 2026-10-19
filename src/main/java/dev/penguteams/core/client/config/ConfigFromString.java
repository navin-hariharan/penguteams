package dev.penguteams.core.client.config;

import dev.penguteams.core.client.config.ui.EditStringConfigOverlay;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Consumer;

/** A value edited as text in an {@link EditStringConfigOverlay} positioned over the clicked widget. */
public abstract class ConfigFromString<T> extends ConfigValue<T> {
    /**
     * Parses {@code string}; on success passes the value to {@code callback} (if non-null) and returns
     * true. With a null callback this is a pure validity check.
     */
    public abstract boolean parse(@Nullable Consumer<T> callback, String string);

    public String getStringFromValue(@Nullable T v) {
        return String.valueOf(v);
    }

    @Override
    public Component getStringForGUI(@Nullable T v) {
        return Component.literal(getStringFromValue(v));
    }

    @Override
    public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        BaseScreen gui = clicked.getGui();
        EditStringConfigOverlay.PosProvider.Offset off = clicked instanceof EditStringConfigOverlay.PosProvider p
                ? p.getOverlayOffset() : EditStringConfigOverlay.PosProvider.Offset.NONE;
        EditStringConfigOverlay<T> overlay = new EditStringConfigOverlay<>(gui, this, callback);
        overlay.setPos(clicked.getX() - gui.getX() + off.x(), clicked.getY() - gui.getY() + off.y());
        gui.pushModalPanel(overlay);
    }

    /** Whether the mouse wheel can adjust the value in the edit overlay. */
    public boolean canScroll() {
        return false;
    }

    public Optional<T> scrollValue(T current, boolean forward) {
        return Optional.empty();
    }

    protected boolean okValue(@Nullable Consumer<T> callback, @Nullable T v) {
        if (callback != null) {
            callback.accept(v);
        }
        return true;
    }
}
