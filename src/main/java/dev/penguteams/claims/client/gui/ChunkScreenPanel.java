package dev.penguteams.claims.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.PenguTeams;
import dev.penguteams.claims.api.client.icon.MapType;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.MinimapRenderer;
import dev.penguteams.claims.client.map.MapChunk;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.MapRegion;
import dev.penguteams.claims.client.map.RenderMapImageTask;
import dev.penguteams.claims.net.RequestChunkChangePayload;
import dev.penguteams.claims.net.RequestChunkChangePayload.ChunkChangeOp;
import dev.penguteams.claims.net.UpdateForceLoadExpiryPayload;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.ImageIcon;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.MathUtils;
import dev.penguteams.core.math.XZ;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.util.TimeUtils;
import dev.penguteams.core.util.TooltipList;
import dev.penguteams.teams.api.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The chunk grid of the claim screen. Left = claim, right = unclaim, with shift = (un)force-load; drag to select several. */
public class ChunkScreenPanel extends Panel {
    private static final int TILES = MinimapRenderer.TILES;
    private static final int OFFSET = MinimapRenderer.TILE_OFFSET;
    private static final ImageIcon FORCE_LOADED = new ImageIcon(PenguTeams.id("textures/claims/force_loaded.png"));
    private static final ImageIcon CHECKERED = new ImageIcon(PenguTeams.id("textures/claims/checkered.png"));
    private static final int GRID_LINE = 0x64464646;
    private static final long HOUR = 3600L, DAY = 86400L, WEEK = 604800L;

    private final ChunkScreen screen;
    private final List<ChunkTile> tiles = new ArrayList<>();
    private final Set<XZ> selection = new LinkedHashSet<>();
    @Nullable
    private XZ dragStart;
    @Nullable
    private ChunkTile lastDragTile;
    private boolean adminEnabled;
    @Nullable
    private UpdateInfo updateInfo;
    private int gridX, gridY, tileW = 16, tileH = 16;

    public ChunkScreenPanel(ChunkScreen screen) {
        super(screen);
        this.screen = screen;
        adminEnabled = Minecraft.getInstance().isSingleplayer();
        RenderMapImageTask.setAlwaysRenderChunksOnMap(true);
        MapManager.getInstance().ifPresent(m -> m.updateAllRegions(false));
    }

    void setAdminEnabled(boolean enabled) {
        adminEnabled = enabled;
    }

    void setUpdateInfo(UpdateInfo info) {
        updateInfo = info;
    }

    private boolean useAdminRights() {
        return adminEnabled && screen.getOpenedAs() == null && ChunkScreen.isOp();
    }

    private Optional<UUID> teamOverride() {
        return Optional.ofNullable(screen.getOpenedAs()).map(Team::getTeamId);
    }

    @Override
    public void onClosed() {
        RenderMapImageTask.setAlwaysRenderChunksOnMap(false);
        MapManager.getInstance().ifPresent(m -> m.updateAllRegions(false));
        super.onClosed();
    }

    @Override
    public void addWidgets() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        ChunkPos centre = player.chunkPosition();
        tiles.clear();
        for (int gz = 0; gz < TILES; gz++) {
            for (int gx = 0; gx < TILES; gx++) {
                tiles.add(new ChunkTile(this, XZ.of(centre.x - OFFSET + gx, centre.z - OFFSET + gz), gx, gz));
            }
        }
        addAll(tiles);
    }

    @Override
    public void alignWidgets() {
        tileW = Math.max(1, width / TILES);
        tileH = Math.max(1, height / TILES);
        gridX = (width - tileW * TILES) / 2;
        gridY = (height - tileH * TILES) / 2;
        for (ChunkTile t : tiles) {
            t.setPosAndSize(gridX + t.gx * tileW, gridY + t.gz * tileH, tileW, tileH);
        }
    }

    @Override
    public void mouseReleased(MouseButton button) {
        super.mouseReleased(button);
        if (selection.isEmpty()) {
            return;
        }
        NetworkHelper.sendToServer(new RequestChunkChangePayload(ChunkChangeOp.create(button.isLeft(), isShiftKeyDown()),
                new HashSet<>(selection), useAdminRights(), teamOverride()));
        selection.clear();
        dragStart = null;
        lastDragTile = null;
        playClickSound();
    }

    /** Unclaims every chunk in the grid. */
    public void unclaimAll() {
        Set<XZ> all = new HashSet<>();
        tiles.forEach(t -> all.add(t.pos));
        NetworkHelper.sendToServer(new RequestChunkChangePayload(ChunkChangeOp.UNCLAIM, all, useAdminRights(), teamOverride()));
    }

    private static boolean tabDown() {
        return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_TAB);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        int sx = x + gridX, sy = y + gridY;
        int gw = tileW * TILES, gh = tileH * TILES;
        RenderSystem.setShaderTexture(0, MinimapRenderer.INSTANCE.getTextureId());
        GuiHelper.drawTexturedRect(graphics, sx, sy, gw, gh, Color4I.WHITE, 0F, 0F, 1F, 1F);
        if (!tabDown()) {
            for (int i = 1; i < TILES; i++) {
                graphics.hLine(sx, sx + gw - 1, sy + i * tileH, GRID_LINE);
                graphics.vLine(sx + i * tileW, sy - 1, sy + gh, GRID_LINE);
            }
        }
        // the player marker: where inside the centre chunk the player stands
        int px = (int) (sx + tileW * OFFSET + MathUtils.mod(player.getX(), 16D) / 16D * tileW) - 4;
        int pz = (int) (sy + tileH * OFFSET + MathUtils.mod(player.getZ(), 16D) / 16D * tileH) - 4;
        new PointerIcon().draw(MapType.LARGE_MAP, graphics, px, pz, 8, 8, false, 255);
        FaceIcon.getFace(player.getGameProfile()).draw(graphics, px, pz, 8, 8);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);
        if (updateInfo != null && Minecraft.getInstance().level != null && updateInfo.visibleAt(Minecraft.getInstance().level.getGameTime())) {
            int tx = x + gridX + 2, ty = y + gridY + 2;
            theme.drawString(graphics, updateInfo.summary(), tx, ty, Theme.SHADOW);
            int line = 1;
            for (Map.Entry<String, Integer> e : updateInfo.problems().entrySet()) {
                theme.drawString(graphics, Component.translatable(e.getKey()).append(": " + e.getValue()), tx, ty + 3 + theme.getFontHeight() * line++, Theme.SHADOW);
            }
        }
    }

    /** New seconds-from-now for a force-load expiry after one wheel notch: steps of an hour, a day or a week. */
    static long stepExpiry(long secondsLeft, int dir) {
        if (dir > 0) {
            return secondsLeft + (secondsLeft < DAY ? HOUR : secondsLeft < WEEK ? DAY : WEEK);
        }
        if (dir < 0) {
            if (secondsLeft <= DAY) {
                return Math.max(0L, secondsLeft - HOUR);
            }
            return secondsLeft <= WEEK ? Math.max(DAY, secondsLeft - DAY) : Math.max(WEEK, secondsLeft - WEEK);
        }
        return secondsLeft;
    }

    private static Component when(Date date, long now, boolean absolute, boolean future) {
        if (absolute) {
            return Component.literal("  " + DateFormat.getDateTimeInstance().format(date)).withStyle(ChatFormatting.GRAY);
        }
        long secs = Math.abs(date.getTime() - now) / 1000L;
        return Component.literal("  " + TimeUtils.prettyTimeString(secs) + (future ? " from now" : " ago")).withStyle(ChatFormatting.GRAY);
    }

    private class ChunkTile extends Button {
        final XZ pos;
        final int gx, gz;
        private long pendingExpirySend;

        ChunkTile(Panel parent, XZ pos, int gx, int gz) {
            super(parent, Component.empty(), Icon.empty());
            this.pos = pos;
            this.gx = gx;
            this.gz = gz;
        }

        /** Map entry for this chunk, without creating one when nothing is known about it yet. */
        @Nullable
        private MapChunk chunk() {
            MapRegion region = screen.getDimension().getRegion(XZ.regionFromChunk(pos.x(), pos.z()));
            region.getDataBlocking();
            return region.getMapChunk(XZ.of(pos.x() & 31, pos.z() & 31));
        }

        @Override
        public void onClicked(MouseButton button) {
            if (selection.isEmpty()) {
                dragStart = pos;
            }
            selection.add(pos);
        }

        @Override
        public boolean mouseDragged(int button, double dragX, double dragY) {
            if (isMouseOver() && (isMouseButtonDown(MouseButton.LEFT) || isMouseButtonDown(MouseButton.RIGHT))) {
                GuiClaimMode mode = ClaimsClientConfig.CLAIM_MODE.get();
                if (mode == GuiClaimMode.FREEHAND || dragStart == null) {
                    selection.add(pos);
                } else if (lastDragTile != this) {
                    selectShape(mode);
                }
                lastDragTile = this;
            }
            return super.mouseDragged(button, dragX, dragY);
        }

        /** Replaces the selection with a rectangle, or the largest circle that fits in it, spanning drag start to here. */
        private void selectShape(GuiClaimMode mode) {
            int minX = Math.min(dragStart.x(), pos.x()), maxX = Math.max(dragStart.x(), pos.x());
            int minZ = Math.min(dragStart.z(), pos.z()), maxZ = Math.max(dragStart.z(), pos.z());
            // circle: centred on the (integer) middle chunk, radius = shorter half-side
            int cx = (minX + maxX) / 2, cz = (minZ + maxZ) / 2;
            int radius = Math.min(cx - minX, cz - minZ);
            selection.clear();
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    int dx = x - cx, dz = z - cz;
                    if (mode == GuiClaimMode.RECTANGLE || Math.sqrt(dx * dx + dz * dz) - 0.5D <= radius) {
                        selection.add(XZ.of(x, z));
                    }
                }
            }
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            MapChunk chunk = chunk();
            if (chunk != null && chunk.getForceLoadedDate().isPresent() && !tabDown()) {
                chunk.getTeam().ifPresent(team -> {
                    // opposite hue to the claim colour so the marker stands out
                    Color4I c = team.getColor();
                    float[] hsb = Color4I.RGBtoHSB(c.redi(), c.greeni(), c.bluei(), null);
                    FORCE_LOADED.withColor(Color4I.hsb((hsb[0] + 0.5F) % 1F, hsb[1], hsb[2])).draw(graphics, x, y, w, h);
                });
            }
            if (isMouseOver() || selection.contains(pos)) {
                Color4I.WHITE.withAlpha(100).draw(graphics, x, y, w, h);
                CHECKERED.withColor(Color4I.GRAY.withAlpha(150)).draw(graphics, x, y, w, h);
            }
        }

        @Override
        public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            drawBackground(graphics, theme, x, y, w, h);
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            MapChunk chunk = chunk();
            if (chunk == null) {
                return;
            }
            chunk.getTeam().ifPresent(team -> {
                list.add(team.getName().copy().withStyle(ChatFormatting.WHITE));
                long now = System.currentTimeMillis();
                boolean alt = Screen.hasAltDown();
                chunk.getClaimedDate().ifPresent(d -> list.add(when(d, now, alt, false)));
                chunk.getForceLoadedDate().ifPresent(d -> {
                    list.add(Component.translatable("penguteams.claims.gui.force_loaded").withStyle(ChatFormatting.YELLOW));
                    list.add(when(d, now, alt, false));
                    chunk.getForceLoadExpiryDate().ifPresent(exp -> {
                        list.add(Component.translatable("penguteams.claims.gui.force_load_expires").withStyle(ChatFormatting.GOLD));
                        list.add(when(exp, now, alt, true));
                    });
                    LocalPlayer player = Minecraft.getInstance().player;
                    if (player != null && team.getRankForPlayer(player.getUUID()).isMemberOrBetter()) {
                        list.add(Component.translatable("penguteams.claims.gui.mouse_wheel_expiry").withStyle(ChatFormatting.DARK_GRAY));
                    }
                });
                if (!alt && (chunk.getClaimedDate().isPresent() || chunk.getForceLoadedDate().isPresent())) {
                    list.add(Component.translatable("penguteams.claims.gui.hold_alt_for_dates").withStyle(ChatFormatting.DARK_GRAY));
                }
            });
        }

        @Override
        public boolean mouseScrolled(double scroll) {
            MapChunk chunk = chunk();
            LocalPlayer player = Minecraft.getInstance().player;
            if (!isMouseOver() || chunk == null || player == null || chunk.getForceLoadedDate().isEmpty()
                    || !(useAdminRights() || chunk.isTeamMember(player))) {
                return super.mouseScrolled(scroll);
            }
            long now = System.currentTimeMillis();
            long left = chunk.getForceLoadExpiryDate().map(d -> Math.max(0L, d.getTime() - now) / 1000L).orElse(0L);
            chunk.updateForceLoadExpiryDate(now, stepExpiry(left, (int) Math.signum(scroll)) * 1000L);
            pendingExpirySend = now;
            return true;
        }

        @Override
        public void tick() {
            super.tick();
            // batch wheel notches: tell the server at most once a second
            if (pendingExpirySend > 0L && System.currentTimeMillis() - pendingExpirySend > 1000L) {
                pendingExpirySend = 0L;
                MapChunk chunk = chunk();
                if (chunk != null && Minecraft.getInstance().level != null) {
                    NetworkHelper.sendToServer(UpdateForceLoadExpiryPayload.of(pos.dim(Minecraft.getInstance().level), chunk.getForceLoadExpiryDate().orElse(null)));
                }
            }
        }
    }

    /** Result of the last claim request, shown over the grid for a few seconds (longer when there were problems). */
    record UpdateInfo(int total, int changed, Map<String, Integer> problems, long gameTime) {
        boolean visibleAt(long now) {
            return now - gameTime < 60L + 20L * problems.size();
        }

        Component summary() {
            ChatFormatting c = changed == 0 ? ChatFormatting.RED : changed < total ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            return Component.translatable("penguteams.claims.claim_result", changed, total).withStyle(ChatFormatting.UNDERLINE, c);
        }

        /** The most frequent problem, or null when everything worked. */
        @Nullable
        Component problemText() {
            return problems.entrySet().stream().max(Map.Entry.comparingByValue())
                    .map(e -> (Component) Component.translatable(e.getKey())).orElse(null);
        }

        /** One-line summary plus the most frequent problem, for the action bar. */
        Component actionBarText() {
            ChatFormatting c = changed == 0 ? ChatFormatting.RED : changed < total ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            MutableComponent text = Component.translatable("penguteams.claims.claim_result", changed, total).withStyle(c);
            Component problem = problemText();
            if (problem != null) {
                text.append(Component.literal(" - ").withStyle(ChatFormatting.GRAY)).append(problem.copy().withStyle(ChatFormatting.GRAY));
            }
            return text;
        }
    }
}
