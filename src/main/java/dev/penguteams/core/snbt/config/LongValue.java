package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

public class LongValue extends NumberValue<Long> {
    public LongValue(@Nullable SNBTConfig parent, String key, long def) {
        super(parent, key, def);
    }

    public LongValue range(long max) {
        return range(0L, max);
    }

    public long getMinL() {
        return minValue == null ? Long.MIN_VALUE : minValue;
    }

    public long getMaxL() {
        return maxValue == null ? Long.MAX_VALUE : maxValue;
    }

    @Override
    public void set(Long v) {
        super.set(Math.max(getMinL(), Math.min(getMaxL(), v == null ? defaultValue : v)));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        super.write(tag);
        tag.putLong(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getLong(key));
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addLong(key, get(), this::set, defaultValue, getMinL(), getMaxL()).setCanEdit(enabled.getAsBoolean());
    }
}
