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
import dev.penguteams.teams.api.Team;
import net.minecraft.ChatFormatting;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Owner of the chunk the player is in, or "Wilderness" when configured to show it. */
public class ZoneInfoComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("zone");
    public static final Component WILDERNESS = Component.translatable("wilderness").withStyle(s -> s.withColor(ChatFormatting.DARK_GREEN).withItalic(true));

    public enum ShowWilderness {
        JUST_CLAIMED,
        SHOW_WILDERNESS;

        public static final NameMap<ShowWilderness> NAME_MAP = NameMap.of(SHOW_WILDERNESS, values()).baseNameKey("penguteams.claims.show_wilderness").create();
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    private static Optional<Team> owner(MinimapContext context) {
        return context.mapDimension().getChunkOwner(context.mapChunksPos());
    }

    @Override
    public boolean shouldRender(MinimapContext context) {
        if (owner(context).isPresent()) {
            return true;
        }
        String setting = context.getSetting(this);
        return !setting.isEmpty() && !setting.equals(ShowWilderness.JUST_CLAIMED.name());
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        Optional<Team> team = owner(context);
        if (team.isPresent()) {
            drawCenteredText(font, graphics, team.get().getColoredName(), 0);
        } else if (context.getSetting(this).equals(ShowWilderness.SHOW_WILDERNESS.name())) {
            drawCenteredText(font, graphics, WILDERNESS, 0);
        }
    }

    @Override
    public Set<TranslatedOption> getConfigComponents() {
        Set<TranslatedOption> set = new LinkedHashSet<>();
        for (ShowWilderness m : ShowWilderness.values()) {
            set.add(new TranslatedOption(m.name(), "penguteams.claims.show_wilderness." + ShowWilderness.NAME_MAP.getName(m)));
        }
        return set;
    }
}
