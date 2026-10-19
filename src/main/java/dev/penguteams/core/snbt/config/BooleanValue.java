package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

public class BooleanValue extends BaseValue<Boolean> {
    public BooleanValue(@Nullable SNBTConfig parent, String key, boolean def) {
        super(parent, key, def);
    }

    public void toggle() {
        set(!get());
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        tag.comment(key, commentWith("Default: " + defaultValue));
        tag.putBoolean(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getBoolean(key));
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addBool(key, get(), this::set, defaultValue).setCanEdit(enabled.getAsBoolean());
    }
}
