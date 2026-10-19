package dev.penguteams.claims.client.minimap.components;

import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Block coordinates of the player. */
public class PlayerPosInfoComponent implements MinimapInfoComponent {
    public static final ResourceLocation ID = ClaimsAPI.rl("player_pos");

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void render(MinimapContext context, GuiGraphics graphics, Font font) {
        var p = context.playerPos();
        drawCenteredText(font, graphics, Component.literal(Mth.floor(p.x) + " " + Mth.floor(p.y) + " " + Mth.floor(p.z)), 0);
    }
}
