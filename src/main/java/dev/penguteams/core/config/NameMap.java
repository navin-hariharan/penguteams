package dev.penguteams.core.config;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.util.StringUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/**
 * An ordered, named set of values (usually an enum) with a default. Each value has a string id
 * (lower-case enum name by default), a display name, an optional colour and (client only) an icon.
 * <pre>
 * NameMap&lt;Mode&gt; NAME_MAP = NameMap.of(Mode.DEFAULT, Mode.values()).baseNameKey("mymod.mode").create();
 * </pre>
 */
public final class NameMap<E> implements Iterable<E> {
    public final E defaultValue;
    public final Map<String, E> map;
    public final List<String> keys;
    public final List<E> values;
    private final Builder<E> builder;

    private NameMap(Builder<E> b) {
        builder = b;
        values = Collections.unmodifiableList(b.values);
        Map<String, E> m = new LinkedHashMap<>();
        for (E v : values) {
            m.put(b.idProvider.apply(v), v);
        }
        map = Collections.unmodifiableMap(m);
        keys = List.copyOf(m.keySet());
        defaultValue = b.defaultValue;
    }

    private NameMap(E def, NameMap<E> other) {
        builder = other.builder;
        values = other.values;
        map = other.map;
        keys = other.keys;
        defaultValue = def;
    }

    public static <T> Builder<T> of(T defaultValue, List<T> values) {
        return new Builder<>(defaultValue, values);
    }

    @SafeVarargs
    public static <T> Builder<T> of(T defaultValue, T... values) {
        return of(defaultValue, Arrays.asList(values));
    }

    public String getName(E value) {
        return builder.idProvider.apply(value);
    }

    public Component getDisplayName(E value) {
        return builder.nameProvider.apply(value);
    }

    public Color4I getColor(E value) {
        return builder.colorProvider == null ? Color4I.empty() : builder.colorProvider.apply(value);
    }

    /** Client only. Empty icon unless the builder was given an icon function. */
    public Icon getIcon(E value) {
        return builder.iconProvider == null ? Icon.empty() : builder.iconProvider.apply(value);
    }

    public boolean hasIcons() {
        return builder.iconProvider != null;
    }

    public NameMap<E> withDefault(E def) {
        return def == defaultValue ? this : new NameMap<>(def, this);
    }

    public int size() {
        return values.size();
    }

    /** Value by id, or the default for null/empty/unknown ids. */
    public E get(@Nullable String id) {
        E v = getNullable(id);
        return v == null ? defaultValue : v;
    }

    @Nullable
    public E getNullable(@Nullable String id) {
        if (id == null || id.isEmpty() || id.charAt(0) == '-') {
            return null;
        }
        return map.get(id);
    }

    public E get(int index) {
        return index < 0 || index >= values.size() ? defaultValue : values.get(index);
    }

    public E offset(E value, int by) {
        return get(MathUtils.mod(getIndex(value) + by, size()));
    }

    public E getNext(E value) {
        return offset(value, 1);
    }

    public E getPrevious(E value) {
        return offset(value, -1);
    }

    public int getIndex(E value) {
        return values.indexOf(value);
    }

    public E getRandom(Random rand) {
        return values.get(rand.nextInt(values.size()));
    }

    public void write(FriendlyByteBuf buf, E value) {
        buf.writeVarInt(getIndex(value));
    }

    public E read(FriendlyByteBuf buf) {
        return get(buf.readVarInt());
    }

    @Override
    public Iterator<E> iterator() {
        return values.iterator();
    }

    public static final class Builder<T> {
        private final T defaultValue;
        private final List<T> values;
        private Function<T, String> idProvider = v -> StringUtils.getID(v, StringUtils.FLAG_ID_FIX | StringUtils.FLAG_ID_ONLY_LOWERCASE);
        private Function<T, Component> nameProvider = v -> Component.literal(idProvider.apply(v));
        @Nullable
        private Function<T, Color4I> colorProvider = null;
        @Nullable
        private Function<T, Icon> iconProvider = null;

        private Builder(T defaultValue, List<T> values) {
            this.defaultValue = defaultValue;
            this.values = values;
        }

        public Builder<T> id(Function<T, String> f) {
            idProvider = f;
            return this;
        }

        public Builder<T> name(Function<T, Component> f) {
            nameProvider = f;
            return this;
        }

        /** Display names from translation keys produced by {@code f}. */
        public Builder<T> nameKey(Function<T, String> f) {
            return name(v -> Component.translatable(f.apply(v)));
        }

        /** Display names from {@code base + "." + id}. */
        public Builder<T> baseNameKey(String base) {
            return name(v -> Component.translatable(base + "." + idProvider.apply(v)));
        }

        public Builder<T> color(Function<T, Color4I> f) {
            colorProvider = f;
            return this;
        }

        /** Client only (the function is only evaluated when an icon is requested). */
        public Builder<T> icon(Function<T, Icon> f) {
            iconProvider = f;
            return this;
        }

        public NameMap<T> create() {
            return new NameMap<>(this);
        }
    }
}
