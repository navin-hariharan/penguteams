package dev.penguteams.core.snbt.config;

import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.config.NameMap;
import dev.penguteams.core.snbt.SNBT;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.SNBTNet;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * A config file (root) or a group inside one. Values are declared once, typically as static fields:
 * <pre>
 * SNBTConfig CONFIG = SNBTConfig.create("mymod-server");
 * SNBTConfig GENERAL = CONFIG.addGroup("general");
 * IntValue LIMIT = GENERAL.addInt("limit", 10, 0, 100).comment("Maximum things");
 * </pre>
 * When written, non-group values come first, then groups, each sorted by key (case-insensitive).
 */
public final class SNBTConfig extends BaseValue<List<BaseValue<?>>> {
    private SNBTConfig(@Nullable SNBTConfig parent, String key) {
        super(parent, key, new ArrayList<>());
    }

    public static SNBTConfig create(String name) {
        return new SNBTConfig(null, name);
    }

    public List<BaseValue<?>> getValues() {
        return defaultValue;
    }

    private List<BaseValue<?>> sortedValues() {
        List<BaseValue<?>> list = new ArrayList<>(defaultValue);
        list.sort((a, b) -> {
            int ga = a instanceof SNBTConfig ? 1 : 0;
            int gb = b instanceof SNBTConfig ? 1 : 0;
            return ga != gb ? Integer.compare(ga, gb) : a.key.compareToIgnoreCase(b.key);
        });
        return list;
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        SNBTCompoundTag target;
        if (parent == null) {
            tag.comment("", commentWith());
            target = tag;
        } else {
            tag.comment(key, commentWith());
            target = new SNBTCompoundTag();
        }
        for (BaseValue<?> v : sortedValues()) {
            v.write(target);
        }
        if (parent != null) {
            tag.put(key, target);
        }
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        SNBTCompoundTag source;
        if (parent == null) {
            source = tag;
        } else if (tag.contains(key, Tag.TAG_COMPOUND)) {
            source = tag.getCompound(key);
        } else {
            return;
        }
        for (BaseValue<?> v : defaultValue) {
            if (source.contains(v.key)) {
                try {
                    v.read(source);
                } catch (Exception ex) {
                    PenguTeams.LOGGER.warn("Ignoring bad value for config entry {}: {}", v, ex.toString());
                }
            }
        }
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        ConfigGroup target = parent == null ? group : group.getOrCreateSubgroup(key, displayOrder);
        defaultValue.stream()
                .filter(v -> !v.excluded)
                .sorted(Comparator.comparingInt(v -> v.displayOrder))
                .forEach(v -> v.createClientConfig(target));
    }

    /** Writes the whole tree (values only) to a buffer, for syncing. */
    public void write(FriendlyByteBuf buf) {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        write(tag);
        SNBTNet.writeCompound(buf, tag);
    }

    public void read(FriendlyByteBuf buf) {
        SNBTCompoundTag tag = SNBTNet.readCompound(buf);
        if (tag != null) {
            read(tag);
        }
    }

    /** Snapshot of the current values as an SNBT compound (with comments). */
    public SNBTCompoundTag toTag() {
        SNBTCompoundTag tag = new SNBTCompoundTag();
        write(tag);
        return tag;
    }

    /** Reads the file if present (keys that exist only), then writes it back so new keys and comments appear. */
    public void load(Path path) {
        SNBTCompoundTag tag = SNBT.read(path);
        if (tag != null) {
            read(tag);
        }
        save(path);
    }

    /**
     * Like {@link #load(Path)} but seeds the file from {@code defaultPath} when missing; if the default
     * file doesn't exist either, an empty one with the given header comment is created there.
     */
    public void load(Path path, Path defaultPath, Supplier<String[]> headerComment) {
        if (Files.exists(defaultPath)) {
            if (!Files.exists(path)) {
                try {
                    Files.createDirectories(path.toAbsolutePath().getParent());
                    Files.copy(defaultPath, path);
                } catch (IOException ex) {
                    PenguTeams.LOGGER.error("Could not copy default config {} to {}", defaultPath, path, ex);
                }
            }
        } else {
            SNBTConfig empty = SNBTConfig.create(key);
            empty.comment(headerComment.get());
            empty.save(defaultPath);
        }
        load(path);
    }

    /**
     * Writes the file. A failure is logged, never thrown, so a config that can't be written doesn't stop the game.
     *
     * @return whether the file was written
     */
    public boolean save(Path path) {
        try {
            return saveNow(path);
        } catch (RuntimeException | LinkageError ex) {
            PenguTeams.LOGGER.error("Could not save config {} to {}", key, path, ex);
            return false;
        }
    }

    /** @return whether the file was written (errors writing it are logged) */
    public boolean saveNow(Path path) {
        if (parent != null) {
            return parent.saveNow(path);
        }
        return SNBT.write(path, toTag());
    }

    public <T extends BaseValue<?>> T add(T value) {
        defaultValue.add(value);
        return value;
    }

    public SNBTConfig addGroup(String key) {
        return addGroup(key, 0);
    }

    public SNBTConfig addGroup(String key, int displayOrder) {
        SNBTConfig group = new SNBTConfig(this, key);
        group.displayOrder = displayOrder;
        return add(group);
    }

    public BooleanValue addBoolean(String key, boolean def) {
        return add(new BooleanValue(this, key, def));
    }

    public IntValue addInt(String key, int def) {
        return add(new IntValue(this, key, def));
    }

    public IntValue addInt(String key, int def, int min, int max) {
        return addInt(key, def).range(min, max);
    }

    public LongValue addLong(String key, long def) {
        return add(new LongValue(this, key, def));
    }

    public LongValue addLong(String key, long def, long min, long max) {
        return addLong(key, def).range(min, max);
    }

    public DoubleValue addDouble(String key, double def) {
        return add(new DoubleValue(this, key, def));
    }

    public DoubleValue addDouble(String key, double def, double min, double max) {
        return addDouble(key, def).range(min, max);
    }

    public StringValue addString(String key, String def) {
        return add(new StringValue(this, key, def));
    }

    public StringListValue addStringList(String key, List<String> def) {
        return add(new StringListValue(this, key, def));
    }

    public <T> EnumValue<T> addEnum(String key, NameMap<T> nameMap) {
        return add(new EnumValue<>(this, key, nameMap));
    }

    public <T> EnumValue<T> addEnum(String key, NameMap<T> nameMap, T def) {
        return add(new EnumValue<>(this, key, nameMap, def));
    }

    public IntArrayValue addIntArray(String key, int[] def) {
        return add(new IntArrayValue(this, key, def));
    }
}
