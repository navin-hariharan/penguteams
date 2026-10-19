package dev.penguteams.core.client.config;

import dev.penguteams.core.client.config.ui.EditConfigListScreen;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A list whose elements are edited with the element config type {@code CV}. */
public class ListConfig<E, CV extends ConfigValue<E>> extends ConfigValue<List<E>> {
    public static final Component EMPTY_LIST = Component.literal("[]");
    public static final Color4I COLOR = Color4I.rgb(0xFFAA49);
    private static final int TOOLTIP_LIMIT = 10;

    private final CV type;

    public ListConfig(CV type) {
        this.type = type;
        defaultValue = List.of();
        value = new ArrayList<>();
    }

    public CV getType() {
        return type;
    }

    @Override
    public List<E> copy(List<E> v) {
        List<E> out = new ArrayList<>(v.size());
        for (E e : v) {
            out.add(type.copy(e));
        }
        return out;
    }

    @Override
    public Color4I getColor(@Nullable List<E> v) {
        return COLOR;
    }

    @Override
    public void addInfo(TooltipList list) {
        List<E> v = getValue();
        if (v != null && !v.isEmpty()) {
            list.add(info("List"));
            addEntries(list, v);
        }
        List<E> def = getDefaultValue();
        if (def != null && !def.isEmpty()) {
            if (v != null && !v.isEmpty()) {
                list.blankLine();
            }
            list.add(info("Default"));
            addEntries(list, def);
        }
    }

    private void addEntries(TooltipList list, List<E> entries) {
        for (int i = 0; i < entries.size(); i++) {
            if (i >= TOOLTIP_LIMIT) {
                list.add(Component.literal("... " + (entries.size() - i) + " more ...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                return;
            }
            list.add(type.getStringForGUI(entries.get(i)));
        }
    }

    @Override
    public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
        new EditConfigListScreen<>(this, callback).openGui();
    }

    @Override
    public Component getStringForGUI(@Nullable List<E> v) {
        if (v == null) {
            return NULL_TEXT;
        }
        if (v.isEmpty()) {
            return EMPTY_LIST;
        }
        Component size = v.size() == 1 ? Component.translatable("penguteams.core.gui.listSize1") : Component.translatable("penguteams.core.gui.listSize", v.size());
        return Component.literal("[ ").append(size.copy().withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY)).append(" ]");
    }
}
