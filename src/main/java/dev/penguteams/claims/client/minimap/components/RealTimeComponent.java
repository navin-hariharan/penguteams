package dev.penguteams.claims.client.minimap.components;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import dev.penguteams.claims.api.client.minimap.TranslatedOption;
import dev.penguteams.core.config.NameMap;

import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.Set;

/** The computer's clock. Option: 24 or 12 hour format. */
public class RealTimeComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("real_time");

    public enum TimeMode {
        TWENTY_FOUR,
        TWELVE;

        public static final NameMap<TimeMode> NAME_MAP = NameMap.of(TWENTY_FOUR, values()).baseNameKey("penguteams.claims.time_mode").create();
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        LocalTime now = LocalTime.now();
        boolean h24 = context.getSetting(this).equals(TimeMode.TWENTY_FOUR.name());
        drawCenteredText(font, graphics, Component.literal(formatTime(now.getHour(), now.getMinute(), h24)), 0);
    }

    @Override
    public Set<TranslatedOption> getConfigComponents() {
        Set<TranslatedOption> set = new LinkedHashSet<>();
        for (TimeMode m : TimeMode.values()) {
            set.add(new TranslatedOption(m.name(), "penguteams.claims.time_mode." + TimeMode.NAME_MAP.getName(m)));
        }
        return set;
    }

    static String formatTime(int hours, int minutes, boolean h24) {
        if (h24) {
            return String.format("%02d:%02d", hours, minutes);
        }
        int h = hours % 12 == 0 ? 12 : hours % 12;
        return String.format("%2d:%02d %s", h, minutes, hours >= 12 ? "PM" : "AM");
    }
}
