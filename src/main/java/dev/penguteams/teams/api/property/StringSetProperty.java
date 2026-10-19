package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.config.StringConfig;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** Unordered unique strings. String form: {@code [a<TAB>b]}; NBT: list of strings. */
public class StringSetProperty extends TeamProperty<Set<String>> {
    public StringSetProperty(ResourceLocation id, Supplier<Set<String>> def) {
        super(id, def);
    }

    public StringSetProperty(ResourceLocation id, Set<String> def) {
        this(id, () -> def);
    }

    static StringSetProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        Set<String> def = PropertyNet.readStrings(buf, new LinkedHashSet<>());
        return new StringSetProperty(id, def);
    }

    @Override
    public TeamPropertyType<Set<String>> getType() {
        return TeamPropertyType.STRING_SET;
    }

    @Override
    public Set<String> copyValue(Set<String> value) {
        return new LinkedHashSet<>(value);
    }

    @Override
    public Optional<Set<String>> fromString(String string) {
        if (string.length() >= 2 && string.startsWith("[") && string.endsWith("]")) {
            String inner = string.substring(1, string.length() - 1);
            Set<String> res = new LinkedHashSet<>();
            if (!inner.isEmpty()) {
                res.addAll(Arrays.asList(inner.split("\t")));
            }
            return Optional.of(res);
        }
        return Optional.empty();
    }

    @Override
    public String toString(Set<String> value) {
        return "[" + String.join("\t", value) + "]";
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        PropertyNet.writeStrings(buf, getDefaultValue());
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, Set<String> value) {
        PropertyNet.writeStrings(buf, value);
    }

    @Override
    public Set<String> readValue(RegistryFriendlyByteBuf buf) {
        return PropertyNet.readStrings(buf, new LinkedHashSet<>());
    }

    @Override
    public Tag toNBT(Set<String> value) {
        ListTag list = new ListTag();
        value.forEach(s -> list.add(StringTag.valueOf(s)));
        return list;
    }

    @Override
    public Optional<Set<String>> fromNBT(Tag tag) {
        if (tag instanceof ListTag list) {
            Set<String> res = new LinkedHashSet<>();
            list.forEach(t -> res.add(t.getAsString()));
            return Optional.of(res);
        }
        return Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<Set<String>> value) {
        return config.addList(id.getPath(), new ArrayList<>(value.getValue()), new StringConfig(),
                list -> value.setValue(new LinkedHashSet<>(list)), "");
    }
}
