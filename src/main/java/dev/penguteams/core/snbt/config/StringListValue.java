package dev.penguteams.core.snbt.config;

import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.SNBTUtils;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** A list of strings; the list instance returned by {@link #get()} is stable and edited in place. */
public class StringListValue extends BaseValue<List<String>> {
    public StringListValue(@Nullable SNBTConfig parent, String key, List<String> def) {
        super(parent, key, List.copyOf(def));
        super.set(new ArrayList<>(def));
    }

    @Override
    public void set(List<String> v) {
        List<String> copy = new ArrayList<>(v);
        get().clear();
        get().addAll(copy);
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        String def = defaultValue.stream().map(SNBTUtils::quoteAndEscape).collect(Collectors.joining(", "));
        tag.comment(key, commentWith("Default: [" + def + "]"));
        ListTag list = new ListTag();
        for (String s : get()) {
            list.add(StringTag.valueOf(s));
        }
        tag.put(key, list);
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        if (tag.get(key) instanceof ListTag list && (list.isEmpty() || list.getElementType() == Tag.TAG_STRING)) {
            List<String> v = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                v.add(list.getString(i));
            }
            set(v);
        }
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.addList(key, get(), new StringConfig(null), "").setCanEdit(enabled.getAsBoolean());
    }
}
