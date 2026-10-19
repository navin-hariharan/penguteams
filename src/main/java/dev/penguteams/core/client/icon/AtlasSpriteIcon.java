package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;

/** A sprite on the block/item atlas, e.g. {@code minecraft:item/diamond}. */
public class AtlasSpriteIcon extends Icon implements IResourceIcon {
    private final ResourceLocation id;
    private final Color4I color;

    public AtlasSpriteIcon(ResourceLocation id) {
        this(id, Color4I.WHITE);
    }

    public AtlasSpriteIcon(ResourceLocation id, Color4I color) {
        this.id = id;
        this.color = color;
    }

    public ResourceLocation getId() {
        return id;
    }

    private TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(id);
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        TextureAtlasSprite s = sprite();
        RenderSystem.setShaderTexture(0, s.atlasLocation());
        GuiHelper.drawTexturedRect(graphics, x, y, w, h, color, s.getU0(), s.getV0(), s.getU1(), s.getV1());
    }

    @Override
    public boolean hasPixelBuffer() {
        return true;
    }

    @Override
    @Nullable
    public PixelBuffer createPixelBuffer() {
        ResourceLocation file = id.withPath(p -> "textures/" + p + ".png");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file)) {
            return PixelBuffer.from(in);
        } catch (Exception ex) {
            return null;
        }
    }

    @Override
    public int getPixelBufferFrameCount() {
        return sprite().contents().getFrameCount();
    }

    @Override
    public double aspectRatio() {
        var c = sprite().contents();
        return c.height() == 0 ? 1D : (double) c.width() / c.height();
    }

    @Override
    public AtlasSpriteIcon copy() {
        return new AtlasSpriteIcon(id, color);
    }

    @Override
    public AtlasSpriteIcon withColor(Color4I c) {
        return new AtlasSpriteIcon(id, c);
    }

    @Override
    public AtlasSpriteIcon withTint(Color4I c) {
        return new AtlasSpriteIcon(id, color.withTint(c));
    }

    @Override
    public ResourceLocation getResourceLocation() {
        return id;
    }

    @Override
    public String toString() {
        return id.toString();
    }

    @Override
    public int hashCode() {
        return id.hashCode() * 31 + color.rgba();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof AtlasSpriteIcon a && id.equals(a.id) && color.rgba() == a.color.rgba());
    }
}
