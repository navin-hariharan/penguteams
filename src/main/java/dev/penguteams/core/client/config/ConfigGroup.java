package dev.penguteams.core.client.config;

import dev.penguteams.core.config.NameMap;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.net.SyncConfigToServerPayload;
import dev.penguteams.core.snbt.config.SNBTConfig;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A tree of editable values shown by {@code EditConfigScreen}. Values hold working copies; nothing
 * is written back until {@link #save(boolean)} is called with {@code true}.
 * <pre>
 * ConfigGroup group = new ConfigGroup("mymod.settings", accepted -> { if (accepted) saveMySettings(); });
 * group.addBool("enabled", enabled, v -> enabled = v, true);
 * group.getOrCreateSubgroup("limits").addInt("max", max, v -> max = v, 10, 0, 100);
 * new EditConfigScreen(group).openGui();
 * </pre>
 */
public class ConfigGroup implements Comparable<ConfigGroup> {
    private final String id;
    @Nullable
    private final ConfigGroup parent;
    private final Map<String, ConfigValue<?>> values = new LinkedHashMap<>();
    private final Map<String, ConfigGroup> subgroups = new LinkedHashMap<>();
    @Nullable
    private final ConfigCallback savedCallback;
    private final int displayOrder;
    private String nameKey = "";

    private ConfigGroup(String id, @Nullable ConfigGroup parent, @Nullable ConfigCallback savedCallback, int displayOrder) {
        this.id = id;
        this.parent = parent;
        this.savedCallback = savedCallback;
        this.displayOrder = displayOrder;
    }

    public ConfigGroup(String id) {
        this(id, null, null, 0);
    }

    public ConfigGroup(String id, @Nullable ConfigCallback savedCallback) {
        this(id, null, savedCallback, 0);
    }

    /**
     * A group whose acceptance persists an {@link SNBTConfig}: client configs are saved to disk,
     * server configs are sent to the server (operators only; the server re-checks).
     */
    public static ConfigGroup createEditable(SNBTConfig config, String groupName, boolean serverConfig) {
        return new ConfigGroup(groupName, accepted -> {
            if (!accepted) {
                return;
            }
            if (serverConfig) {
                NetworkHelper.sendToServer(SyncConfigToServerPayload.create(config));
            } else {
                ConfigManager.getInstance().editedOnClient(config.key);
                ConfigManager.getInstance().save(config.key);
            }
        });
    }

    /** {@link #createEditable} with the config's values already added. */
    public static ConfigGroup forConfig(SNBTConfig config, String groupName, boolean serverConfig) {
        ConfigGroup g = createEditable(config, groupName, serverConfig);
        config.createClientConfig(g);
        return g;
    }

    public String getId() {
        return id;
    }

    @Nullable
    public ConfigGroup getParent() {
        return parent;
    }

    public String getNameKey() {
        return nameKey.isEmpty() ? getPath() : nameKey;
    }

    public Component getName() {
        return Component.translatable(getNameKey());
    }

    public Component getTooltip() {
        String k = getNameKey() + ".tooltip";
        return I18n.exists(k) ? Component.translatable(k) : Component.empty();
    }

    /** Dotted ids create nested groups ("a.b" = subgroup b of subgroup a). */
    public ConfigGroup getOrCreateSubgroup(String id, int displayOrder) {
        int dot = id.indexOf('.');
        if (dot < 0) {
            return subgroups.computeIfAbsent(id, k -> new ConfigGroup(k, this, null, displayOrder));
        }
        return getOrCreateSubgroup(id.substring(0, dot), displayOrder).getOrCreateSubgroup(id.substring(dot + 1), displayOrder);
    }

    public ConfigGroup getOrCreateSubgroup(String id) {
        return getOrCreateSubgroup(id, 0);
    }

    public <T, CV extends ConfigValue<T>> CV add(String id, CV type, @Nullable T value, Consumer<T> setter, @Nullable T defaultValue) {
        type.init(this, id, value, setter, defaultValue);
        values.put(id, type);
        return type;
    }

    public BooleanConfig addBool(String id, boolean value, Consumer<Boolean> setter, boolean def) {
        return add(id, new BooleanConfig(), value, setter, def);
    }

    public IntConfig addInt(String id, int value, Consumer<Integer> setter, int def, int min, int max) {
        return add(id, new IntConfig(min, max), value, setter, def);
    }

    public LongConfig addLong(String id, long value, Consumer<Long> setter, long def, long min, long max) {
        return add(id, new LongConfig(min, max), value, setter, def);
    }

    public DoubleConfig addDouble(String id, double value, Consumer<Double> setter, double def, double min, double max) {
        return add(id, new DoubleConfig(min, max), value, setter, def);
    }

    public StringConfig addString(String id, String value, Consumer<String> setter, String def, @Nullable Pattern pattern) {
        return add(id, new StringConfig(pattern), value, setter, def);
    }

    public StringConfig addString(String id, String value, Consumer<String> setter, String def) {
        return addString(id, value, setter, def, null);
    }

    public <E> EnumConfig<E> addEnum(String id, E value, Consumer<E> setter, NameMap<E> nameMap, E def) {
        return add(id, new EnumConfig<>(nameMap), value, setter, def);
    }

    public <E> EnumConfig<E> addEnum(String id, E value, Consumer<E> setter, NameMap<E> nameMap) {
        return addEnum(id, value, setter, nameMap, nameMap.defaultValue);
    }

    /** Edits {@code value} in place (it is cleared and refilled on save). */
    public <E, CV extends ConfigValue<E>> ListConfig<E, CV> addList(String id, List<E> value, CV type, E def) {
        return addList(id, value, type, v -> {
            value.clear();
            value.addAll(v);
        }, def);
    }

    public <E, CV extends ConfigValue<E>> ListConfig<E, CV> addList(String id, List<E> value, CV type, Consumer<List<E>> setter, E def) {
        type.setDefaultValue(def);
        return add(id, new ListConfig<>(type), value, setter, List.of());
    }

    public ColorConfig addColor(String id, Color4I value, Consumer<Color4I> setter, Color4I def) {
        return add(id, new ColorConfig(), value, setter, def);
    }

    public final Collection<ConfigValue<?>> getValues() {
        return values.values();
    }

    public final Collection<ConfigGroup> getSubgroups() {
        return subgroups.values();
    }

    public String getPath() {
        return parent == null ? id : parent.getPath() + '.' + id;
    }

    /** Applies (if accepted) every value in this group and its subgroups, then runs the callbacks. */
    public void save(boolean accepted) {
        if (accepted) {
            for (ConfigValue<?> v : values.values()) {
                v.applyValue();
            }
        }
        for (ConfigGroup g : subgroups.values()) {
            g.save(accepted);
        }
        if (savedCallback != null) {
            savedCallback.save(accepted);
        }
    }

    @Override
    public int compareTo(ConfigGroup o) {
        int c = Integer.compare(displayOrder, o.displayOrder);
        return c != 0 ? c : getPath().compareToIgnoreCase(o.getPath());
    }
}
