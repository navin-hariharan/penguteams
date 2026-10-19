package dev.penguteams.core.api;

import net.minecraft.network.chat.TextColor;
import net.neoforged.bus.api.Event;

import java.util.Map;

/**
 * Posted once on {@code NeoForge.EVENT_BUS} during common setup. Register named text colours (e.g.
 * subclasses of {@link dev.penguteams.core.util.text.CustomTextColor}); registered names are then
 * accepted wherever vanilla parses a colour name ({@code TextColor.parseColor}), such as in JSON text.
 */
public class RegisterCustomColorEvent extends Event {
    private final Map<String, TextColor> colors;

    public RegisterCustomColorEvent(Map<String, TextColor> colors) {
        this.colors = colors;
    }

    public void register(String id, TextColor color) {
        colors.put(id, color);
    }

    public Map<String, TextColor> getColors() {
        return colors;
    }
}
