package dev.penguteams.claims.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.client.event.MapIconEvent;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.api.client.minimap.MinimapContext;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.MapRegion;
import dev.penguteams.claims.client.mapicon.EntityMapIcon;
import dev.penguteams.claims.client.mapicon.MapIconComparator;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.math.XZ;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the minimap HUD. The map is a {@link #TILES}x{@link #TILES} chunk window around the player, copied from the
 * region images into one texture; it is clipped round or square by drawing the mask into the depth buffer first.
 */
public final class MinimapRenderer {
    public static final int TILES = 15;
    public static final int TILE_SIZE = 16;
    public static final int TILE_OFFSET = TILES / 2;
    public static final int MINIMAP_SIZE = TILES * TILE_SIZE;

    public static final ResourceLocation CIRCLE_MASK = tex("circle_mask");
    public static final ResourceLocation CIRCLE_BORDER = tex("circle_border");
    public static final ResourceLocation SQUARE_MASK = tex("square_mask");
    public static final ResourceLocation SQUARE_BORDER = tex("square_border");
    public static final ResourceLocation PLAYER = tex("player");
    /** East, north, west, south: drawn at 0, 90, 180 and 270 degrees from the rotation origin. */
    private static final ResourceLocation[] COMPASS = {tex("compass_e"), tex("compass_n"), tex("compass_w"), tex("compass_s")};

    private int textureId = -1;
    private int centerChunkX = Integer.MIN_VALUE, centerChunkZ = Integer.MIN_VALUE;
    private final List<MapIcon> icons = new ArrayList<>();
    /** Horizontal shift applied to the vanilla status effect icons so they do not cover a top-right minimap. */
    private double effectsOffsetX;

    public static final MinimapRenderer INSTANCE = new MinimapRenderer();

    private MinimapRenderer() {
    }

    private static ResourceLocation tex(String name) {
        return PenguTeams.id("textures/claims/" + name + ".png");
    }

    public double getEffectsOffsetX() {
        return effectsOffsetX;
    }

    void reset() {
        icons.clear();
        centerChunkX = centerChunkZ = Integer.MIN_VALUE;
        effectsOffsetX = 0D;
    }

    private static boolean blur(float zoom) {
        return ClaimsClientConfig.MINIMAP_BLUR_MODE.get().shouldBlur(zoom);
    }

    /** GL id of the texture holding the 15x15 chunk window around the player (also drawn by the claim screen). */
    public int getTextureId() {
        if (textureId == -1) {
            textureId = ClaimsClientImpl.generateTextureId(MINIMAP_SIZE, MINIMAP_SIZE);
            ClaimsClientImpl.INSTANCE.scheduleMinimapUpdate();
        }
        return textureId;
    }

    /** GUI layer entry point. */
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        effectsOffsetX = 0D;
        if (player == null || mc.level == null || MapManager.getInstance().isEmpty()) {
            return;
        }
        MapDimension dim = MapDimension.getCurrent().orElse(null);
        if (dim == null) {
            return;
        }
        ClaimsClientImpl client = ClaimsClientImpl.INSTANCE;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        double px = Mth.lerp(partial, client.prevPlayerX, client.currentPlayerX);
        double py = Mth.lerp(partial, client.prevPlayerY, client.currentPlayerY);
        double pz = Mth.lerp(partial, client.prevPlayerZ, client.currentPlayerZ);

        graphics.flush();
        getTextureId();
        float zoomLevel = client.getZoom();
        boolean blur = blur(zoomLevel);
        int cx = Mth.floor(px) >> 4;
        int cz = Mth.floor(pz) >> 4;
        if (cx != centerChunkX || cz != centerChunkZ) {
            client.scheduleMinimapUpdate();
        }
        if (client.consumeMinimapUpdate()) {
            uploadWindow(dim, cx, cz, blur);
        }

        long now = System.currentTimeMillis();
        if (client.getLastMapIconUpdate() == 0L || now - client.getLastMapIconUpdate() >= ClaimsClientConfig.MINIMAP_ICON_UPDATE_TIMER.get()) {
            client.setLastMapIconUpdate(now);
            icons.clear();
            NeoForge.EVENT_BUS.post(new MapIconEvent.Minimap(dim.dimension, icons));
            if (icons.size() >= 2) {
                icons.sort(new MapIconComparator(player.position(), partial));
            }
        }

        if (mc.options.hideGui) {
            return;
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        boolean showMap = !mc.getDebugOverlay().showDebugScreen() && ClaimsClientConfig.MINIMAP_ENABLED.get()
                && ClaimsClientConfig.MINIMAP_VISIBILITY.get() > 0 && ClaimsWorldConfig.shouldShowMinimap(player);
        if (showMap) {
            drawMinimap(mc, graphics, player, dim, px, py, pz, zoomLevel, partial, sw, sh);
        }
        if (ClaimsClientConfig.IN_WORLD_WAYPOINTS.get() && ClaimsWorldConfig.playerHasMapStage(player)) {
            InWorldRenderer.INSTANCE.drawIcons(mc, graphics, icons, partial, px, py, pz, sw, sh);
        }
    }

    /** Copies the chunk window around (cx, cz) from up to four region images into the minimap texture. */
    private void uploadWindow(MapDimension dim, int cx, int cz, boolean blur) {
        RenderSystem.bindTextureForSetup(textureId);
        int[] splitX = splits(cx);
        int[] splitZ = splits(cz);
        Object lock = dim.getManager().lock;
        for (int ix = 0; ix < splitX.length - 1; ix++) {
            int x1 = splitX[ix], x2 = splitX[ix + 1];
            int ox = cx + x1 - TILE_OFFSET;
            for (int iz = 0; iz < splitZ.length - 1; iz++) {
                int z1 = splitZ[iz], z2 = splitZ[iz + 1];
                int oz = cz + z1 - TILE_OFFSET;
                MapRegion region = dim.getRegion(XZ.regionFromChunk(ox, oz));
                NativeImage image = region.getRenderedMapImage();
                synchronized (lock) {
                    image.upload(0, x1 * TILE_SIZE, z1 * TILE_SIZE, (ox & 31) * TILE_SIZE, (oz & 31) * TILE_SIZE,
                            (x2 - x1) * TILE_SIZE, (z2 - z1) * TILE_SIZE, blur, false, false, false);
                }
            }
        }
        centerChunkX = cx;
        centerChunkZ = cz;
    }

    /** Boundaries of the runs of window tiles that fall into the same region along one axis. */
    private static int[] splits(int center) {
        int first = (center - TILE_OFFSET) >> 5;
        for (int i = 1; i < TILES; i++) {
            if (((center + i - TILE_OFFSET) >> 5) != first) {
                return new int[]{0, i, TILES};
            }
        }
        return new int[]{0, TILES};
    }

    private static void quad(BufferBuilder buf, Matrix4f m, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int alpha) {
        buf.addVertex(m, x0, y0, 0F).setColor(255, 255, 255, alpha).setUv(u0, v0);
        buf.addVertex(m, x0, y1, 0F).setColor(255, 255, 255, alpha).setUv(u0, v1);
        buf.addVertex(m, x1, y1, 0F).setColor(255, 255, 255, alpha).setUv(u1, v1);
        buf.addVertex(m, x1, y0, 0F).setColor(255, 255, 255, alpha).setUv(u1, v0);
    }

    private void drawMinimap(Minecraft mc, GuiGraphics graphics, LocalPlayer player, MapDimension dim, double px, double py, double pz,
                             float zoomLevel, float partial, int sw, int sh) {
        double guiScale = mc.getWindow().getGuiScale();
        float scale;
        if (ClaimsClientConfig.MINIMAP_PROPORTIONAL.get()) {
            scale = (float) (4D / guiScale);
            scale *= (sw / 10F) / (scale * 64F) * ClaimsClientConfig.MINIMAP_SCALE.get().floatValue();
        } else {
            scale = (float) (ClaimsClientConfig.MINIMAP_SCALE.get() * 4D / guiScale);
        }
        boolean square = ClaimsClientConfig.SQUARE_MINIMAP.get();
        boolean locked = ClaimsClientConfig.MINIMAP_LOCKED_NORTH.get() || square;
        float rotation = (locked ? 180F : -player.getYRot()) % 360F;
        int size = (int) (64D * scale);
        double half = size / 2D;
        float halfF = size / 2F;
        float zoom = zoomLevel / 3.5F;

        MinimapPosition position = ClaimsClientConfig.MINIMAP_POSITION.get();
        int x = position.getX(sw, size);
        int y = position.getY(sh, size);
        if (ClaimsClientConfig.MINIMAP_POSITION_OFFSET_CONDITION.get().test(position)) {
            int ox = ClaimsClientConfig.MINIMAP_OFFSET_X.get();
            int oy = ClaimsClientConfig.MINIMAP_OFFSET_Y.get();
            x += position.isLeft() ? ox : -ox;
            y -= position.isBottom() ? oy : -oy;
        }
        if (!player.getActiveEffects().isEmpty() && y <= 50 && x + size > sw - 50) {
            effectsOffsetX = -(sw - x) - 5;
        }
        int alpha = ClaimsClientConfig.MINIMAP_VISIBILITY.get();
        MinimapContext context = new MinimapContext(mc, player, dim, XZ.of(centerChunkX, centerChunkZ), new Vec3(px, py, pz), ClaimsClientConfig.MINIMAP_SETTINGS.get());
        List<MinimapInfoComponent> components = ClaimsClientImpl.INSTANCE.getSortedComponents();
        int componentsHeight = 0;
        for (MinimapInfoComponent c : components) {
            if (c.shouldRender(context)) {
                componentsHeight += c.height(context);
            }
        }
        boolean textAbove = ClaimsClientConfig.TEXT_ABOVE_MINIMAP.get();
        if (textAbove) {
            if (y - componentsHeight <= 0) {
                y += -(y - componentsHeight) + 1;
            }
        } else if (y + size + componentsHeight >= sh) {
            y -= componentsHeight + 1;
        }

        Tesselator tess = Tesselator.getInstance();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + half, y + half, 490D);
        Matrix4f m = pose.last().pose();

        // 1. mask into the depth buffer only
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.setShaderTexture(0, square ? SQUARE_MASK : CIRCLE_MASK);
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        quad(buf, m, -halfF, -halfF, halfF, halfF, 0F, 0F, 1F, 1F, 255);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.colorMask(true, true, true, true);

        // 2. the map, only where the mask was drawn
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(rotation + 180F));
        Matrix4f mr = pose.last().pose();
        RenderSystem.depthFunc(GL11.GL_GEQUAL);
        float offX = 0.5F + (float) ((Mth.positiveModulo(px, 16D) / 16D - 0.5D) / TILES);
        float offZ = 0.5F + (float) ((Mth.positiveModulo(pz, 16D) / 16D - 0.5D) / TILES);
        float zws = 2F / (TILES * zoom);
        RenderSystem.setShaderTexture(0, textureId);
        int filter = blur(zoomLevel) ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        RenderSystem.bindTexture(textureId);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        quad(buf, mr, -halfF, -halfF, halfF, halfF, offX - zws, offZ - zws, offX + zws, offZ + zws, alpha);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableDepthTest();

        // 3. border and reticle
        RenderSystem.setShaderTexture(0, square ? SQUARE_BORDER : CIRCLE_BORDER);
        buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        quad(buf, mr, -halfF, -halfF, halfF, halfF, 0F, 0F, 1F, 1F, alpha);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        if (ClaimsClientConfig.MINIMAP_RETICLE.get()) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            buf = tess.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
            buf.addVertex(mr, -halfF, 0F, 0F).setColor(0, 0, 0, 30);
            buf.addVertex(mr, halfF, 0F, 0F).setColor(0, 0, 0, 30);
            buf.addVertex(mr, 0F, -halfF, 0F).setColor(0, 0, 0, 30);
            buf.addVertex(mr, 0F, halfF, 0F).setColor(0, 0, 0, 30);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
        pose.popPose();
        pose.popPose();

        Matrix4f base = pose.last().pose();
        if (ClaimsClientConfig.MINIMAP_COMPASS.get()) {
            double d = size / 2.2D;
            float ws = size / 32F;
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            for (int face = 0; face < 4; face++) {
                double angle = Math.toRadians(rotation + 180D - face * 90D);
                float wx = (float) (x + half + Math.cos(angle) * d);
                float wy = (float) (y + half + Math.sin(angle) * d);
                RenderSystem.setShaderTexture(0, COMPASS[face]);
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                quad(buf, base, wx - ws, wy - ws, wx + ws, wy + ws, 0F, 0F, 1F, 1F, 255);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
        }

        // 4. icons
        for (MapIcon icon : icons) {
            Vec3 pos = icon.getPos(partial);
            double dx = pos.x - px, dz = pos.z - pz;
            double distance = Math.sqrt(dx * dx + dz * dz);
            double d = distance * scale * zoom;
            boolean outside = d > half;
            if (!icon.isVisible(MapType.MINIMAP, distance, outside)) {
                continue;
            }
            if (outside) {
                d = half;
            }
            double angle = Math.atan2(pz - pos.z, px - pos.x) + Math.toRadians(rotation);
            double ws = size / (32D / icon.getIconScale(MapType.MINIMAP));
            double wx = x + half + Math.cos(angle) * d;
            double wy = y + half + Math.sin(angle) * d;
            float wsf = (float) (ws * 2D);
            pose.pushPose();
            pose.translate(wx - ws, wy - ws - (icon.isIconOnEdge(MapType.MINIMAP, d >= half) ? ws / 2D : 0D), 0D);
            pose.scale(wsf, wsf, 1F);
            icon.draw(MapType.MINIMAP, graphics, 0, 0, 1, 1, d >= half, 255);
            pose.popPose();
        }
        graphics.flush();

        // 5. the player marker
        if (locked || ClaimsClientConfig.SHOW_PLAYER_WHEN_UNLOCKED.get()) {
            pose.pushPose();
            pose.translate(x + half, y + half, 0D);
            if (locked) {
                pose.mulPose(Axis.ZP.rotationDegrees(player.getYRot() + 180F));
            }
            pose.scale(size / 16F, size / 16F, 1F);
            PointerIconMode mode = ClaimsClientConfig.POINTER_ICON_MODE_MINIMAP.get();
            if (mode.showPointer()) {
                RenderSystem.enableBlend();
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, PLAYER);
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                quad(buf, pose.last().pose(), -1F, -1F, 1F, 1F, 0F, 0F, 1F, 1F, 200);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
            if (mode.showFace()) {
                if (mode.showPointer()) {
                    pose.scale(0.75F, 0.75F, 0.75F);
                    pose.translate(0F, 0.32F, 0F);
                }
                pose.translate(-0.5F, -0.5F, 0F);
                new EntityMapIcon(player, FaceIcon.getFace(player.getGameProfile())).draw(MapType.MINIMAP, graphics, 0, 0, 1, 1, false, 255);
            }
            pose.popPose();
        }

        // 6. info lines
        float fontScale = ClaimsClientConfig.MINIMAP_FONT_SCALE.get().floatValue();
        int yOffset = 0;
        for (MinimapInfoComponent c : components) {
            if (!c.shouldRender(context)) {
                continue;
            }
            int h = c.height(context);
            double ty;
            if (textAbove) {
                ty = y - componentsHeight + yOffset + 1;
            } else {
                boolean flip = y + size + h >= sh;
                ty = flip ? y - h - yOffset : y + size + 2 + yOffset;
            }
            pose.pushPose();
            pose.translate(x + half, ty, 0D);
            pose.scale(fontScale, fontScale, 1F);
            c.render(context, graphics, mc.font);
            pose.popPose();
            yOffset += h;
        }
        graphics.flush();
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }
}
