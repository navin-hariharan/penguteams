package dev.penguteams.claims.client.mapicon;

import com.mojang.authlib.GameProfile;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** A far-away player whose position the server sends (long range tracking). */
public class TrackedPlayerMapIcon implements MapIcon {
    private volatile Vec3 pos;
    private final FaceIcon face;
    private final Component name;

    public TrackedPlayerMapIcon(GameProfile profile, Vec3 pos) {
        this.pos = pos;
        this.face = FaceIcon.getFace(profile);
        this.name = Component.literal(profile.getName());
    }

    @Override
    public Vec3 getPos(float partialTick) {
        return pos;
    }

    public void setPos(Vec3 pos) {
        this.pos = pos;
    }

    @Override
    public int getPriority() {
        return 100;
    }

    @Override
    public void addTooltip(TooltipList list) {
        list.add(name);
        MapIcon.super.addTooltip(list);
    }

    @Override
    public boolean onMousePressed(BaseScreen screen, MouseButton button) {
        return false;
    }

    @Override
    public boolean onKeyPressed(BaseScreen screen, Key key) {
        return StaticMapIcon.teleportOnKey(this, screen, key);
    }

    @Override
    public void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0F);
        graphics.pose().scale(w / 18F, h / 18F, 1F);
        Color4I.BLACK.withAlpha(128).draw(graphics, 0, 0, 18, 18);
        face.draw(graphics, 1, 1, 16, 16);
        graphics.pose().popPose();
    }
}
