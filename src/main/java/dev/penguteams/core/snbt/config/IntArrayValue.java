package dev.penguteams.core.snbt.config;

import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/** An int array (not shown in the GUI). */
public class IntArrayValue extends BaseValue<int[]> {
    public IntArrayValue(@Nullable SNBTConfig parent, String key, int[] def) {
        super(parent, key, def.clone());
        set(def.clone());
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        tag.comment(key, commentWith("Default: " + Arrays.toString(defaultValue)));
        tag.putIntArray(key, get());
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        set(tag.getIntArray(key));
    }
}
