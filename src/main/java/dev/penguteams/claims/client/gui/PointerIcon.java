package dev.penguteams.claims.client.gui;

import com.mojang.math.Axis;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.client.MinimapRenderer;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Arrow showing the local player's position and facing on the large map. */
public class PointerIcon implements MapIcon {
    private static Icon pointer;

    @Override
    public Vec3 getPos(float partialTick) {
        Player p = Minecraft.getInstance().player;
        if (p == null) {
            return Vec3.ZERO;
        }
        return partialTick >= 1F ? p.position() : p.getPosition(partialTick);
    }

    @Override
    public int getPriority() {
        return 200;
    }

    @Override
    public boolean onMousePressed(BaseScreen screen, MouseButton button) {
        return false;
    }

    @Override
    public boolean onKeyPressed(BaseScreen screen, Key key) {
        return false;
    }

    @Override
    public void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha) {
        Player p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        if (pointer == null) {
            pointer = Icon.getIcon(MinimapRenderer.PLAYER);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x + w / 2F, y + h / 2F, 0F);
        float s = mapType.isLargeMap() ? 2.5F : 2F;
        graphics.pose().scale(s, s, s);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(p.getYRot() + 180F));
        pointer.draw(graphics, -w / 2, -h / 2, w, h);
        graphics.pose().popPose();
    }
}
