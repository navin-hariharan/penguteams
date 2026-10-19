package dev.penguteams.claims.api.client.minimap;

import dev.penguteams.claims.api.ClaimsAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/** A line (or block) of information drawn under the minimap. Register with {@code ClaimsClientAPI#registerMinimapComponent}. */
public interface MinimapInfoComponent {
    ResourceLocation id();

    /** Draw centred on x = 0, starting at y = 0; the pose stack is already positioned and scaled. */
    void render(MinimapContext context, GuiGraphics graphics, Font font);

    /** Options offered in the minimap info settings screen (right-click). */
    default Set<TranslatedOption> getConfigComponents() {
        return Set.of();
    }

    /** Vertical space to reserve; must match what {@link #render} draws. */
    default int height(MinimapContext context) {
        return computeLineHeight(context.minecraft(), 1) + 1;
    }

    /** Checked every frame; false means no space is reserved. */
    default boolean shouldRender(MinimapContext context) {
        return true;
    }

    default int computeLineHeight(Minecraft minecraft, int lines) {
        float scale = ClaimsAPI.clientApi().getMinimapFontScale();
        return (int) ((minecraft.font.lineHeight + 2) * lines * scale);
    }

    default void drawCenteredText(Font font, GuiGraphics graphics, Component text, int y) {
        int w = font.width(text.getVisualOrderText());
        graphics.drawString(font, text, -w / 2, y, 0xFFFFFFFF, true);
    }

    /** Key {@code minimap.info.<namespace>.<path>.title}. */
    default Component displayName() {
        return Component.translatable("minimap.info." + id().getNamespace() + "." + id().getPath() + ".title");
    }

    /** Key {@code minimap.info.<namespace>.<path>.description}. */
    default Component description() {
        return Component.translatable("minimap.info." + id().getNamespace() + "." + id().getPath() + ".description");
    }
}
