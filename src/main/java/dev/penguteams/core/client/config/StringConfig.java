package dev.penguteams.core.client.config;

import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Free text, optionally constrained by a regex that must match the whole string. */
public class StringConfig extends ConfigFromString<String> {
    public static final Color4I COLOR = Color4I.rgb(0xFFAA49);
    @Nullable
    public final Pattern pattern;

    public StringConfig(@Nullable Pattern pattern) {
        this.pattern = pattern;
        defaultValue = "";
        value = "";
    }

    public StringConfig() {
        this(null);
    }

    @Override
    public Color4I getColor(@Nullable String v) {
        return COLOR;
    }

    @Override
    public boolean parse(@Nullable Consumer<String> callback, String s) {
        return (pattern == null || pattern.matcher(s).matches()) && okValue(callback, s);
    }

    @Override
    public Component getStringForGUI(@Nullable String v) {
        return v == null ? NULL_TEXT : Component.literal("\"" + v + "\"");
    }

    @Override
    public void addInfo(TooltipList list) {
        if (value != null && !value.equals(defaultValue)) {
            list.add(Component.translatable("config.group.value").append(": ").withStyle(ChatFormatting.AQUA)
                    .append(Component.literal("\"" + value + "\"").withStyle(ChatFormatting.WHITE)));
        }
        super.addInfo(list);
        if (pattern != null) {
            list.add(info("Regex", pattern.pattern()));
        }
    }
}
