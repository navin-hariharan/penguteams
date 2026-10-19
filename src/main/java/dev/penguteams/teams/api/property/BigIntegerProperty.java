package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigFromString;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Arbitrary precision integer; saved as its decimal string. */
public class BigIntegerProperty extends TeamProperty<BigInteger> {
    public BigIntegerProperty(ResourceLocation id, Supplier<BigInteger> def) {
        super(id, def);
    }

    public BigIntegerProperty(ResourceLocation id, BigInteger def) {
        this(id, () -> def);
    }

    public static TeamProperty<BigInteger> fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        return new BigIntegerProperty(id, new BigInteger(buf.readByteArray()));
    }

    @Override
    public TeamPropertyType<BigInteger> getType() {
        return TeamPropertyType.BIG_INTEGER;
    }

    @Override
    public Optional<BigInteger> fromString(String string) {
        try {
            return Optional.of(new BigInteger(string.trim()));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeByteArray(getDefaultValue().toByteArray());
    }

    @Override
    public void writeValue(RegistryFriendlyByteBuf buf, BigInteger value) {
        buf.writeByteArray(value.toByteArray());
    }

    @Override
    public BigInteger readValue(RegistryFriendlyByteBuf buf) {
        return new BigInteger(buf.readByteArray());
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<BigInteger> value) {
        return config.add(id.getPath(), new BigIntegerConfig(), value.getValue(), value::setValue, getDefaultValue());
    }

    private static final class BigIntegerConfig extends ConfigFromString<BigInteger> {
        @Override
        public boolean parse(@Nullable Consumer<BigInteger> callback, String string) {
            try {
                return okValue(callback, new BigInteger(string.trim()));
            } catch (NumberFormatException ex) {
                return false;
            }
        }
    }
}
