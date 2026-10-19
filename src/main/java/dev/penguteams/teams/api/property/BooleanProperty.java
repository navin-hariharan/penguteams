package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.function.Supplier;

public class BooleanProperty extends TeamProperty<Boolean> {
    public BooleanProperty(ResourceLocation id, Supplier<Boolean> def) {
        super(id, def);
    }

    public BooleanProperty(ResourceLocation id, Boolean def) {
        this(id, () -> def);
    }

    static BooleanProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        return new BooleanProperty(id, buf.readBoolean());
    }

    @Override
    public TeamPropertyType<Boolean> getType() {
        return TeamPropertyType.BOOLEAN;
    }

    @Override
    public Optional<Boolean> fromString(String string) {
        return switch (string) {
            case "true" -> Optional.of(Boolean.TRUE);
            case "false" -> Optional.of(Boolean.FALSE);
            default -> Optional.empty();
        };
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(getDefaultValue());
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, Boolean value) {
        buf.writeBoolean(value);
    }

    @Override
    public Boolean readValue(RegistryFriendlyByteBuf buf) {
        return buf.readBoolean();
    }

    @Override
    public Tag toNBT(Boolean value) {
        return ByteTag.valueOf(value);
    }

    @Override
    public Optional<Boolean> fromNBT(Tag tag) {
        if (tag instanceof NumericTag n) {
            return Optional.of(n.getAsByte() == 1);
        }
        return Optional.empty();
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<Boolean> value) {
        return config.addBool(id.getPath(), value.getValue(), value::setValue, getDefaultValue());
    }
}
