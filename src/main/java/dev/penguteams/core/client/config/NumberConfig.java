package dev.penguteams.core.client.config;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.StringUtils;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Numeric value with an inclusive range; scrollable in the edit overlay. */
public abstract class NumberConfig<T extends Number> extends ConfigFromString<T> {
    public static final Color4I COLOR = Color4I.rgb(0xAA5AE8);
    public final T min;
    public final T max;
    protected T scrollIncrement;

    public NumberConfig(T min, T max) {
        this.min = min;
        this.max = max;
    }

    @Override
    public Color4I getColor(@Nullable T v) {
        return COLOR;
    }

    @Override
    public boolean canScroll() {
        return true;
    }

    @Override
    public Component getStringForGUI(@Nullable T v) {
        return v == null ? NULL_TEXT : Component.literal(formatValue(v));
    }

    protected String formatValue(T v) {
        return StringUtils.formatDouble(v.doubleValue(), true);
    }

    /** "", "+" and "-" are treated as 0 so partially-typed numbers don't flash as errors. */
    protected static boolean isBlankNumber(String s) {
        return s.isEmpty() || s.equals("-") || s.equals("+");
    }
}
