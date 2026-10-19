package dev.penguteams.core.client.icon;

import com.mojang.blaze3d.platform.NativeImage;
import dev.penguteams.PenguTeams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * An 8x8 "face" painted at runtime from two colours (normally an entity's spawn-egg colours):
 * the primary colour as the head with a darker rim, the secondary colour for eyes and markings.
 * The pattern is varied slightly per entity id so similar eggs don't look identical.
 */
public class GeneratedFaceIcon extends Icon {
    private final ResourceLocation entityId;
    private final int primary;
    private final int secondary;
    private final boolean hostile;
    private ResourceLocation textureId;

    public GeneratedFaceIcon(ResourceLocation entityId, int primaryRgb, int secondaryRgb, boolean hostile) {
        this.entityId = entityId;
        this.primary = primaryRgb & 0xFFFFFF;
        this.secondary = secondaryRgb & 0xFFFFFF;
        this.hostile = hostile;
    }

    private static int shade(int rgb, float f) {
        int r = Math.min(255, Math.max(0, (int) (((rgb >> 16) & 255) * f)));
        int g = Math.min(255, Math.max(0, (int) (((rgb >> 8) & 255) * f)));
        int b = Math.min(255, Math.max(0, (int) ((rgb & 255) * f)));
        return (r << 16) | (g << 8) | b;
    }

    /** NativeImage stores ABGR. */
    private static int abgr(int rgb) {
        return 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
    }

    private NativeImage paint() {
        NativeImage img = new NativeImage(8, 8, true);
        int rim = shade(primary, 0.7F);
        int light = shade(primary, 1.15F);
        int mark = shade(secondary, 0.85F);
        int seed = entityId.hashCode();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int c = primary;
                if (x == 0 || y == 0 || x == 7 || y == 7) {
                    c = rim;
                } else if (y == 1 && x > 1 && x < 6) {
                    c = light;
                }
                img.setPixelRGBA(x, y, abgr(c));
            }
        }
        // markings: a few secondary-coloured pixels on the forehead/cheeks, chosen from the id hash
        int[][] spots = {{2, 2}, {5, 2}, {1, 5}, {6, 5}, {3, 1}, {4, 1}, {2, 6}, {5, 6}};
        for (int i = 0; i < spots.length; i++) {
            if (((seed >> i) & 1) == 1) {
                img.setPixelRGBA(spots[i][0], spots[i][1], abgr(mark));
            }
        }
        // eyes
        int eyeY = 3 + ((seed >> 9) & 1);
        int eye = hostile ? 0xE02020 : secondary;
        img.setPixelRGBA(2, eyeY, abgr(eye));
        img.setPixelRGBA(5, eyeY, abgr(eye));
        img.setPixelRGBA(2, eyeY + 1, abgr(shade(eye, 0.6F)));
        img.setPixelRGBA(5, eyeY + 1, abgr(shade(eye, 0.6F)));
        // mouth
        int mouth = shade(primary, 0.5F);
        img.setPixelRGBA(3, 6, abgr(mouth));
        img.setPixelRGBA(4, 6, abgr(mouth));
        return img;
    }

    private ResourceLocation texture() {
        if (textureId == null) {
            textureId = PenguTeams.id("generated_face/" + entityId.getNamespace() + "/" + entityId.getPath());
            Minecraft.getInstance().getTextureManager().register(textureId, new DynamicTexture(paint()));
        }
        return textureId;
    }

    @Override
    public void draw(GuiGraphics graphics, int x, int y, int w, int h) {
        new ImageIcon(texture()).draw(graphics, x, y, w, h);
    }

    /** Frees the texture (called when the face cache is cleared on resource reload). */
    void release() {
        if (textureId != null) {
            Minecraft.getInstance().getTextureManager().release(textureId);
            textureId = null;
        }
    }

    @Override
    public String toString() {
        return "generated_face:" + entityId;
    }
}
