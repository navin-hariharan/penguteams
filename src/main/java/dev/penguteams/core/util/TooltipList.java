package dev.penguteams.core.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/**
 * Lines collected for a GUI tooltip, plus styling hints used by the renderer.
 */
public class TooltipList {
    private static final int DEFAULT_BG = 0xF0100010;
    private static final int DEFAULT_BORDER = 0x505000FF;

    private final List<Component> lines = new ArrayList<>();
    public int backgroundColor = DEFAULT_BG;
    public int borderColorStart = DEFAULT_BORDER;
    public int borderColorEnd = darker(DEFAULT_BORDER);
    public int maxWidth = 0;
    public int xOffset = 0;
    public int yOffset = 0;

    private static int darker(int c) {
        return ((c & 0xFEFEFE) >> 1) | (c & 0xFF000000);
    }

    public boolean shouldRender() {
        return !lines.isEmpty();
    }

    public void reset() {
        lines.clear();
        backgroundColor = DEFAULT_BG;
        borderColorStart = DEFAULT_BORDER;
        borderColorEnd = darker(DEFAULT_BORDER);
        maxWidth = 0;
        xOffset = 0;
        yOffset = 0;
    }

    public void add(Component c) {
        lines.add(c);
    }

    public void addAll(List<? extends Component> c) {
        lines.addAll(c);
    }

    public void blankLine() {
        lines.add(Component.empty());
    }

    public void styledString(String text, Style style) {
        lines.add(Component.literal(text).withStyle(style));
    }

    public void styledString(String text, ChatFormatting format) {
        lines.add(Component.literal(text).withStyle(format));
    }

    public void string(String text) {
        lines.add(Component.literal(text));
    }

    public void translate(String key, Object... args) {
        lines.add(Component.translatable(key, args));
    }

    public List<Component> getLines() {
        return lines;
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }
}
