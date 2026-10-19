package dev.penguteams.core.client.config;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * One editable entry in a {@link ConfigGroup}. Holds a working copy of the value; the setter passed
 * to {@link #init} is only called by {@link #applyValue()} when the group is saved.
 * <p>
 * Display name is the translation of {@link #getNameKey()} (defaults to the dotted path); a
 * {@code <key>.tooltip} translation, if present, is shown on hover.
 */
public abstract class ConfigValue<T> implements Comparable<ConfigValue<T>> {
    public static final Component NULL_TEXT = Component.literal("null");

    public String id = "";
    protected T value;
    protected T defaultValue;
    private ConfigGroup group;
    private Consumer<T> setter = v -> {
    };
    private int order = 0;
    private String nameKey = "";
    private Icon icon = Icons.SETTINGS;
    private BooleanSupplier canEdit = () -> true;

    protected static Component info(String key) {
        return Component.literal(key + ":").withStyle(ChatFormatting.AQUA);
    }

    /** "key: value" tooltip line. */
    public static Component info(String key, Object value) {
        Component v = value instanceof Component c ? c : Component.literal(String.valueOf(value));
        return Component.empty().append(Component.literal(key + ": ").withStyle(ChatFormatting.AQUA)).append(v);
    }

    public ConfigValue<T> init(ConfigGroup group, String id, @Nullable T value, Consumer<T> setter, @Nullable T defaultValue) {
        this.group = group;
        this.id = id;
        this.value = value == null ? null : copy(value);
        this.setter = setter;
        this.defaultValue = defaultValue;
        return this;
    }

    /** Changes the working value; returns true if it actually changed. */
    public final boolean setCurrentValue(@Nullable T v) {
        if (isEqual(value, v)) {
            return false;
        }
        value = v;
        return true;
    }

    public ConfigGroup getGroup() {
        return group;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T v) {
        value = v;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(T v) {
        defaultValue = v;
    }

    public boolean isEqual(@Nullable T a, @Nullable T b) {
        return Objects.equals(a, b);
    }

    /** Deep copy for mutable value types. */
    public T copy(T v) {
        return v;
    }

    public final Color4I getColor() {
        return getColor(value);
    }

    public Color4I getColor(@Nullable T v) {
        return Color4I.GRAY;
    }

    public void addInfo(TooltipList list) {
        list.add(info("Default", getStringForGUI(defaultValue)));
    }

    /** Starts editing: toggles, opens an overlay or a selection screen, then reports via the callback. */
    public abstract void onClicked(Widget clicked, MouseButton button, ConfigCallback callback);

    public final Component getStringForGUI() {
        return getStringForGUI(value);
    }

    public Component getStringForGUI(@Nullable T v) {
        return Component.literal(String.valueOf(v));
    }

    public String getPath() {
        if (group == null) {
            return id;
        }
        String p = group.getPath();
        return p.isEmpty() ? id : p + '.' + id;
    }

    public String getNameKey() {
        return nameKey.isEmpty() ? getPath() : nameKey;
    }

    public String getName() {
        return I18n.get(getNameKey());
    }

    public String getTooltip() {
        String k = getNameKey() + ".tooltip";
        return I18n.exists(k) ? I18n.get(k) : "";
    }

    public boolean getCanEdit() {
        return canEdit.getAsBoolean();
    }

    public ConfigValue<T> setCanEdit(boolean e) {
        canEdit = () -> e;
        return this;
    }

    public ConfigValue<T> setCanEdit(BooleanSupplier e) {
        canEdit = e;
        return this;
    }

    public Icon getIcon() {
        return getIcon(value);
    }

    public ConfigValue<T> setIcon(Icon i) {
        icon = i;
        return this;
    }

    public Icon getIcon(@Nullable T v) {
        return icon;
    }

    /** Group order first, then explicit order, then display name. */
    @Override
    public int compareTo(ConfigValue<T> o) {
        if (group != null && o.group != null) {
            int g = group.compareTo(o.group);
            if (g != 0) {
                return g;
            }
        }
        int c = Integer.compare(order, o.order);
        return c != 0 ? c : getName().compareTo(o.getName());
    }

    /** Writes the working value through the setter. */
    public void applyValue() {
        setter.accept(value);
    }
}
