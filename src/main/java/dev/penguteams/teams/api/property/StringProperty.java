package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Free text, optionally restricted to values fully matching a regex. */
public class StringProperty extends TeamProperty<String> {
    @Nullable
    private final Pattern pattern;

    public StringProperty(ResourceLocation id, Supplier<String> def, @Nullable Pattern pattern) {
        super(id, def);
        this.pattern = pattern;
    }

    public StringProperty(ResourceLocation id, Supplier<String> def) {
        this(id, def, null);
    }

    public StringProperty(ResourceLocation id, String def, @Nullable Pattern pattern) {
        this(id, () -> def, pattern);
    }

    public StringProperty(ResourceLocation id, String def) {
        this(id, () -> def);
    }

    static StringProperty fromNetwork(ResourceLocation id, RegistryFriendlyByteBuf buf) {
        String def = buf.readUtf(Short.MAX_VALUE);
        int flags = buf.readVarInt();
        String regex = buf.readUtf(Short.MAX_VALUE);
        return new StringProperty(id, def, regex.isEmpty() ? null : Pattern.compile(regex, flags));
    }

    @Nullable
    public Pattern getPattern() {
        return pattern;
    }

    @Override
    public TeamPropertyType<String> getType() {
        return TeamPropertyType.STRING;
    }

    @Override
    public Optional<String> fromString(String string) {
        return pattern == null || pattern.matcher(string).matches() ? Optional.of(string) : Optional.empty();
    }

    @Override
    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(getDefaultValue(), Short.MAX_VALUE);
        buf.writeVarInt(pattern == null ? 0 : pattern.flags());
        buf.writeUtf(pattern == null ? "" : pattern.pattern(), Short.MAX_VALUE);
    }

    @Override
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<String> value) {
        return config.addString(id.getPath(), value.getValue(), value::setValue, getDefaultValue(), pattern);
    }
}
