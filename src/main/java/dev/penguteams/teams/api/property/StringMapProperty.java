package dev.penguteams.teams.api.property;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * String-keyed map. String form: {@code k1=v1,k2=v2}; NBT: compound of string values.
 * Use the nested {@link ToInteger}, {@link ToBoolean} and {@link ToString} variants.
 */
public class StringMapProperty<T> extends TeamProperty<Map<String, T>> {
    private final TeamPropertyType<Map<String, T>> propType;
    private final Function<String, T> parser;
    private final BiConsumer<FriendlyByteBuf, T> toNet;
    private final Function<FriendlyByteBuf, T> fromNet;

    protected StringMapProperty(ResourceLocation id, Supplier<Map<String, T>> defaultValue, TeamPropertyType<Map<String, T>> propType,
                                Function<String, T> parser, BiConsumer<FriendlyByteBuf, T> toNet, Function<FriendlyByteBuf, T> fromNet) {
        super(id, defaultValue);
        this.propType = propType;
        this.parser = parser;
        this.toNet = toNet;
        this.fromNet = fromNet;
    }

    @Override
    public TeamPropertyType<Map<String, T>> getType() {
        return propType;
    }

    @Override
    public Map<String, T> copyValue(Map<String, T> value) {
        return new LinkedHashMap<>(value);
    }

    @Override
    public Optional<Map<String, T>> fromString(String string) {
        Map<String, T> res = new LinkedHashMap<>();
        if (string.isEmpty()) {
            return Optional.of(res);
        }
        try {
            for (String entry : string.split(",")) {
                int eq = entry.indexOf('=');
                if (eq < 0 || entry.indexOf('=', eq + 1) >= 0) {
                    return Optional.empty();
                }
                String key = entry.substring(0, eq);
                if (res.containsKey(key)) {
                    return Optional.empty();
                }
                res.put(key, parser.apply(entry.substring(eq + 1)));
            }
            return Optional.of(res);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    @Override
    public String toString(Map<String, T> value) {
        StringJoiner joiner = new StringJoiner(",");
        value.forEach((k, v) -> joiner.add(k + "=" + v));
        return joiner.toString();
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        writeMap(buf, getDefaultValue(), toNet);
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, Map<String, T> value) {
        writeMap(buf, value, toNet);
    }

    @Override
    public Map<String, T> readValue(RegistryFriendlyByteBuf buf) {
        return mapFromNetwork(buf, fromNet);
    }

    @Override
    public Tag toNBT(Map<String, T> value) {
        CompoundTag tag = new CompoundTag();
        value.forEach((k, v) -> tag.putString(k, String.valueOf(v)));
        return tag;
    }

    @Override
    public Optional<Map<String, T>> fromNBT(Tag tag) {
        if (tag instanceof CompoundTag c) {
            Map<String, T> res = new LinkedHashMap<>();
            try {
                for (String k : c.getAllKeys()) {
                    res.put(k, parser.apply(c.getString(k)));
                }
            } catch (IllegalArgumentException ex) {
                return Optional.empty();
            }
            return Optional.of(res);
        }
        return Optional.empty();
    }

    private static <T> void writeMap(FriendlyByteBuf buf, Map<String, T> map, BiConsumer<FriendlyByteBuf, T> writer) {
        buf.writeVarInt(map.size());
        map.forEach((k, v) -> {
            buf.writeUtf(k, Short.MAX_VALUE);
            writer.accept(buf, v);
        });
    }

    protected static <T> Map<String, T> mapFromNetwork(FriendlyByteBuf buf, Function<FriendlyByteBuf, T> reader) {
        int n = buf.readVarInt();
        Map<String, T> res = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            String k = buf.readUtf(Short.MAX_VALUE);
            res.put(k, reader.apply(buf));
        }
        return res;
    }

    public static class ToInteger extends StringMapProperty<Integer> {
        public ToInteger(ResourceLocation id, Map<String, Integer> defaultValue) {
            super(id, () -> defaultValue, TeamPropertyType.INT_MAP, Integer::parseInt,
                    (b, v) -> b.writeVarInt(v), FriendlyByteBuf::readVarInt);
        }

        static ToInteger fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
            return new ToInteger(id, mapFromNetwork(buf, FriendlyByteBuf::readVarInt));
        }
    }

    public static class ToBoolean extends StringMapProperty<Boolean> {
        public ToBoolean(ResourceLocation id, Map<String, Boolean> defaultValue) {
            super(id, () -> defaultValue, TeamPropertyType.BOOL_MAP, Boolean::parseBoolean,
                    (b, v) -> b.writeBoolean(v), FriendlyByteBuf::readBoolean);
        }

        static ToBoolean fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
            return new ToBoolean(id, mapFromNetwork(buf, FriendlyByteBuf::readBoolean));
        }
    }

    public static class ToString extends StringMapProperty<String> {
        public ToString(ResourceLocation id, Map<String, String> defaultValue) {
            super(id, () -> defaultValue, TeamPropertyType.STRING_MAP, Function.identity(),
                    (b, v) -> b.writeUtf(v, Short.MAX_VALUE), b -> b.readUtf(Short.MAX_VALUE));
        }

        static ToString fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
            return new ToString(id, mapFromNetwork(buf, b -> b.readUtf(Short.MAX_VALUE)));
        }
    }
}
