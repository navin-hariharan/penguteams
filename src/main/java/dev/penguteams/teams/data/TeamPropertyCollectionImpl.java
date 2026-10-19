package dev.penguteams.teams.data;

import dev.penguteams.teams.api.event.TeamCollectPropertiesEvent;
import dev.penguteams.teams.api.property.TeamProperty;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.api.property.TeamPropertyType;
import dev.penguteams.teams.api.property.TeamPropertyValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Ordered map property → value. On the network each entry carries the property definition too, so the
 * client can use properties it has never seen (e.g. from a server-only mod).
 */
public class TeamPropertyCollectionImpl implements TeamPropertyCollection {
    public static final StreamCodec<RegistryFriendlyByteBuf, TeamPropertyCollection> STREAM_CODEC = StreamCodec.of(
            (buf, props) -> writeEntries(buf, props, p -> true),
            TeamPropertyCollectionImpl::readFromNet
    );

    private final Map<TeamProperty<?>, TeamPropertyValue<?>> values = new LinkedHashMap<>();
    private final Map<ResourceLocation, TeamProperty<?>> byId = new HashMap<>();

    /** Replaces the contents with the defaults of every property registered via the collect event. */
    public void collectProperties() {
        values.clear();
        byId.clear();
        TeamCollectPropertiesEvent.post(p -> putDefault(p));
    }

    private <T> void putDefault(TeamProperty<T> prop) {
        put(prop, new TeamPropertyValue<>(prop));
    }

    private <T> void put(TeamProperty<T> prop, TeamPropertyValue<T> value) {
        values.put(prop, value);
        byId.put(prop.getId(), prop);
    }

    @SuppressWarnings("unchecked")
    private <T> TeamPropertyValue<T> getEntry(TeamProperty<T> prop) {
        return (TeamPropertyValue<T>) values.get(prop);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> void forEach(BiConsumer<TeamProperty<T>, TeamPropertyValue<T>> consumer) {
        for (Map.Entry<TeamProperty<?>, TeamPropertyValue<?>> e : new ArrayList<>(values.entrySet())) {
            consumer.accept((TeamProperty<T>) e.getKey(), (TeamPropertyValue<T>) e.getValue());
        }
    }

    @Override
    public TeamPropertyCollectionImpl copy() {
        return copyIf(p -> true);
    }

    @Override
    public TeamPropertyCollectionImpl copyIf(Predicate<TeamProperty<?>> predicate) {
        TeamPropertyCollectionImpl res = new TeamPropertyCollectionImpl();
        values.forEach((k, v) -> {
            if (predicate.test(k)) {
                res.copyEntry(v);
            }
        });
        return res;
    }

    private <T> void copyEntry(TeamPropertyValue<T> v) {
        put(v.getProperty(), v.copy());
    }

    @Override
    public void updateFrom(TeamPropertyCollection other) {
        other.forEach((key, value) -> set(key, key.copyValue(value.getValue())));
    }

    @Override
    public <T> T get(TeamProperty<T> key) {
        TeamPropertyValue<T> v = getEntry(key);
        return v == null ? key.getDefaultValue() : v.getValue();
    }

    @Override
    public <T> void set(TeamProperty<T> key, T value) {
        TeamPropertyValue<T> v = getEntry(key);
        if (v != null) {
            v.setValue(value);
        } else {
            put(key, new TeamPropertyValue<>(key, value));
        }
    }

    public boolean has(TeamProperty<?> key) {
        return values.containsKey(key);
    }

    @Override
    public int size() {
        return values.size();
    }

    // ---------------------------------------------------------------- network

    public void write(RegistryFriendlyByteBuf buf) {
        writeEntries(buf, this, p -> true);
    }

    private static void writeEntries(RegistryFriendlyByteBuf buf, TeamPropertyCollection props, Predicate<TeamProperty<?>> filter) {
        List<TeamPropertyValue<?>> list = new ArrayList<>();
        props.forEach((k, v) -> {
            if (filter.test(k)) {
                list.add(v);
            }
        });
        buf.writeVarInt(list.size());
        for (TeamPropertyValue<?> v : list) {
            writeEntry(buf, v);
        }
    }

    private static <T> void writeEntry(RegistryFriendlyByteBuf buf, TeamPropertyValue<T> v) {
        TeamPropertyType.write(buf, v.getProperty());
        v.getProperty().writeValue(buf, v.getValue());
    }

    private static TeamPropertyCollection readFromNet(RegistryFriendlyByteBuf buf) {
        TeamPropertyCollectionImpl res = new TeamPropertyCollectionImpl();
        int n = buf.readVarInt();
        for (int i = 0; i < n; i++) {
            res.readEntry(TeamPropertyType.read(buf), buf);
        }
        return res;
    }

    private <T> void readEntry(TeamProperty<T> prop, RegistryFriendlyByteBuf buf) {
        put(prop, TeamPropertyValue.fromNetwork(prop, buf));
    }

    // ---------------------------------------------------------------- NBT

    /** Reads values for the properties already present (unknown keys are ignored). */
    public void read(CompoundTag tag) {
        for (String key : tag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            TeamProperty<?> prop = id == null ? null : byId.get(id);
            if (prop != null) {
                readNbtEntry(prop, tag.get(key));
            }
        }
    }

    private <T> void readNbtEntry(TeamProperty<T> prop, Tag tag) {
        put(prop, TeamPropertyValue.fromNBT(prop, tag));
    }

    public CompoundTag write(CompoundTag tag) {
        values.values().forEach(v -> writeNbtEntry(tag, v));
        return tag;
    }

    private static <T> void writeNbtEntry(CompoundTag tag, TeamPropertyValue<T> v) {
        tag.put(v.getProperty().getId().toString(), v.getProperty().toNBT(v.getValue()));
    }
}
