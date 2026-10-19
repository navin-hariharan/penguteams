package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Pattern;

public class StringValue extends BaseValue<String> {
    @Nullable
    protected Pattern pattern;

    public StringValue(@Nullable SNBTConfig parent, String key, String def) {
        super(parent, key, def);
    }

    /** Values that don't contain a match for the pattern are replaced by the default. */
    public StringValue pattern(@Nullable Pattern p) {
        pattern = p;
        return this;
    }

    @Override
    public void set(String v) {
        String s = v == null ? defaultValue : v;
        if (pattern != null && !pattern.matcher(s).find()) {
            s = defaultValue;
        }
        super.set(s);
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        tag.comment(key, commentWith("Default: \"" + defaultValue + "\""));
        tag.putString(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getString(key));
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addString(key, get(), this::set, defaultValue, pattern).setCanEdit(enabled.getAsBoolean());
    }
}
