package dev.penguteams.claims.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.MapRegion;
import dev.penguteams.claims.client.map.MapRegionData;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.claims.client.map.WaypointManagerImpl;
import dev.penguteams.claims.client.map.WaypointType;
import dev.penguteams.claims.net.TeleportFromMapPayload;
import dev.penguteams.claims.util.HeightUtils;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.NordTheme;
import dev.penguteams.core.client.ui.ScreenWrapper;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.Key;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.XZ;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The full-screen map: drag to pan, wheel to zoom, right click to add a waypoint, T to teleport (ops). */
public class LargeMapScreen extends BaseScreen {
    static final Color4I BACKGROUND = Color4I.rgb(0x202225);
    private static final int GRID_COLOR = 0x64464646;

    final RegionMapPanel regionPanel;
    private final MapScreenButtonPanel buttonPanel;
    MapDimension dimension;
    private int zoom = 256;
    private final int minZoom;
    int scrollWidth;
    int scrollHeight;
    int prevMouseX, prevMouseY;
    boolean grabbed;
    private boolean movedToPlayer;
    private boolean needIconRefresh;

    private LargeMapScreen(MapDimension dimension) {
        this.dimension = dimension;
        this.regionPanel = new RegionMapPanel(this);
        this.buttonPanel = new MapScreenButtonPanel(this);
        this.minZoom = determineMinZoom();
    }

    /** Opens the map if the player may use it (mapping game stage). */
    public static boolean openMap() {
        Player player = Minecraft.getInstance().player;
        if (player == null || !ClaimsWorldConfig.playerHasMapStage(player)) {
            return false;
        }
        MapDimension.getCurrent().ifPresentOrElse(d -> new LargeMapScreen(d).openGui(),
                () -> ClaimsModule.LOGGER.warn("No map data available yet, not opening the map"));
        return true;
    }

    public static void refreshIconsIfOpen() {
        if (Minecraft.getInstance().screen instanceof ScreenWrapper sw && sw.getGui() instanceof LargeMapScreen map) {
            map.refreshIcons();
        }
    }

    public void refreshIcons() {
        needIconRefresh = true;
    }

    public ResourceKey<Level> currentDimension() {
        return dimension.dimension;
    }

    public MapDimension getDimension() {
        return dimension;
    }

    public int getRegionTileSize() {
        return zoom * 2;
    }

    WaypointManagerImpl getWaypointManager() {
        return dimension.getWaypointManager();
    }

    @Override
    public Theme getTheme() {
        return NordTheme.THEME;
    }

    @Override
    public boolean onInit() {
        return setFullscreen();
    }

    @Override
    public void onClosed() {
        super.onClosed();
        if (ClaimsClientConfig.AUTORELEASE_ON_MAP_CLOSE.get() > 0 && dimension != null) {
            dimension.getManager().scheduleRegionPurge(dimension);
        }
    }

    @Override
    public void addWidgets() {
        add(regionPanel);
        add(buttonPanel);
    }

    @Override
    public void alignWidgets() {
        buttonPanel.setPosAndSize(0, 0, 18, height);
        buttonPanel.alignWidgets();
    }

    void switchToDimension(ResourceKey<Level> key) {
        dimension = dimension.getManager().getDimension(key);
        movedToPlayer = false;
        refreshWidgets();
    }

    void addZoom(double direction) {
        int prev = zoom;
        zoom = Mth.clamp(direction > 0D ? zoom * 2 : zoom / 2, minZoom, 1024);
        if (zoom != prev) {
            grabbed = false;
            double rx = regionPanel.regionX;
            double rz = regionPanel.regionZ;
            regionPanel.resetScroll();
            regionPanel.scrollTo(rx, rz);
        }
    }

    /** Limits zooming out by how many regions could get loaded versus free memory. */
    private int determineMinZoom() {
        if (!ClaimsClientConfig.MAX_ZOOM_CONSTRAINT.get()) {
            return 1;
        }
        long potential = Math.max(1L, dimension.getLoadedRegions().size() * MapManager.MEMORY_PER_REGION);
        Runtime rt = Runtime.getRuntime();
        long free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory());
        long ratio = free / potential;
        if (ratio < 8) {
            return 64;
        } else if (ratio < 16) {
            return 32;
        } else if (ratio < 32) {
            return 16;
        } else if (ratio < 64) {
            return 8;
        }
        return 1;
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (super.mousePressed(button)) {
            return true;
        }
        if (button.isRight()) {
            Level level = Minecraft.getInstance().level;
            int minY = level == null ? -64 : level.getMinBuildHeight();
            BlockPos pos = new BlockPos(regionPanel.blockX, Math.max(regionPanel.blockY, minY), regionPanel.blockZ);
            GlobalPos gpos = GlobalPos.of(dimension.dimension, pos);
            List<ContextMenuItem> items = new ArrayList<>();
            Component title = Component.translatable("penguteams.claims.gui.add_waypoint");
            items.add(new ContextMenuItem(title, Icons.ADD, b -> {
                WaypointEditPanel panel = new WaypointEditPanel(this, title, gpos, "",
                        Color4I.hsb(ThreadLocalRandom.current().nextFloat(), 1F, 1F), (name, color, at) -> {
                    MapDimension d = MapManager.getInstance().orElseThrow().getDimension(at.dimension());
                    d.getWaypointManager().add(new WaypointImpl(WaypointType.DEFAULT, d, at.pos()).setName(name).setColor(color.rgb()));
                    refreshIcons();
                });
                panel.openAtMouse();
            }));
            openContextMenu(items);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(Key key) {
        if (super.keyPressed(key)) {
            return true;
        }
        if (key.is(GLFW.GLFW_KEY_SPACE)) {
            movedToPlayer = false;
            return true;
        } else if (key.is(GLFW.GLFW_KEY_T)) {
            NetworkHelper.sendToServer(new TeleportFromMapPayload(regionPanel.blockPos().above(), regionPanel.blockY == HeightUtils.UNKNOWN, dimension.dimension));
            closeGui(false);
            return true;
        } else if (key.is(GLFW.GLFW_KEY_G) && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_F3)) {
            ClaimsClientConfig.CHUNK_GRID.set(!ClaimsClientConfig.CHUNK_GRID.get());
            ClaimsClientConfig.save();
            dimension.getManager().updateAllRegions(false);
            return true;
        } else if (key.matches(ClaimsClientImpl.INSTANCE.openMapKey)) {
            closeGui(false);
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (needIconRefresh) {
            needIconRefresh = false;
            regionPanel.refreshWidgets();
        }
    }

    @Override
    public boolean drawDefaultBackground(GuiGraphics graphics) {
        if (!movedToPlayer) {
            Player p = Minecraft.getInstance().player;
            regionPanel.resetScroll();
            if (p != null && p.level().dimension().equals(dimension.dimension)) {
                regionPanel.scrollTo(p.getX() / 512D, p.getZ() / 512D);
            }
            movedToPlayer = true;
        }
        BACKGROUND.draw(graphics, 0, 0, width, height);
        return false;
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (grabbed) {
            int mx = getMouseX();
            int my = getMouseY();
            if (scrollWidth > regionPanel.width) {
                regionPanel.setScrollX(Mth.clamp(regionPanel.getScrollX() + (prevMouseX - mx), 0, scrollWidth - regionPanel.width));
            }
            if (scrollHeight > regionPanel.height) {
                regionPanel.setScrollY(Mth.clamp(regionPanel.getScrollY() + (prevMouseY - my), 0, scrollHeight - regionPanel.height));
            }
            prevMouseX = mx;
            prevMouseY = my;
        }
        if (scrollWidth <= regionPanel.width) {
            regionPanel.setScrollX((scrollWidth - regionPanel.width) / 2D);
        }
        if (scrollHeight <= regionPanel.height) {
            regionPanel.setScrollY((scrollHeight - regionPanel.height) / 2D);
        }
        int s = getRegionTileSize();
        double ox = -regionPanel.getScrollX() % s;
        double oy = -regionPanel.getScrollY() % s;
        for (int gx = 0; gx <= w / s + 1; gx++) {
            graphics.vLine((int) (x + ox + gx * s), y, y + h, GRID_COLOR);
        }
        for (int gy = 0; gy <= h / s + 1; gy++) {
            graphics.hLine(x, x + w, (int) (y + oy + gy * s), GRID_COLOR);
        }
    }

    private static void smallText(GuiGraphics graphics, Theme theme, Object text, float x, float y, Color4I color, int flags) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0F);
        pose.scale(0.5F, 0.5F, 1F);
        theme.drawString(graphics, text, 0, 0, color, flags);
        pose.popPose();
    }

    @Override
    public void drawForeground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        RegionMapPanel p = regionPanel;
        StringBuilder sb = new StringBuilder("X: ").append(p.blockX)
                .append(", Y: ").append(p.blockY == HeightUtils.UNKNOWN ? "??" : String.valueOf(p.blockY))
                .append(", Z: ").append(p.blockZ);
        if (p.blockY != HeightUtils.UNKNOWN) {
            MapRegion region = dimension.getRegions().get(XZ.regionFromBlock(p.blockX, p.blockZ));
            MapRegionData data = region == null ? null : region.getData();
            if (data != null) {
                short wlb = data.waterLightAndBiome[p.blockIndex];
                ResourceKey<Biome> biome = dimension.getManager().getBiomeKey(MapRegionData.biome(wlb));
                Block block = dimension.getManager().getBlock(data.getBlockIndex(p.blockIndex));
                sb.append(" | ").append(I18n.get("biome." + biome.location().getNamespace() + "." + biome.location().getPath()))
                        .append(" | ").append(I18n.get(block.getDescriptionId()));
                if (MapRegionData.hasWater(wlb)) {
                    sb.append(" (").append(I18n.get("penguteams.claims.gui.in_water")).append(")");
                }
            }
        }
        String coords = sb.toString();
        int cw = theme.getStringWidth(coords) / 2;
        BACKGROUND.withAlpha(150).draw(graphics, x + (w - cw) / 2, y + h - 6, cw + 4, 6);
        smallText(graphics, theme, coords, x + (w - cw) / 2F + 2F, y + h - 5, Color4I.WHITE, Theme.SHADOW);

        if (ClaimsClientConfig.DEBUG_INFO.get()) {
            long memory = MapManager.getInstance().map(MapManager::estimateMemoryUsage).orElse(0L);
            String mem = String.format("Estimated Memory Usage: %.2f MB", memory / 1024D / 1024D);
            int mw = theme.getStringWidth(mem) / 2;
            BACKGROUND.withAlpha(150).draw(graphics, x + w - mw - 2, y, mw + 4, 6);
            smallText(graphics, theme, mem, x + w - mw - 1F, y + 1, Color4I.WHITE, Theme.SHADOW);
        }
        if (zoom == minZoom && zoom > 1) {
            smallText(graphics, theme, Component.translatable("penguteams.claims.zoom_warning"), x + w / 2F, y + 1, Color4I.rgb(0xF0C000), Theme.CENTERED);
        }
    }
}
