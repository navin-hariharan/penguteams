package dev.penguteams.core.snbt.config;

import dev.penguteams.core.snbt.SNBTCompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** A string → string map stored as a compound. Not shown in the GUI unless a subclass overrides createClientConfig. */
public class StringMapValue extends BaseValue<Map<String, String>> {
    public StringMapValue(@Nullable SNBTConfig parent, String key, Map<String, String> def) {
        super(parent, key, def);
        super.set(new HashMap<>(def));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        if (!comment.isEmpty()) {
            tag.comment(key, commentWith());
        }
        SNBTCompoundTag map = new SNBTCompoundTag();
        get().forEach(map::putString);
        tag.put(key, map);
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        SNBTCompoundTag c = tag.getCompound(key);
        Map<String, String> map = new HashMap<>();
        for (String k : c.getAllKeys()) {
            map.put(k, c.getString(k));
        }
        set(map);
    }
}
