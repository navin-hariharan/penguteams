package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.SNBTUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * One entry of an {@link SNBTConfig}: a key, a default and a current value, plus comment lines.
 * Subclasses decide how the value is stored in SNBT and how it appears in the config GUI.
 * <p>
 * {@link #createClientConfig(ConfigGroup)} is only ever invoked on the physical client.
 */
public abstract class BaseValue<T> implements Comparable<BaseValue<T>> {
    @Nullable
    public final SNBTConfig parent;
    public final String key;
    protected final T defaultValue;
    protected final List<String> comment = new ArrayList<>(0);
    protected boolean excluded = false;
    protected BooleanSupplier enabled = SNBTUtils.ALWAYS_TRUE;
    protected int displayOrder = 0;
    private T value;

    protected BaseValue(@Nullable SNBTConfig parent, String key, T defaultValue) {
        this.parent = parent;
        this.key = key;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getKey() {
        return key;
    }

    public T get() {
        return value;
    }

    public void set(T v) {
        value = v;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    @SuppressWarnings("unchecked")
    public <E extends BaseValue<T>> E comment(String... lines) {
        comment.addAll(Arrays.asList(lines));
        return (E) this;
    }

    /** Hide this value from the config GUI (it is still read and written). */
    @SuppressWarnings("unchecked")
    public <E extends BaseValue<T>> E excluded() {
        excluded = true;
        return (E) this;
    }

    /** The value is shown greyed out (not editable) in the GUI while the supplier returns false. */
    @SuppressWarnings("unchecked")
    public <E extends BaseValue<T>> E enabled(BooleanSupplier supplier) {
        enabled = supplier;
        return (E) this;
    }

    public boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    public abstract void write(SNBTCompoundTag tag);

    public abstract void read(SNBTCompoundTag tag);

    /** Adds a GUI entry for this value to {@code group}. Client only. Default: not shown. */
    public void createClientConfig(ConfigGroup group) {
    }

    /** Comment lines plus the extra generated lines (used by subclasses when writing). */
    protected String commentWith(String... extra) {
        List<String> lines = new ArrayList<>(comment);
        lines.addAll(Arrays.asList(extra));
        return String.join("\n", lines);
    }

    @Override
    public int compareTo(BaseValue<T> o) {
        int a = this instanceof SNBTConfig ? 1 : 0;
        int b = o instanceof SNBTConfig ? 1 : 0;
        return a != b ? Integer.compare(a, b) : key.compareToIgnoreCase(o.key);
    }

    @Override
    public String toString() {
        return parent == null ? key : parent + "/" + key;
    }
}
