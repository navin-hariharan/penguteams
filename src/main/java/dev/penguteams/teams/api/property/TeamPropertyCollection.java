package dev.penguteams.teams.api.property;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** An ordered set of property values (a team's settings, or a partial update). */
public interface TeamPropertyCollection {
    <T> void forEach(BiConsumer<TeamProperty<T>, TeamPropertyValue<T>> consumer);

    TeamPropertyCollection copy();

    TeamPropertyCollection copyIf(Predicate<TeamProperty<?>> predicate);

    /** Sets every value contained in {@code otherProperties} into this collection. */
    void updateFrom(TeamPropertyCollection otherProperties);

    /** The value, or the property's default if not present. */
    <T> T get(TeamProperty<T> key);

    <T> void set(TeamProperty<T> key, T value);

    int size();
}
