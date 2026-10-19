package dev.penguteams.core.client.config;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.config.Tristate;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public class BooleanConfig extends ConfigWithVariants<Boolean> {
    public static final Component TRUE_TEXT = Component.literal("True");
    public static final Component FALSE_TEXT = Component.literal("False");

    @Override
    public Color4I getColor(@Nullable Boolean v) {
        return v != null && v ? Tristate.TRUE.color : Tristate.FALSE.color;
    }

    @Override
    public Boolean getIteration(Boolean current, boolean next) {
        return !current;
    }

    @Override
    public Component getStringForGUI(@Nullable Boolean v) {
        return v == null ? NULL_TEXT : v ? TRUE_TEXT : FALSE_TEXT;
    }

    @Override
    public Icon getIcon(@Nullable Boolean v) {
        return v != null && v ? Icons.ACCEPT : Icons.ACCEPT_GRAY;
    }
}
