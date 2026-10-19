package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A map icon placed on the large map. */
public class MapIconWidget extends Widget {
    private final MapIcon mapIcon;
    private final RegionMapPanel panel;

    public MapIconWidget(RegionMapPanel panel, MapIcon icon) {
        super(panel);
        this.panel = panel;
        this.mapIcon = icon;
    }

    public MapIcon getMapIcon() {
        return mapIcon;
    }

    private boolean visible() {
        return width > 0 && height > 0;
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (visible()) {
            updatePosition(panel.getPartialTicks());
            mapIcon.draw(MapType.LARGE_MAP, graphics, getX(), getY(), w, h, false, 255);
        }
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (visible() && !list.shouldRender()) {
            mapIcon.addTooltip(list);
        }
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        return isMouseOver() && visible() && mapIcon.onMousePressed(panel.largeMap, button) || super.mousePressed(button);
    }

    @Override
    public boolean keyPressed(Key key) {
        return isMouseOver() && visible() && mapIcon.onKeyPressed(panel.largeMap, key) || super.keyPressed(key);
    }

    void updatePosition(float partialTick) {
        int size = panel.largeMap.getRegionTileSize();
        Vec3 pos = mapIcon.getPos(partialTick);
        double x = (pos.x / 512D - panel.regionMinX) * size - width / 2D;
        double y = (pos.z / 512D - panel.regionMinZ) * size - (mapIcon.isIconOnEdge(MapType.LARGE_MAP, false) ? height : height / 2D);
        setPos(Mth.floor(x), Mth.floor(y));
    }
}
