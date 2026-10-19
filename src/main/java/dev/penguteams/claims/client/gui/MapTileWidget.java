package dev.penguteams.claims.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.claims.client.map.MapRegion;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.opengl.GL11;

/** One region's rendered map image on the large map / claim screen. */
public class MapTileWidget extends Widget {
    public final MapRegion region;

    public MapTileWidget(RegionMapPanel panel, MapRegion region) {
        super(panel);
        this.region = region;
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        int id = region.getRenderedMapImageTextureId();
        if (!region.isMapImageLoaded()) {
            return;
        }
        RenderSystem.bindTextureForSetup(id);
        int filter = w * Minecraft.getInstance().getWindow().getGuiScale() < 512D ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        RenderSystem.setShaderTexture(0, id);
        GuiHelper.drawTexturedRect(graphics, x, y, w, h, Color4I.WHITE, 0F, 0F, 1F, 1F);
    }
}
