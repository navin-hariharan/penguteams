package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.function.Supplier;

/** An RGB colour; saved as the colour's string form ({@code "#RRGGBB"}). */
public class ColorProperty extends TeamProperty<Color4I> {
    public ColorProperty(ResourceLocation id, Supplier<Color4I> def) {
        super(id, def);
    }

    public ColorProperty(ResourceLocation id, Color4I def) {
        this(id, () -> def);
    }

    static ColorProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        return new ColorProperty(id, Color4I.rgb(buf.readVarInt()));
    }

    @Override
    public TeamPropertyType<Color4I> getType() {
        return TeamPropertyType.COLOR;
    }

    @Override
    public Optional<Color4I> fromString(String string) {
        Color4I c = Color4I.fromString(string);
        return c.isEmpty() ? Optional.empty() : Optional.of(c);
    }

    @Override
    public String toString(Color4I value) {
        return value.toString();
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(getDefaultValue().rgb());
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<Color4I> value) {
        return config.addColor(id.getPath(), value.getValue(), value::setValue, getDefaultValue());
    }
}
