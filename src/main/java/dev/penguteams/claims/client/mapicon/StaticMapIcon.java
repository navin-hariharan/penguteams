package dev.penguteams.claims.client.mapicon;

import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.client.gui.LargeMapScreen;
import dev.penguteams.claims.net.TeleportFromMapPayload;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** A map icon at a fixed block position; T over it on the large map teleports there (permission checked server-side). */
public class StaticMapIcon extends MapIcon.SimpleMapIcon {
    public StaticMapIcon(BlockPos pos) {
        super(Vec3.atCenterOf(pos));
    }

    @Override
    public boolean onKeyPressed(BaseScreen screen, Key key) {
        return teleportOnKey(this, screen, key);
    }

    static boolean teleportOnKey(MapIcon icon, BaseScreen screen, Key key) {
        if (screen instanceof LargeMapScreen map && key.is(GLFW.GLFW_KEY_T)) {
            NetworkHelper.sendToServer(new TeleportFromMapPayload(BlockPos.containing(icon.getPos(1F)).above(), false, map.currentDimension()));
            screen.closeGui(false);
            return true;
        }
        return false;
    }
}
