package dev.penguteams.core.client.config;

import dev.penguteams.core.client.ui.ColorSelectorPanel;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** A colour, edited with the {@link ColorSelectorPanel}. */
public class ColorConfig extends ConfigValue<Color4I> {
    private boolean allowAlphaEdit = false;

    public ColorConfig() {
        defaultValue = Color4I.empty();
        value = Color4I.empty();
    }

    public boolean isAllowAlphaEdit() {
        return allowAlphaEdit;
    }

    @Override
    public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        if (getCanEdit()) {
            ColorSelectorPanel.popupAtMouse(clicked.getGui(), this, callback);
        }
    }

    @Override
    public Component getStringForGUI(@Nullable Color4I v) {
        if (v == null || v.isEmpty()) {
            return Component.literal("-");
        }
        return Component.literal(v.toString()).append(Component.literal(" ■").withColor(v.rgb()));
    }
}
