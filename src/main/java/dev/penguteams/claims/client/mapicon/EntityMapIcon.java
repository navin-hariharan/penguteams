package dev.penguteams.claims.client.mapicon;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.core.client.icon.EntityIconLoader;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A living entity (or player) shown with its face icon on a dark backing square. */
public class EntityMapIcon implements MapIcon {
    private static final Color4I BACKING = Color4I.BLACK.withAlpha(128);

    private final Entity entity;
    private final Icon icon;
    private final EntityIconLoader.WidthHeight size;

    public EntityMapIcon(Entity entity, Icon icon) {
        this(entity, icon, EntityIconLoader.WidthHeight.DEFAULT);
    }

    public EntityMapIcon(Entity entity, Icon icon, EntityIconLoader.WidthHeight size) {
        this.entity = entity;
        this.icon = icon;
        this.size = size;
    }

    public Entity getEntity() {
        return entity;
    }

    @Override
    public Vec3 getPos(float partialTick) {
        return partialTick >= 1F ? entity.position() : entity.getPosition(partialTick);
    }

    @Override
    public boolean isVisible(MapType mapType, double distanceToPlayer, boolean outsideVisibleArea) {
        return !mapType.isWorldIcon() && (entity instanceof AbstractClientPlayer || !outsideVisibleArea);
    }

    @Override
    public double getIconScale(MapType mapType) {
        double base = entity instanceof AbstractClientPlayer || !mapType.isMinimap() || ClaimsClientConfig.MINIMAP_LARGE_ENTITIES.get() ? 1D : 1D / 1.5D;
        return base * EntityIconLoader.getSettings(entity.getType()).map(EntityIconLoader.EntityIconSettings::scale).orElse(1D);
    }

    @Override
    public boolean isZoomDependant(MapType mapType) {
        return !(entity instanceof AbstractClientPlayer);
    }

    @Override
    public int getPriority() {
        return entity instanceof LocalPlayer ? 150 : entity instanceof AbstractClientPlayer ? 100 : 0;
    }

    @Override
    public void addTooltip(TooltipList list) {
        list.add(entity.getName());
    }

    @Override
    public boolean onMousePressed(BaseScreen screen, MouseButton button) {
        return false;
    }

    @Override
    public boolean onKeyPressed(BaseScreen screen, Key key) {
        return !(entity instanceof LocalPlayer) && StaticMapIcon.teleportOnKey(this, screen, key);
    }

    @Override
    public void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(w / 18F, h / 18F, 1F);
        BACKING.draw(graphics, 0, 0, 18, 18);
        int iw = Math.max(1, Math.min(16, size.width()));
        int ih = Math.max(1, Math.min(16, size.height()));
        icon.draw(graphics, 1 + (16 - iw) / 2, 1 + (16 - ih) / 2, iw, ih);
        pose.popPose();
    }
}
