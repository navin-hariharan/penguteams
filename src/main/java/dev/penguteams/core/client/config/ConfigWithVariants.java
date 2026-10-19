package dev.penguteams.core.client.config;

import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;

/** A value edited by cycling: left click = next, right click = previous. */
public abstract class ConfigWithVariants<T> extends ConfigValue<T> {
    public abstract T getIteration(T current, boolean next);

    @Override
    public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        if (value != null && getCanEdit()) {
            callback.save(setCurrentValue(getIteration(value, button.isLeft())));
        }
    }
}
