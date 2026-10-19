package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Optional;
import java.util.function.Supplier;

public class DoubleProperty extends TeamProperty<Double> {
    public final double minValue;
    public final double maxValue;

    public DoubleProperty(ResourceLocation id, Supplier<Double> def, double min, double max) {
        super(id, def);
        minValue = min;
        maxValue = max;
    }

    public DoubleProperty(ResourceLocation id, double def, double min, double max) {
        this(id, () -> def, min, max);
    }

    public DoubleProperty(ResourceLocation id, Supplier<Double> def) {
        this(id, def, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
    }

    static DoubleProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        double def = buf.readDouble();
        double min = buf.readDouble();
        double max = buf.readDouble();
        return new DoubleProperty(id, def, min, max);
    }

    @Override
    public TeamPropertyType<Double> getType() {
        return TeamPropertyType.DOUBLE;
    }

    @Override
    public Optional<Double> fromString(String string) {
        try {
            return Optional.of(Mth.clamp(Double.parseDouble(string.trim()), minValue, maxValue));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(getDefaultValue());
        buf.writeDouble(minValue);
        buf.writeDouble(maxValue);
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, Double value) {
        buf.writeDouble(value);
    }

    @Override
    public Double readValue(RegistryFriendlyByteBuf buf) {
        return buf.readDouble();
    }

    @Override
    public Tag toNBT(Double value) {
        return DoubleTag.valueOf(value);
    }

    @Override
    public Optional<Double> fromNBT(Tag tag) {
        if (tag instanceof NumericTag n) {
            return Optional.of(Mth.clamp(n.getAsDouble(), minValue, maxValue));
        }
        return Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<Double> value) {
        return config.addDouble(id.getPath(), value.getValue(), value::setValue, getDefaultValue(), minValue, maxValue);
    }
}
