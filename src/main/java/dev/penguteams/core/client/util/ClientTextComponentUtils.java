package dev.penguteams.core.client.util;

import dev.penguteams.core.util.StringUtils;
import dev.penguteams.core.util.TextComponentParser;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Map;

/**
 * Client-side text parsing: {@link TextComponentParser} formatting codes, plus {@code {...}} elements
 * resolved here: translation keys, {@code {image:<icon> width:.. height:.. align:.. fit:.. text:..}},
 * and {@code {open_url:<url> text:<text>}}.
 */
public final class ClientTextComponentUtils {
    private ClientTextComponentUtils() {
    }

    public static Component parse(String text) {
        return TextComponentParser.parse(text, ClientTextComponentUtils::resolve);
    }

    private static Component resolve(String s) {
        if (s.isEmpty()) {
            return Component.empty();
        }
        if (s.indexOf(':') >= 0) {
            Map<String, String> props = StringUtils.splitProperties(s);
            if (props.containsKey("image")) {
                ImageComponent img = ImageComponent.create(props.get("image"),
                        parseInt(props.get("width"), 100), parseInt(props.get("height"), 100),
                        ImageComponent.ImageAlign.byName(props.getOrDefault("align", "center")),
                        "true".equals(props.get("fit")), props.getOrDefault("click_action", ""));
                MutableComponent out = MutableComponent.create(img);
                if (props.containsKey("text")) {
                    out.withStyle(Style.EMPTY.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, parse(props.get("text")))));
                }
                return out;
            }
            if (props.containsKey("open_url")) {
                return parse(props.getOrDefault("text", props.get("open_url"))).copy()
                        .withStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, props.get("open_url"))));
            }
        }
        return parse(I18n.get(s));
    }

    private static int parseInt(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    /** Cuts text to fit {@code maxWidth}, appending "..." when shortened. */
    public static FormattedText ellipsize(Font font, FormattedText text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        int dots = font.width(CommonComponents.ELLIPSIS);
        if (dots >= maxWidth) {
            return font.substrByWidth(text, maxWidth);
        }
        return FormattedText.composite(font.substrByWidth(text, maxWidth - dots), CommonComponents.ELLIPSIS);
    }
}
