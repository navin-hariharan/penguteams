package dev.penguteams.core.util.text;

import net.minecraft.network.chat.TextColor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Registry consulted by the TextColor mixin when parsing colour names. */
public final class ExtendableTextColor {
    private static final Map<String, TextColor> COLORS = new ConcurrentHashMap<>();

    private ExtendableTextColor() {
    }

    public static Map<String, TextColor> getCustomColors() {
        return COLORS;
    }

    public static void addCustomColor(String id, TextColor color) {
        COLORS.put(id, color);
    }
}
