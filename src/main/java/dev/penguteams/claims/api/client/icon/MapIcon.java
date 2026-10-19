package dev.penguteams.claims.api.client.icon;

import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Something drawn on the minimap, the large map and/or in the world. Client only. */
public interface MapIcon {
    /** World position, interpolated by {@code partialTick} for moving icons. */
    Vec3 getPos(float partialTick);

    default boolean isVisible(MapType mapType, double distanceToPlayer, boolean outsideVisibleArea) {
        return !mapType.isWorldIcon();
    }

    /** Scale factor independent of map zoom. */
    default double getIconScale(MapType mapType) {
        return 1D;
    }

    /** True to clamp the icon to the map edge when it is outside the visible area (e.g. waypoints on the minimap). */
    default boolean isIconOnEdge(MapType mapType, boolean outsideVisibleArea) {
        return false;
    }

    /** True if the drawn size follows the map zoom. */
    default boolean isZoomDependant(MapType mapType) {
        return false;
    }

    /** Higher priorities are drawn on top. */
    default int getPriority() {
        return 0;
    }

    /** Hover tooltip; by default the horizontal distance from the player. */
    default void addTooltip(TooltipList list) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        Vec3 pos = getPos(1F);
        int dist = Mth.ceil(MathUtils.dist(player.getX(), player.getZ(), pos.x, pos.z));
        list.styledString(String.format("%,d m", dist), ChatFormatting.GRAY);
    }

    boolean onMousePressed(BaseScreen screen, MouseButton button);

    boolean onKeyPressed(BaseScreen screen, Key key);

    void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha);

    /** Fixed position + replaceable icon; convenient base for simple markers. */
    class SimpleMapIcon implements MapIcon {
        protected final Vec3 pos;
        protected Icon icon;

        public SimpleMapIcon(Vec3 pos, Icon icon) {
            this.pos = pos;
            this.icon = icon;
        }

        public SimpleMapIcon(Vec3 pos) {
            this(pos, Color4I.empty().toIcon());
        }

        @Override
        public Vec3 getPos(float partialTick) {
            return pos;
        }

        public Icon getIcon() {
            return icon;
        }

        public void setIcon(Icon icon) {
            this.icon = icon;
        }

        @Override
        public void draw(MapType mapType, GuiGraphics graphics, int x, int y, int w, int h, boolean outsideVisibleArea, int iconAlpha) {
            if (!icon.isEmpty()) {
                icon.draw(graphics, x, y, w, h);
            }
        }

        @Override
        public boolean onMousePressed(BaseScreen screen, MouseButton button) {
            return false;
        }

        @Override
        public boolean onKeyPressed(BaseScreen screen, Key key) {
            return false;
        }
    }
}
