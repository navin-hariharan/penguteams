package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.config.NameMap;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** One of a fixed list of string ids, each with a display name. */
public class EnumProperty extends TeamProperty<String> {
    private final List<String> values;
    private final Map<String, Component> names;

    public EnumProperty(ResourceLocation id, Supplier<String> def, List<String> values, Map<String, Component> names) {
        super(id, def);
        this.values = List.copyOf(values);
        this.names = Collections.unmodifiableMap(new LinkedHashMap<>(names));
    }

    public <T> EnumProperty(ResourceLocation id, NameMap<T> nameMap) {
        this(id, () -> nameMap.getName(nameMap.defaultValue), nameMap.keys, displayNames(nameMap));
    }

    private static <T> Map<String, Component> displayNames(NameMap<T> nameMap) {
        Map<String, Component> map = new LinkedHashMap<>();
        for (T v : nameMap) {
            map.put(nameMap.getName(v), nameMap.getDisplayName(v));
        }
        return map;
    }

    static EnumProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        String def = buf.readUtf(Short.MAX_VALUE);
        int nValues = buf.readVarInt();
        List<String> values = new ArrayList<>(nValues);
        for (int i = 0; i < nValues; i++) {
            values.add(buf.readUtf(Short.MAX_VALUE));
        }
        int nNames = buf.readVarInt();
        Map<String, Component> names = new LinkedHashMap<>();
        for (int i = 0; i < nNames; i++) {
            String key = buf.readUtf(Short.MAX_VALUE);
            names.put(key, ComponentSerialization.STREAM_CODEC.decode(buf));
        }
        return new EnumProperty(id, () -> def, values, names);
    }

    /** The allowed ids, in order. */
    public List<String> getValues() {
        return values;
    }

    public Map<String, Component> getNames() {
        return names;
    }

    public Component getDisplayName(String value) {
        return names.getOrDefault(value, Component.literal(value));
    }

    @Override
    public TeamPropertyType<String> getType() {
        return TeamPropertyType.ENUM;
    }

    @Override
    public Optional<String> fromString(String string) {
        return Optional.of(string);
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(getDefaultValue(), Short.MAX_VALUE);
        buf.writeVarInt(values.size());
        values.forEach(v -> buf.writeUtf(v, Short.MAX_VALUE));
        buf.writeVarInt(names.size());
        names.forEach((k, v) -> {
            buf.writeUtf(k, Short.MAX_VALUE);
            ComponentSerialization.STREAM_CODEC.encode(buf, v);
        });
    }

    @Override
    public Tag toNBT(String value) {
        return StringTag.valueOf(value);
    }

    @Override
    public Optional<String> fromNBT(Tag tag) {
        return tag instanceof StringTag ? Optional.of(tag.getAsString()) : Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<String> value) {
        NameMap<String> map = NameMap.of(getDefaultValue(), values).id(s -> s).name(this::getDisplayName).create();
        return config.addEnum(id.getPath(), value.getValue(), value::setValue, map);
    }
}
