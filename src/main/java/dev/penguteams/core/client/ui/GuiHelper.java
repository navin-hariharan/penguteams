package dev.penguteams.core.client.ui;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.penguteams.core.icon.Color4I;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Low-level drawing helpers used by widgets and icons.
 */
public final class GuiHelper {
    /** An empty screen, used as the parent of widgets that aren't inside a real screen. */
    public static final BaseScreen BLANK_GUI = new BaseScreen() {
        @Override
        public void addWidgets() {
        }
    };

    private static final Deque<int[]> SCISSORS = new ArrayDeque<>();
    private static final Map<Long, Color4I> SHADE_CACHE = new HashMap<>();

    private GuiHelper() {
    }

    public static void setupDrawing() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableDepthTest();
    }

    public static void playSound(SoundEvent event, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch));
    }

    private static void upload(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** Draws the currently bound shader texture (slot 0) into the rectangle with the given UVs and tint. */
    public static void drawTexturedRect(GuiGraphics graphics, int x, int y, int w, int h, Color4I col, float u0, float v0, float u1, float v1) {
        if (w <= 0 || h <= 0) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        addRectToBufferWithUV(graphics, buffer, x, y, w, h, col, u0, v0, u1, v1);
        upload(buffer);
    }

    public static void addRectToBufferWithUV(GuiGraphics graphics, BufferBuilder buffer, int x, int y, int w, int h, Color4I col, float u0, float v0, float u1, float v1) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Matrix4f m = graphics.pose().last().pose();
        int r = col.redi(), g = col.greeni(), b = col.bluei(), a = col.alphai();
        buffer.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(r, g, b, a);
        buffer.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(r, g, b, a);
        buffer.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(r, g, b, a);
        buffer.addVertex(m, x, y, 0).setUv(u0, v0).setColor(r, g, b, a);
    }

    /** Fills a rectangle (no-op for empty colours). */
    public static void fill(GuiGraphics graphics, int x, int y, int w, int h, Color4I col) {
        if (w > 0 && h > 0 && !col.isEmpty()) {
            graphics.fill(x, y, x + w, y + h, col.rgba());
        }
    }

    /** 1-pixel outline; with {@code roundEdges} the corner pixels are left out. */
    public static void drawHollowRect(GuiGraphics graphics, int x, int y, int w, int h, Color4I col, boolean roundEdges) {
        if (col.isEmpty()) {
            return;
        }
        if (w <= 1 || h <= 1) {
            fill(graphics, x, y, w, h, col);
            return;
        }
        int c = col.rgba();
        graphics.fill(x, y + 1, x + 1, y + h - 1, c);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
        if (roundEdges) {
            graphics.fill(x + 1, y, x + w - 1, y + 1, c);
            graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
        } else {
            graphics.fill(x, y, x + w, y + 1, c);
            graphics.fill(x, y + h - 1, x + w, y + h, c);
        }
    }

    /**
     * A bevel: top/left edges in {@code col}, bottom/right edges progressively darker by {@code intensity}
     * (negative intensity lightens instead).
     */
    public static void drawRectWithShade(GuiGraphics graphics, int x, int y, int w, int h, Color4I col, int intensity) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Color4I mid = col.mutable().addBrightness(-intensity).copy();
        Color4I dark = col.mutable().addBrightness(-intensity * 2).copy();
        fill(graphics, x, y, w - 1, 1, col);
        fill(graphics, x, y + 1, 1, h - 1, col);
        fill(graphics, x + w - 1, y, 1, 1, mid);
        fill(graphics, x, y + h - 1, 1, 1, mid);
        fill(graphics, x + w - 1, y + 1, 1, h - 2, dark);
        fill(graphics, x + 1, y + h - 1, w - 1, 1, dark);
    }

    public static void drawGradientRect(GuiGraphics graphics, int x, int y, int w, int h, Color4I top, Color4I bottom) {
        graphics.fillGradient(x, y, x + w, y + h, top.rgba(), bottom.rgba());
    }

    /** Renders a stack centred on the current pose origin (callers translate to the slot centre first). */
    public static void drawItem(GuiGraphics graphics, ItemStack stack, int seed, boolean renderOverlay, @Nullable String text) {
        if (stack.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(-8F, -8F, 0F);
        graphics.renderItem(stack, 0, 0, seed);
        if (renderOverlay) {
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0, text);
        }
        graphics.pose().popPose();
        setupDrawing();
    }

    /** Panel with a light top-left and dark bottom-right edge (reversed when not {@code outset}). */
    public static void drawBorderedPanel(GuiGraphics graphics, int x, int y, int w, int h, Color4I color, boolean outset) {
        if (w <= 1 || h <= 1) {
            fill(graphics, x, y, w, h, color);
            return;
        }
        Color4I light = shade(color, outset ? 0.15F : -0.1F);
        Color4I dark = shade(color, outset ? -0.1F : 0.15F);
        int x2 = x + w - 1;
        int y2 = y + h - 1;
        graphics.fill(x, y, x2, y2, color.rgba());
        graphics.fill(x, y, x2, y + 1, light.rgba());
        graphics.fill(x, y, x + 1, y2, light.rgba());
        graphics.fill(x + 1, y2, x2 + 1, y2 + 1, dark.rgba());
        graphics.fill(x2, y, x2 + 1, y2 + 1, dark.rgba());
    }

    private static Color4I shade(Color4I c, float amount) {
        long key = ((long) c.rgba() << 32) | (Float.floatToIntBits(amount) & 0xFFFFFFFFL);
        return SHADE_CACHE.computeIfAbsent(key, k -> c.addBrightness(amount));
    }

    /** Clips subsequent drawing to the rectangle (intersected with the current clip). */
    public static void pushScissor(Window window, int x, int y, int w, int h) {
        int[] r = {x, y, Math.max(0, w), Math.max(0, h)};
        int[] top = SCISSORS.peek();
        if (top != null) {
            int x0 = Math.max(top[0], r[0]);
            int y0 = Math.max(top[1], r[1]);
            int x1 = Math.min(top[0] + top[2], r[0] + r[2]);
            int y1 = Math.min(top[1] + top[3], r[1] + r[3]);
            r = new int[]{x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0)};
        }
        SCISSORS.push(r);
        apply(window, r);
    }

    public static void popScissor(Window window) {
        SCISSORS.poll();
        int[] top = SCISSORS.peek();
        if (top == null) {
            RenderSystem.disableScissor();
        } else {
            apply(window, top);
        }
    }

    private static void apply(Window window, int[] r) {
        double scale = window.getGuiScale();
        int sx = (int) (r[0] * scale);
        int sy = (int) ((window.getGuiScaledHeight() - (r[1] + r[3])) * scale);
        RenderSystem.enableScissor(sx, Math.max(0, sy), (int) (r[2] * scale), (int) (r[3] * scale));
    }
}
