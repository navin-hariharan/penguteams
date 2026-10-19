package dev.penguteams.core.snbt;

import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@link CompoundTag} that remembers insertion order and carries formatting hints for the SNBT
 * writer: comments above keys, boolean literals, and single-line output.
 */
public class SNBTCompoundTag extends CompoundTag {
    public static final StreamCodec<FriendlyByteBuf, SNBTCompoundTag> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SNBTCompoundTag decode(FriendlyByteBuf buf) {
            SNBTCompoundTag tag = SNBTNet.readCompound(buf);
            return tag == null ? new SNBTCompoundTag() : tag;
        }

        @Override
        public void encode(FriendlyByteBuf buf, SNBTCompoundTag tag) {
            SNBTNet.writeCompound(buf, tag);
        }
    };

    boolean singleLine = false;
    @Nullable
    private Map<String, SNBTTagProperties> properties;

    public SNBTCompoundTag() {
        super(new LinkedHashMap<>());
    }

    /**
     * Wraps (shallowly) any tag as an SNBT compound. Non-compound tags yield an empty compound.
     */
    public static SNBTCompoundTag of(@Nullable Tag tag) {
        if (tag instanceof SNBTCompoundTag s) {
            return s;
        }
        SNBTCompoundTag result = new SNBTCompoundTag();
        if (tag instanceof CompoundTag c) {
            for (String key : c.getAllKeys()) {
                result.put(key, c.get(key));
            }
        }
        return result;
    }

    SNBTTagProperties getOrCreateProperties(String key) {
        if (properties == null) {
            properties = new HashMap<>();
        }
        return properties.computeIfAbsent(key, k -> new SNBTTagProperties());
    }

    SNBTTagProperties getProperties(String key) {
        if (properties == null) {
            return SNBTTagProperties.DEFAULT;
        }
        SNBTTagProperties p = properties.get(key);
        return p == null ? SNBTTagProperties.DEFAULT : p;
    }

    /** Sets the comment written above {@code key}; lines are joined with newlines. Empty input is ignored. */
    public void comment(String key, String... lines) {
        if (lines.length > 0) {
            comment(key, String.join("\n", lines));
        }
    }

    public void comment(String key, @Nullable String comment) {
        if (comment != null && !comment.trim().isEmpty()) {
            getOrCreateProperties(key).comment = comment;
        }
    }

    /** Writes this whole compound on a single line. */
    public void singleLine() {
        singleLine = true;
    }

    /** Writes the value stored under {@code key} on a single line. */
    public void singleLine(String key) {
        getOrCreateProperties(key).singleLine = true;
    }

    @Override
    public void putBoolean(String key, boolean value) {
        getOrCreateProperties(key).valueType = value ? SNBTTagProperties.BOOL_TRUE : SNBTTagProperties.BOOL_FALSE;
        super.putBoolean(key, value);
    }

    public boolean isBoolean(String key) {
        return getProperties(key).valueType != SNBTTagProperties.PLAIN;
    }

    /**
     * Returns the child compound as an SNBT compound. A plain child compound is converted and stored
     * back so later edits to the returned tag are reflected in this one.
     */
    @Override
    public SNBTCompoundTag getCompound(String key) {
        Tag t = get(key);
        if (t instanceof SNBTCompoundTag s) {
            return s;
        } else if (t instanceof CompoundTag c) {
            SNBTCompoundTag s = of(c);
            put(key, s);
            return s;
        }
        return new SNBTCompoundTag();
    }

    /** All elements of the collection tag under {@code key} that are instances of {@code type}. */
    @SuppressWarnings("unchecked")
    public <T extends Tag> List<T> getList(String key, Class<T> type) {
        if (!(get(key) instanceof CollectionTag<?> coll) || coll.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> out = new ArrayList<>(coll.size());
        for (Tag t : coll) {
            if (type.isInstance(t)) {
                out.add((T) t);
            }
        }
        return out;
    }

    /**
     * Deep merge: child compounds are merged recursively, other values copied when absent here or when
     * {@code overwrite} is set.
     */
    public CompoundTag merge(CompoundTag other, boolean overwrite) {
        for (String key : other.getAllKeys()) {
            Tag t = other.get(key);
            if (t == null || (!overwrite && contains(key))) {
                continue;
            }
            if (t instanceof CompoundTag otherChild && contains(key, Tag.TAG_COMPOUND)) {
                getCompound(key).merge(otherChild, overwrite);
            } else {
                put(key, t.copy());
            }
        }
        return this;
    }

    @Override
    public SNBTCompoundTag copy() {
        SNBTCompoundTag c = new SNBTCompoundTag();
        for (String key : getAllKeys()) {
            Tag t = get(key);
            if (t != null) {
                c.put(key, t.copy());
            }
        }
        c.singleLine = singleLine;
        if (properties != null) {
            for (Map.Entry<String, SNBTTagProperties> e : properties.entrySet()) {
                c.getOrCreateProperties(e.getKey());
                c.properties.put(e.getKey(), e.getValue().copy());
            }
        }
        return c;
    }
}
