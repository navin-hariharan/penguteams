package dev.penguteams.core.snbt.config;

import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * Numeric value with an optional inclusive range. When written, the comment gains
 * "Default: x" and "Range: min ~ max" lines (unbounded ends shown as -∞ / +∞).
 */
public abstract class NumberValue<T extends Number> extends BaseValue<T> {
    @Nullable
    protected T minValue = null;
    @Nullable
    protected T maxValue = null;

    protected NumberValue(@Nullable SNBTConfig parent, String key, T def) {
        super(parent, key, def);
    }

    @SuppressWarnings("unchecked")
    public <E extends BaseValue<T>> E range(@Nullable T min, @Nullable T max) {
        minValue = min;
        maxValue = max;
        set(get());
        return (E) this;
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        String min = minValue == null ? "-∞" : String.valueOf(minValue);
        String max = maxValue == null ? "+∞" : String.valueOf(maxValue);
        tag.comment(key, commentWith("Default: " + defaultValue, "Range: " + min + " ~ " + max));
    }
}
