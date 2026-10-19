package dev.penguteams.claims.client.gui;

import dev.penguteams.claims.api.client.event.MapIconEvent;
import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.client.map.MapChunk;
import dev.penguteams.claims.client.map.MapRegion;
import dev.penguteams.claims.client.map.MapRegionData;
import dev.penguteams.claims.client.mapicon.MapIconComparator;
import dev.penguteams.claims.util.HeightUtils;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.math.XZ;
import dev.penguteams.core.util.TooltipList;
import dev.penguteams.teams.api.Team;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

/** The scrollable area of the large map: one tile widget per known region plus the icon widgets. */
public class RegionMapPanel extends Panel {
    /** Empty regions kept around the known area so the map can be scrolled a bit beyond it. */
    private static final int PADDING = 100;

    final LargeMapScreen largeMap;
    double regionX, regionZ;
    int regionMinX, regionMinZ, regionMaxX, regionMaxZ;
    int blockX, blockY = HeightUtils.UNKNOWN, blockZ, blockIndex;

    public RegionMapPanel(LargeMapScreen largeMap) {
        super(largeMap);
        this.largeMap = largeMap;
    }

    void updateMinMax() {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Widget w : widgets) {
            if (w instanceof MapTileWidget tile) {
                minX = Math.min(minX, tile.region.pos.x());
                minZ = Math.min(minZ, tile.region.pos.z());
                maxX = Math.max(maxX, tile.region.pos.x());
                maxZ = Math.max(maxZ, tile.region.pos.z());
            }
        }
        if (minX == Integer.MAX_VALUE) {
            minX = minZ = maxX = maxZ = 0;
        }
        regionMinX = minX - PADDING;
        regionMinZ = minZ - PADDING;
        regionMaxX = maxX + PADDING + 1;
        regionMaxZ = maxZ + PADDING + 1;
    }

    BlockPos blockPos() {
        return new BlockPos(blockX, blockY == HeightUtils.UNKNOWN ? 0 : blockY, blockZ);
    }

    void scrollTo(double rx, double rz) {
        updateMinMax();
        setScrollX((rx - regionMinX) / (regionMaxX - regionMinX) * largeMap.scrollWidth - width / 2D);
        setScrollY((rz - regionMinZ) / (regionMaxZ - regionMinZ) * largeMap.scrollHeight - height / 2D);
    }

    void resetScroll() {
        alignWidgets();
        setScrollX((largeMap.scrollWidth - width) / 2D);
        setScrollY((largeMap.scrollHeight - height) / 2D);
    }

    @Override
    public void addWidgets() {
        for (MapRegion region : largeMap.dimension.getRegions().values()) {
            add(new MapTileWidget(this, region));
        }
        Minecraft mc = Minecraft.getInstance();
        List<MapIcon> icons = new ArrayList<>();
        NeoForge.EVENT_BUS.post(new MapIconEvent.LargeMap(largeMap.dimension.dimension, icons));
        Vec3 center = mc.player == null ? Vec3.ZERO : mc.player.position();
        if (icons.size() >= 2) {
            icons.sort(new MapIconComparator(center, 1F));
        }
        for (MapIcon icon : icons) {
            Vec3 p = icon.getPos(1F);
            double dist = Math.sqrt((p.x - center.x) * (p.x - center.x) + (p.z - center.z) * (p.z - center.z));
            if (icon.isVisible(MapType.LARGE_MAP, dist, false)) {
                add(new MapIconWidget(this, icon));
            }
        }
        alignWidgets();
    }

    @Override
    public void alignWidgets() {
        updateMinMax();
        int tile = largeMap.getRegionTileSize();
        largeMap.scrollWidth = (regionMaxX - regionMinX) * tile;
        largeMap.scrollHeight = (regionMaxZ - regionMinZ) * tile;
        for (Widget w : widgets) {
            if (w instanceof MapTileWidget t) {
                w.setPosAndSize((t.region.pos.x() - regionMinX) * tile, (t.region.pos.z() - regionMinZ) * tile, tile, tile);
            } else if (w instanceof MapIconWidget iw) {
                MapIcon icon = iw.getMapIcon();
                double s = Math.max(icon.isZoomDependant(MapType.LARGE_MAP) ? 0D : 6D, tile / 128D * icon.getIconScale(MapType.LARGE_MAP));
                if (s <= 1D) {
                    w.setSize(0, 0);
                } else {
                    w.setSize(Mth.ceil(s), Mth.ceil(s));
                    iw.updatePosition(1F);
                }
            }
        }
        setPosAndSize(0, 0, parent.width, parent.height);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);
        double px = getScrollX() - getX();
        double py = getScrollY() - getY();
        regionX = (parent.getMouseX() + px) / largeMap.scrollWidth * (regionMaxX - regionMinX) + regionMinX;
        regionZ = (parent.getMouseY() + py) / largeMap.scrollHeight * (regionMaxZ - regionMinZ) + regionMinZ;
        blockX = Mth.floor(regionX * 512D);
        blockZ = Mth.floor(regionZ * 512D);
        blockIndex = MapRegionData.index(blockX, blockZ);
        blockY = HeightUtils.UNKNOWN;
        MapRegion region = largeMap.dimension.getRegions().get(XZ.regionFromBlock(blockX, blockZ));
        if (region != null) {
            MapRegionData data = region.getData();
            if (data != null) {
                blockY = data.height[blockIndex];
            }
        }
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        super.addMouseOverText(list);
        MapRegion region = largeMap.dimension.getRegions().get(XZ.regionFromBlock(blockX, blockZ));
        if (region != null && region.getData() != null) {
            MapChunk chunk = region.getMapChunk(XZ.of((blockX >> 4) & 31, (blockZ >> 4) & 31));
            Team team = chunk == null ? null : chunk.getTeam().orElse(null);
            if (team != null) {
                list.add(team.getName());
            }
        }
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (super.mousePressed(button)) {
            return true;
        }
        if (button.isLeft() && isMouseOver()) {
            largeMap.prevMouseX = getMouseX();
            largeMap.prevMouseY = getMouseY();
            largeMap.grabbed = true;
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(MouseButton button) {
        super.mouseReleased(button);
        largeMap.grabbed = false;
    }

    @Override
    public boolean scrollPanel(double scrollX, double scrollY) {
        if (isMouseOver() && scrollY != 0D) {
            largeMap.addZoom(scrollY);
            return true;
        }
        return false;
    }
}
