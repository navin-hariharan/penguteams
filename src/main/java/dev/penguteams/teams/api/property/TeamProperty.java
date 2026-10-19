package dev.penguteams.teams.api.property;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Definition of a team property: id, default value and how values are parsed, saved (NBT, keyed by the
 * id string in the team's {@code properties} tag) and sent over the network.
 * <p>
 * Flags: {@link #syncToAll()} – value is sent to every client (not only the team's members);
 * {@link #hidden()} – not shown in the settings GUI and not accepted from GUI edits;
 * {@link #notPlayerEditable()} – shown read-only, refused by GUI edits and the {@code settings} commands.
 * <p>
 * Properties are equal when their ids are equal. Register a property for all teams by adding it in a
 * {@link dev.penguteams.teams.api.event.TeamCollectPropertiesEvent} listener.
 */
public abstract class TeamProperty<T> {
    protected final ResourceLocation id;
    private final Supplier<T> defaultValue;
    private boolean playerEditable = true;
    private boolean syncToAll = false;
    private boolean hidden = false;

    protected TeamProperty(ResourceLocation id, Supplier<T> defaultValue) {
        this.id = id;
        this.defaultValue = defaultValue;
    }

    protected TeamProperty(ResourceLocation id, T defaultValue) {
        this(id, () -> defaultValue);
    }

    public abstract TeamPropertyType<T> getType();

    public ResourceLocation getId() {
        return id;
    }

    public T getDefaultValue() {
        return copyValue(defaultValue.get());
    }

    public boolean isPlayerEditable() {
        return playerEditable;
    }

    public TeamProperty<T> notPlayerEditable() {
        playerEditable = false;
        return this;
    }

    public boolean isHidden() {
        return hidden;
    }

    public TeamProperty<T> hidden() {
        hidden = true;
        return this;
    }

    public boolean shouldSyncToAll() {
        return syncToAll;
    }

    public TeamProperty<T> syncToAll() {
        syncToAll = true;
        return this;
    }

    /** {@code <prefix>.<namespace>.<path>}, e.g. {@code penguteamsconfig.penguteams.color}. */
    public String getTranslationKey(String prefix) {
        return prefix + "." + id.getNamespace() + "." + id.getPath();
    }

    /** Parses user/command input; empty if invalid. */
    public abstract Optional<T> fromString(String string);

    /** Writes this definition's type-specific data (default value, limits...) for the client. */
    public abstract void write(RegistryFriendlyByteBuf buf);

    public String toString(T value) {
        return String.valueOf(value);
    }

    /**
     * Copy of a value that can be modified independently (collections are copied). Values are copied
     * whenever a property collection is copied.
     */
    public T copyValue(T value) {
        return value;
    }

    public void writeValue(RegistryFriendlyByteBuf buf, T value) {
        buf.writeUtf(toString(value), Short.MAX_VALUE);
    }

    public T readValue(RegistryFriendlyByteBuf buf) {
        return fromString(buf.readUtf(Short.MAX_VALUE)).orElseGet(this::getDefaultValue);
    }

    public Tag toNBT(T value) {
        return StringTag.valueOf(toString(value));
    }

    public Optional<T> fromNBT(Tag tag) {
        return fromString(tag.getAsString());
    }

    /**
     * Client only: adds an editor for this property to the team settings screen. Returns null when the
     * property can't be edited in the GUI.
     */
    @Nullable
    public ConfigValue<?> config(ConfigGroup config, TeamPropertyValue<T> value) {
        return null;
    }

    @Override
    public final boolean equals(Object o) {
        return o == this || o instanceof TeamProperty<?> p && id.equals(p.id);
    }

    @Override
    public final int hashCode() {
        return id.hashCode();
    }

    @Override
    public final String toString() {
        return id.toString();
    }
}
