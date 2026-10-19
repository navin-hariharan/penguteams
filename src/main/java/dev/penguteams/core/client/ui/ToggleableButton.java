package dev.penguteams.core.client.ui;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** An icon button that flips between two states, swapping icon and tooltip. */
public class ToggleableButton extends SimpleButton {
    private Component enabledText = Component.translatable("penguteams.core.gui.enabled").withStyle(ChatFormatting.GREEN);
    private Component disabledText = Component.translatable("penguteams.core.gui.disabled").withStyle(ChatFormatting.RED);
    private boolean state;

    public ToggleableButton(Panel parent, boolean initial, Icon enabledIcon, Icon disabledIcon, ToggleableCallback callback) {
        super(parent, Component.empty(), initial ? enabledIcon : disabledIcon, null);
        state = initial;
        setConsumer((widget, button) -> {
            state = !state;
            widget.setIcon(state ? enabledIcon : disabledIcon);
            refreshTitle();
            callback.onClicked(widget, state);
        });
        refreshTitle();
    }

    public ToggleableButton(Panel parent, boolean initial, ToggleableCallback callback) {
        this(parent, initial, Icons.VISIBILITY_SHOW, Icons.VISIBILITY_HIDE, callback);
    }

    public ToggleableButton setEnabledText(Component text) {
        enabledText = text;
        refreshTitle();
        return this;
    }

    public ToggleableButton setDisabledText(Component text) {
        disabledText = text;
        refreshTitle();
        return this;
    }

    private void refreshTitle() {
        setTitle(state ? enabledText : disabledText);
    }

    @FunctionalInterface
    public interface ToggleableCallback {
        void onClicked(SimpleButton widget, boolean newState);
    }
}
