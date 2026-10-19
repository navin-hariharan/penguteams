package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.config.NameMap;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.SNBTUtils;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Collectors;

/** A value chosen from a {@link NameMap}; stored as its string id. Unknown values fall back to the default. */
public class EnumValue<T> extends BaseValue<T> {
    private final NameMap<T> nameMap;

    public EnumValue(@Nullable SNBTConfig parent, String key, NameMap<T> nameMap) {
        this(parent, key, nameMap, nameMap.defaultValue);
    }

    public EnumValue(@Nullable SNBTConfig parent, String key, NameMap<T> nameMap, T def) {
        super(parent, key, def);
        this.nameMap = nameMap;
    }

    public NameMap<T> getNameMap() {
        return nameMap;
    }

    @Override
    public void set(T v) {
        super.set(nameMap.values.contains(v) ? v : defaultValue);
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        String valid = nameMap.keys.stream().map(SNBTUtils::quoteAndEscape).collect(Collectors.joining(", "));
        tag.comment(key, commentWith("Default: \"" + nameMap.getName(defaultValue) + "\"", "Valid values: " + valid));
        tag.putString(key, nameMap.getName(get()));
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        T v = nameMap.getNullable(tag.getString(key));
        set(v == null ? defaultValue : v);
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addEnum(key, get(), this::set, nameMap.withDefault(defaultValue)).setCanEdit(enabled.getAsBoolean());
    }
}
