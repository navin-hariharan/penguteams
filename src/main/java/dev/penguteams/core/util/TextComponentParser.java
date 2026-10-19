package dev.penguteams.core.util;

import dev.penguteams.core.util.text.RainbowTextColor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Parses legacy-style formatted text into a {@link Component}:
 * <ul>
 * <li>{@code &x} / {@code §x} — vanilla colour and style codes (0-9, a-f, k-o, r)</li>
 * <li>{@code &#RRGGBB} — any RGB colour</li>
 * <li>{@code &z} — animated rainbow colour (see {@link RainbowTextColor})</li>
 * <li>{@code {name}} — replaced by {@code substitutes.apply("name")} (keeps its hover/click events)</li>
 * <li>{@code \} escapes the next character; a literal "\n" sequence becomes a newline</li>
 * </ul>
 * Errors produce a red component describing the problem instead of throwing.
 */
public final class TextComponentParser {
    public static final Map<Character, ChatFormatting> CODE_TO_FORMATTING = new HashMap<>();
    public static final Map<Character, TextColor> SPECIAL_COLOR_CODES = new HashMap<>();

    static {
        for (ChatFormatting f : ChatFormatting.values()) {
            CODE_TO_FORMATTING.put(f.getChar(), f);
        }
        SPECIAL_COLOR_CODES.put('z', RainbowTextColor.INSTANCE);
    }

    private final String text;
    @Nullable
    private final Function<String, Component> substitutes;
    private final MutableComponent result = Component.literal("");
    private final StringBuilder pending = new StringBuilder();
    private Style style = Style.EMPTY;

    private TextComponentParser(String text, @Nullable Function<String, Component> substitutes) {
        this.text = text;
        this.substitutes = substitutes;
    }

    public static Component parse(String text, @Nullable Function<String, Component> substitutes) {
        Component c;
        try {
            c = new TextComponentParser(text, substitutes).run();
        } catch (FormatError e) {
            return Component.literal(e.getMessage()).withStyle(ChatFormatting.RED);
        } catch (Exception e) {
            return Component.literal(e.toString()).withStyle(ChatFormatting.RED);
        }
        // unwrap pointless empty wrappers
        while (c.getContents() == PlainTextContents.EMPTY && c.getStyle().isEmpty() && c.getSiblings().size() == 1) {
            c = c.getSiblings().get(0);
        }
        return c;
    }

    private Component run() {
        if (text.isEmpty()) {
            return Component.empty();
        }
        String src = text.replace("\\n", "\n");
        if (src.indexOf('&') < 0 && src.indexOf('§') < 0 && src.indexOf('{') < 0) {
            return Component.literal(src);
        }
        int n = src.length();
        int i = 0;
        while (i < n) {
            char c = src.charAt(i);
            if (c == '\\' && i + 1 < n) {
                pending.append(src.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '&' || c == '§') {
                flush();
                if (i + 1 >= n) {
                    throw new FormatError("Formatting code at the end of the text");
                }
                char code = src.charAt(i + 1);
                if (code == '#') {
                    if (i + 8 > n) {
                        throw new FormatError("Incomplete &#RRGGBB colour");
                    }
                    String hex = src.substring(i + 1, i + 8);
                    style = style.withColor(TextColor.parseColor(hex).result().orElse(TextColor.fromRgb(0xFFFFFF)));
                    i += 8;
                    continue;
                }
                if (code == ' ') {
                    throw new FormatError("Whitespace after & must be escaped as \\&");
                }
                ChatFormatting f = CODE_TO_FORMATTING.get(Character.toLowerCase(code));
                if (f != null) {
                    style = f == ChatFormatting.RESET ? Style.EMPTY : style.applyFormat(f);
                } else {
                    TextColor special = SPECIAL_COLOR_CODES.get(code);
                    if (special == null) {
                        throw new FormatError("Unknown formatting code '&" + code + "'");
                    }
                    style = style.withColor(special);
                }
                i += 2;
                continue;
            }
            if (c == '{') {
                int close = src.indexOf('}', i + 1);
                int nextOpen = src.indexOf('{', i + 1);
                if (close < 0) {
                    throw new FormatError("Unclosed '{'");
                }
                if (nextOpen >= 0 && nextOpen < close) {
                    throw new FormatError("Substitutions can't be nested");
                }
                flush();
                substitute(src.substring(i + 1, close));
                i = close + 1;
                continue;
            }
            pending.append(c);
            i++;
        }
        flush();
        return result;
    }

    private void flush() {
        if (pending.length() > 0) {
            result.append(Component.literal(pending.toString()).setStyle(style));
            pending.setLength(0);
        }
    }

    private void substitute(String key) {
        Component sub = substitutes == null ? null : substitutes.apply(key);
        if (sub == null) {
            throw new FormatError("Unknown substitution {" + key + "}");
        }
        Style s = style.withHoverEvent(sub.getStyle().getHoverEvent())
                .withClickEvent(sub.getStyle().getClickEvent())
                .withInsertion(sub.getStyle().getInsertion());
        result.append(Component.literal("").append(sub).withStyle(s));
    }

    private static final class FormatError extends IllegalArgumentException {
        FormatError(String msg) {
            super(msg);
        }
    }
}
