package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.PixelBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.io.InputStream;
import java.util.Objects;

/** A (region of a) standalone texture file. Supports UV sub-regions, colour, and tiling ({@code tile_size}). */
public class ImageIcon extends Icon implements IResourceIcon {
    public static final ResourceLocation MISSING_IMAGE = PenguTeams.id("textures/core/gui/missing_image.png");

    public final ResourceLocation texture;
    public float minU = 0F;
    public float minV = 0F;
    public float maxU = 1F;
    public float maxV = 1F;
    /** When > 0, the texture repeats every {@code tileSize} GUI pixels instead of stretching. */
    public double tileSize = 0D;
    public Color4I color = Color4I.WHITE;

    public ImageIcon(ResourceLocation texture) {
        this.texture = texture;
    }

    protected void copyInto(ImageIcon icon) {
        icon.minU = minU;
        icon.minV = minV;
        icon.maxU = maxU;
        icon.maxV = maxV;
        icon.tileSize = tileSize;
        icon.color = color;
    }

    @Override
    public ImageIcon copy() {
        ImageIcon icon = new ImageIcon(texture);
        copyInto(icon);
        return icon;
    }

    @Override
    protected void setProperties(IconProperties p) {
        minU = (float) p.getDouble("u0", minU);
        minV = (float) p.getDouble("v0", minV);
        maxU = (float) p.getDouble("u1", maxU);
        maxV = (float) p.getDouble("v1", maxV);
        tileSize = p.getDouble("tile_size", tileSize);
    }

    /** Binds the texture to shader slot 0, registering it on first use. */
    public void bindTexture() {
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        AbstractTexture tex = tm.getTexture(texture, null);
        if (tex == null) {
            tex = new SimpleTexture(texture);
            tm.register(texture, tex);
        }
        RenderSystem.setShaderTexture(0, tex.getId());
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        bindTexture();
        if (tileSize <= 0D) {
            GuiHelper.drawTexturedRect(graphics, x, y, w, h, color, minU, minV, maxU, maxV);
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = graphics.pose().last().pose();
        int r = color.redi(), g = color.greeni(), b = color.bluei(), a = color.alphai();
        float u0 = (float) (x / tileSize), v0 = (float) (y / tileSize);
        float u1 = (float) ((x + w) / tileSize), v1 = (float) ((y + h) / tileSize);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(r, g, b, a);
        buf.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(r, g, b, a);
        buf.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(r, g, b, a);
        buf.addVertex(m, x, y, 0).setUv(u0, v0).setColor(r, g, b, a);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    @Override
    public ImageIcon withColor(Color4I c) {
        ImageIcon icon = copy();
        icon.color = c;
        return icon;
    }

    @Override
    public ImageIcon withTint(Color4I c) {
        return withColor(color.withTint(c));
    }

    @Override
    public ImageIcon withUV(float u0, float v0, float u1, float v1) {
        ImageIcon icon = copy();
        icon.minU = u0;
        icon.minV = v0;
        icon.maxU = u1;
        icon.maxV = v1;
        return icon;
    }

    @Override
    public boolean hasPixelBuffer() {
        return true;
    }

    @Override
    @Nullable
    public PixelBuffer createPixelBuffer() {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture)) {
            return PixelBuffer.from(in);
        } catch (Exception ex) {
            return null;
        }
    }

    @Override
    public double aspectRatio() {
        return maxV == minV ? 1D : (double) (maxU - minU) / (maxV - minV);
    }

    @Override
    public ResourceLocation getResourceLocation() {
        return texture;
    }

    @Override
    public String toString() {
        if (minU == 0F && minV == 0F && maxU == 1F && maxV == 1F && tileSize == 0D) {
            return texture.toString();
        }
        StringBuilder sb = new StringBuilder(texture.toString());
        sb.append("; u0=").append(minU).append("; v0=").append(minV).append("; u1=").append(maxU).append("; v1=").append(maxV);
        if (tileSize > 0D) {
            sb.append("; tile_size=").append(tileSize);
        }
        return sb.toString();
    }

    @Override
    public int hashCode() {
        return Objects.hash(texture, minU, minV, maxU, maxV, tileSize, color.rgba());
    }

    @Override
    public boolean equals(Object o) {
        return o == this || (o instanceof ImageIcon i && i.getClass() == getClass() && texture.equals(i.texture)
                && minU == i.minU && minV == i.minV && maxU == i.maxU && maxV == i.maxV && tileSize == i.tileSize && color.rgba() == i.color.rgba());
    }
}
