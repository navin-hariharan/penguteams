package dev.penguteams.teams.api.property;

import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** A property together with one (mutable) value. */
public final class TeamPropertyValue<T> {
    private final TeamProperty<T> property;
    private T value;

    public TeamPropertyValue(TeamProperty<T> property, T value) {
        this.property = property;
        this.value = value;
    }

    public TeamPropertyValue(TeamProperty<T> property) {
        this(property, property.getDefaultValue());
    }

    public static <X> TeamPropertyValue<X> fromNetwork(TeamProperty<X> property, RegistryFriendlyByteBuf buf) {
        return new TeamPropertyValue<>(property, property.readValue(buf));
    }

    public static <X> TeamPropertyValue<X> fromNBT(TeamProperty<X> property, Tag tag) {
        return new TeamPropertyValue<>(property, property.fromNBT(tag).orElseGet(property::getDefaultValue));
    }

    public static <X> TeamPropertyValue<X> createDefaultValue(TeamProperty<X> property) {
        return new TeamPropertyValue<>(property);
    }

    public TeamProperty<T> getProperty() {
        return property;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }

    /** Independent copy (collection values are copied too). */
    public TeamPropertyValue<T> copy() {
        return new TeamPropertyValue<>(property, property.copyValue(value));
    }

    @Override
    public String toString() {
        return property.getId() + ":" + value;
    }
}
