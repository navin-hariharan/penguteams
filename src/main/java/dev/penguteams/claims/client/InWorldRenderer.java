package dev.penguteams.claims.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.penguteams.PenguTeams;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.api.client.icon.WaypointIcon;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.claims.client.mapicon.InWorldMapIcon;
import dev.penguteams.claims.client.mapicon.MapIconComparator;
import dev.penguteams.core.client.ui.GuiHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/** Waypoint beacon beams in the world, and the waypoint billboards projected onto the HUD. */
public final class InWorldRenderer {
    public static final ResourceLocation WAYPOINT_BEAM = PenguTeams.id("textures/claims/waypoint_beam.png");

    @Nullable
    private Matrix4f worldMatrix;
    private Vec3 cameraPos = Vec3.ZERO;

    public static final InWorldRenderer INSTANCE = new InWorldRenderer();

    private InWorldRenderer() {
    }

    void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null || MapManager.getInstance().isEmpty()
                || MapDimension.getCurrent().isEmpty() || !ClaimsWorldConfig.playerHasMapStage(mc.player)) {
            worldMatrix = null;
            return;
        }
        Matrix4f m = new Matrix4f(event.getProjectionMatrix());
        m.mul(event.getModelViewMatrix());
        worldMatrix = m;
        Camera camera = event.getCamera();
        cameraPos = camera.getPosition();
        if (!ClaimsClientConfig.IN_WORLD_WAYPOINTS.get()) {
            return;
        }
        List<WaypointIcon> beacons = visibleBeacons(mc.player, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (beacons.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);
        RenderType type = RenderType.beaconBeam(WAYPOINT_BEAM, true);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(type);
        float y1 = (float) (cameraPos.y + 30D);
        float y2 = y1 + 70F;
        int yMin = mc.level.getMinBuildHeight();
        for (WaypointIcon w : beacons) {
            beam(pose, vc, w, y1, y2, yMin);
        }
        pose.popPose();
        buffers.endBatch(type);
    }

    private void beam(PoseStack pose, VertexConsumer vc, WaypointIcon waypoint, float y1, float y2, int yMin) {
        Vec3 pos = waypoint.getPos(1F);
        int a = waypoint.getAlpha();
        int r = waypoint.getColor().redi(), g = waypoint.getColor().greeni(), b = waypoint.getColor().bluei();
        double angle = Math.toDegrees(Math.atan2(cameraPos.z - pos.z, cameraPos.x - pos.x));
        pose.pushPose();
        pose.translate(pos.x, 0D, pos.z);
        pose.mulPose(Axis.YP.rotationDegrees((float) (-angle - 135D)));
        float s = 0.6F;
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        // solid part from the bottom of the world up to y1, then fading out up to y2
        vertex(vc, last, m, -s, yMin, s, r, g, b, a, 0F, 1F);
        vertex(vc, last, m, -s, y1, s, r, g, b, a, 0F, 0F);
        vertex(vc, last, m, s, y1, -s, r, g, b, a, 1F, 0F);
        vertex(vc, last, m, s, yMin, -s, r, g, b, a, 1F, 1F);
        vertex(vc, last, m, -s, y1, s, r, g, b, a, 0F, 1F);
        vertex(vc, last, m, -s, y2, s, r, g, b, 0, 0F, 0F);
        vertex(vc, last, m, s, y2, -s, r, g, b, 0, 1F, 0F);
        vertex(vc, last, m, s, y1, -s, r, g, b, a, 1F, 1F);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose last, Matrix4f m, float x, float y, float z, int r, int g, int b, int a, float u, float v) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(last, 0F, 1F, 0F);
    }

    private static List<WaypointIcon> visibleBeacons(Player player, float partial) {
        MapManager manager = MapManager.getInstance().orElse(null);
        if (manager == null) {
            return List.of();
        }
        double fade = ClaimsClientConfig.WAYPOINT_BEACON_FADE_DISTANCE.get();
        double fadeStart = fade * 2D / 3D;
        double max = ClaimsClientConfig.WAYPOINT_MAX_DISTANCE.get();
        List<WaypointIcon> out = new ArrayList<>();
        for (WaypointImpl w : manager.getDimension(player.level().dimension()).getWaypointManager().getWaypointList()) {
            if (w.isHidden()) {
                continue;
            }
            double dist = Math.sqrt(w.getDistanceSq(player));
            if (dist <= fadeStart || dist > max) {
                continue;
            }
            int alpha = 150;
            if (dist < fade) {
                alpha = (int) (alpha * ((dist - fadeStart) / (fade - fadeStart)));
            }
            if (alpha > 0) {
                w.getMapIcon().setAlpha(alpha);
                out.add(w.getMapIcon());
            }
        }
        out.sort(new MapIconComparator(player.position(), partial));
        return out;
    }

    /** Draws the in-world billboards of the given icons onto the HUD; the one nearest the crosshair is enlarged. */
    void drawIcons(Minecraft mc, GuiGraphics graphics, List<MapIcon> icons, float partial, double px, double py, double pz, int sw, int sh) {
        Matrix4f m = worldMatrix;
        if (m == null || mc.player == null) {
            return;
        }
        GuiHelper.setupDrawing();
        float hw = sw / 2F, hh = sh / 2F;
        InWorldMapIcon focused = null;
        List<InWorldMapIcon> projected = new ArrayList<>();
        Vec3 look = mc.player.getLookAngle();
        double focusDist = 5D * ClaimsClientConfig.WAYPOINT_FOCUS_DISTANCE.get();
        for (MapIcon icon : icons) {
            Vec3 pos = icon.getPos(partial);
            double dist = Math.sqrt(pos.distanceToSqr(px, py, pz));
            if (!icon.isVisible(MapType.WORLD_ICON, dist, false)) {
                continue;
            }
            Vector4f v = new Vector4f((float) (pos.x - cameraPos.x), (float) (pos.y - cameraPos.y), (float) (pos.z - cameraPos.z), 1F);
            if (look.dot(new Vec3(v.x(), v.y(), v.z()).normalize()) <= 0D) {
                continue;
            }
            m.transform(v);
            if (v.w() <= 0F) {
                continue;
            }
            v.div(v.w());
            float ix = hw + v.x() * hw;
            float iy = hh - v.y() * hh;
            double mouseDist = Math.sqrt((ix - hw) * (ix - hw) + (iy - hh) * (iy - hh));
            InWorldMapIcon iw = new InWorldMapIcon(icon, ix, iy, dist, mouseDist);
            if (mouseDist <= focusDist && (focused == null || focused.distanceToMouse() > mouseDist)) {
                focused = iw;
            }
            projected.add(iw);
        }
        double fadeStart = ClaimsClientConfig.WAYPOINT_DOT_FADE_DISTANCE.get();
        double fadeMin = fadeStart * 2D / 3D;
        float minSize = 0.25F;
        float maxSize = (float) (minSize * ClaimsClientConfig.WAYPOINT_FOCUS_SCALE.get());
        for (InWorldMapIcon iw : projected) {
            if (iw.distanceToPlayer() <= fadeMin) {
                continue;
            }
            int alpha = iw.distanceToPlayer() < fadeStart ? (int) (255 * ((iw.distanceToPlayer() - fadeMin) / (fadeStart - fadeMin))) : 255;
            if (alpha <= 0) {
                continue;
            }
            float s = Mth.lerp((50F - Math.min((float) iw.distanceToMouse(), 50F)) / 50F, minSize, maxSize);
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(iw.x(), iw.y(), iw == focused ? 50F : -100F);
            pose.scale(s, s, 1F);
            iw.icon().draw(MapType.WORLD_ICON, graphics, -8, -8, 16, 16, iw != focused, alpha);
            pose.popPose();
        }
        graphics.flush();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }
}
