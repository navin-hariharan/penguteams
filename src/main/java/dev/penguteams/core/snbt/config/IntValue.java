package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

public class IntValue extends NumberValue<Integer> {
    public IntValue(@Nullable SNBTConfig parent, String key, int def) {
        super(parent, key, def);
    }

    /** Shorthand for {@code range(0, max)}. */
    public IntValue range(int max) {
        return range(0, max);
    }

    public int getMinI() {
        return minValue == null ? Integer.MIN_VALUE : minValue;
    }

    public int getMaxI() {
        return maxValue == null ? Integer.MAX_VALUE : maxValue;
    }

    @Override
    public void set(Integer v) {
        super.set(Math.max(getMinI(), Math.min(getMaxI(), v == null ? defaultValue : v)));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        super.write(tag);
        tag.putInt(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getInt(key));
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addInt(key, get(), this::set, defaultValue, getMinI(), getMaxI()).setCanEdit(enabled.getAsBoolean());
    }
}
