package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Optional;
import java.util.function.Supplier;

public class IntProperty extends TeamProperty<Integer> {
    public final int minValue;
    public final int maxValue;

    public IntProperty(ResourceLocation id, Supplier<Integer> def, int min, int max) {
        super(id, def);
        minValue = min;
        maxValue = max;
    }

    public IntProperty(ResourceLocation id, Supplier<Integer> def) {
        this(id, def, Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public IntProperty(ResourceLocation id, int def, int min, int max) {
        this(id, () -> def, min, max);
    }

    public IntProperty(ResourceLocation id, int def) {
        this(id, () -> def);
    }

    static IntProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        int def = buf.readVarInt();
        int min = buf.readVarInt();
        int max = buf.readVarInt();
        return new IntProperty(id, def, min, max);
    }

    @Override
    public TeamPropertyType<Integer> getType() {
        return TeamPropertyType.INT;
    }

    @Override
    public Optional<Integer> fromString(String string) {
        try {
            return Optional.of(Mth.clamp(Integer.parseInt(string.trim()), minValue, maxValue));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(getDefaultValue());
        buf.writeVarInt(minValue);
        buf.writeVarInt(maxValue);
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, Integer value) {
        buf.writeInt(value);
    }

    @Override
    public Integer readValue(RegistryFriendlyByteBuf buf) {
        return buf.readInt();
    }

    @Override
    public Tag toNBT(Integer value) {
        return IntTag.valueOf(value);
    }

    @Override
    public Optional<Integer> fromNBT(Tag tag) {
        if (tag instanceof NumericTag n) {
            return Optional.of(Mth.clamp(n.getAsInt(), minValue, maxValue));
        }
        return Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<Integer> value) {
        return config.addInt(id.getPath(), value.getValue(), value::setValue, getDefaultValue(), minValue, maxValue);
    }
}
