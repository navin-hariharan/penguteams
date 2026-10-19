package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

public class DoubleValue extends NumberValue<Double> {
    public DoubleValue(@Nullable SNBTConfig parent, String key, double def) {
        super(parent, key, def);
    }

    public DoubleValue range(double max) {
        return range(0D, max);
    }

    public double getMinD() {
        return minValue == null ? Double.NEGATIVE_INFINITY : minValue;
    }

    public double getMaxD() {
        return maxValue == null ? Double.POSITIVE_INFINITY : maxValue;
    }

    @Override
    public void set(Double v) {
        double d = v == null ? defaultValue : v;
        super.set(Math.max(getMinD(), Math.min(getMaxD(), d)));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        super.write(tag);
        tag.putDouble(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getDouble(key));
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addDouble(key, get(), this::set, defaultValue, getMinD(), getMaxD()).setCanEdit(enabled.getAsBoolean());
    }
}
