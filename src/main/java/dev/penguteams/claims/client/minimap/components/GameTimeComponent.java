package dev.penguteams.claims.client.minimap.components;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import dev.penguteams.claims.api.client.minimap.TranslatedOption;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.ItemIcon;
import dev.penguteams.core.config.NameMap;
import net.minecraft.world.item.Items;

import java.util.LinkedHashSet;
import java.util.Set;

/** In-game time of day (day starts at 06:00), or a clock item. */
public class GameTimeComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("game_time");
    private static Icon clockIcon;

    public enum ClockedTimeMode {
        TWENTY_FOUR,
        TWELVE,
        CLOCK;

        public static final NameMap<ClockedTimeMode> NAME_MAP = NameMap.of(TWENTY_FOUR, values()).baseNameKey("penguteams.claims.time_mode").create();
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    private static boolean isClock(MinimapContext context, GameTimeComponent c) {
        return context.getSetting(c).equals(ClockedTimeMode.CLOCK.name());
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        if (isClock(context, this)) {
            if (clockIcon == null) {
                clockIcon = ItemIcon.getItemIcon(Items.CLOCK);
            }
            clockIcon.draw(graphics, -8, 0, 16, 16);
            return;
        }
        if (context.minecraft().level == null) {
            return;
        }
        long t = context.minecraft().level.getDayTime() % 24000L;
        int hours = ((int) (t / 1000L) + 6) % 24;
        int minutes = (int) ((t % 1000L) * 60L / 1000L);
        boolean h24 = context.getSetting(this).equals(ClockedTimeMode.TWENTY_FOUR.name());
        drawCenteredText(font, graphics, Component.literal(RealTimeComponent.formatTime(hours, minutes, h24)), 0);
    }

    @Override
    public int height(MinimapContext context) {
        return isClock(context, this) ? 10 : MinimapInfoComponent.super.height(context);
    }

    @Override
    public Set<TranslatedOption> getConfigComponents() {
        Set<TranslatedOption> set = new LinkedHashSet<>();
        for (ClockedTimeMode m : ClockedTimeMode.values()) {
            set.add(new TranslatedOption(m.name(), "penguteams.claims.time_mode." + ClockedTimeMode.NAME_MAP.getName(m)));
        }
        return set;
    }
}
