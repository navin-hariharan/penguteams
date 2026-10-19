package dev.penguteams.core.util.text;

import net.minecraft.network.chat.TextColor;

/**
 * Base for named, possibly dynamic text colours. Override {@link #getValue()} to compute the RGB value.
 * (Requires the access transformer that opens {@code TextColor}'s constructor and finality.)
 */
public abstract class CustomTextColor extends TextColor {
    protected CustomTextColor(String name) {
        super(0xFFFFFF, name);
    }
}
