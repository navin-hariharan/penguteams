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
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** Ordered strings. String form: {@code [a<TAB>b<TAB>c]}; NBT: list of strings. */
public class StringListProperty extends TeamProperty<List<String>> {
    public StringListProperty(ResourceLocation id, Supplier<List<String>> def) {
        super(id, def);
    }

    public StringListProperty(ResourceLocation id, List<String> def) {
        this(id, () -> def);
    }

    static StringListProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        List<String> def = PropertyNet.readStrings(buf, new ArrayList<>());
        return new StringListProperty(id, def);
    }

    @Override
    public TeamPropertyType<List<String>> getType() {
        return TeamPropertyType.STRING_LIST;
    }

    @Override
    public List<String> copyValue(List<String> value) {
        return new ArrayList<>(value);
    }

    @Override
    public Optional<List<String>> fromString(String string) {
        if (string.length() >= 2 && string.startsWith("[") && string.endsWith("]")) {
            String inner = string.substring(1, string.length() - 1);
            return Optional.of(inner.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(inner.split("\t"))));
        }
        return Optional.empty();
    }

    @Override
    public String toString(List<String> value) {
        return "[" + String.join("\t", value) + "]";
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        PropertyNet.writeStrings(buf, getDefaultValue());
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, List<String> value) {
        PropertyNet.writeStrings(buf, value);
    }

    @Override
    public List<String> readValue(RegistryFriendlyByteBuf buf) {
        return PropertyNet.readStrings(buf, new ArrayList<>());
    }

    @Override
    public Tag toNBT(List<String> value) {
        ListTag list = new ListTag();
        value.forEach(s -> list.add(StringTag.valueOf(s)));
        return list;
    }

    @Override
    public Optional<List<String>> fromNBT(Tag tag) {
        if (tag instanceof ListTag list) {
            List<String> res = new ArrayList<>(list.size());
            list.forEach(t -> res.add(t.getAsString()));
            return Optional.of(res);
        }
        return Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<List<String>> value) {
        return config.addList(id.getPath(), new ArrayList<>(value.getValue()), new StringConfig(), value::setValue, "");
    }
}
