package dev.penguteams.claims.client.integration.journeymap;

import dev.penguteams.PenguTeams;
import dev.penguteams.claims.client.gui.ClaimPanelScreen;
import dev.penguteams.claims.client.gui.ClaimPanelState;
import dev.penguteams.claims.net.ClaimPanelRequestPayload;
import dev.penguteams.claims.client.gui.ChunkScreen;
import dev.penguteams.claims.net.RequestChunkChangePayload;
import dev.penguteams.claims.net.RequestChunkChangePayload.ChunkChangeOp;
import dev.penguteams.core.math.XZ;
import dev.penguteams.core.net.NetworkHelper;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.Context;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.event.FullscreenDisplayEvent;
import journeymap.api.v2.client.event.FullscreenMapEvent;
import journeymap.api.v2.client.event.PopupMenuEvent;
import journeymap.api.v2.client.fullscreen.IFullscreen;
import journeymap.api.v2.client.fullscreen.IThemeButton;
import journeymap.api.v2.client.fullscreen.ModPopupMenu;
import journeymap.api.v2.client.model.MapPolygonWithHoles;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.client.util.PolygonHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Claiming from JourneyMap's fullscreen map.
 * <ul>
 *     <li>A "Claim Mode" toggle on the fullscreen toolbar. While it is on, left click or drag claims chunks, right
 *     click or drag releases them, and holding Shift force-loads / stops force-loading instead (same mouse mapping as
 *     the claim manager). The chunks being dragged over are previewed on the map and sent when the button is
 *     released.</li>
 *     <li>A "Pengu's Teams" entry in the right-click menu (when claim mode is off) with the same actions for the
 *     chunk under the cursor, plus a shortcut to the claim manager.</li>
 * </ul>
 * The server applies changes in the player's current dimension, so changes on a map of another dimension are
 * refused client-side with a message. All methods run on the client main thread.
 */
final class ClaimModeHandler {
    static final ResourceLocation ICON = PenguTeams.id("textures/gui/journeymap/claim_mode.png");
    static final ResourceLocation PERSONAL_ICON = PenguTeams.id("textures/gui/journeymap/personal_mode.png");
    private static final int MAX_SELECTION = 1024;
    private static final int PREVIEW_ORDER = 200;

    private final IClientAPI api;
    private final String modId;

    private boolean claimMode;
    /** Drag in progress: which mouse button, what it does, where, and the chunks covered so far. */
    private int activeButton = -1;
    private ChunkChangeOp activeOp;
    private ResourceKey<Level> activeDim;
    private final Set<XZ> selection = new LinkedHashSet<>();
    private boolean previewDirty;
    @Nullable
    private XZ lastChunk;
    @Nullable
    private IFullscreen fullscreen;
    @Nullable
    private ResourceKey<Level> hoverDim;
    @Nullable
    private BlockPos hoverPos;
    private boolean rightWasDown;
    private final List<PolygonOverlay> preview = new ArrayList<>();
    private boolean loggedFailure;

    ClaimModeHandler(IClientAPI api, String modId) {
        this.api = api;
        this.modId = modId;
    }

    // ---------------------------------------------------------------- toolbar

    void onAddonButtons(FullscreenDisplayEvent.AddonButtonDisplayEvent event) {
        onFullscreenOpened(event);
        try {
            IThemeButton button = event.getThemeButtonDisplay().addThemeToggleButton(
                    I18n.get("penguteams.claims.journeymap.claim_mode.on"),
                    I18n.get("penguteams.claims.journeymap.claim_mode.off"),
                    ICON, claimMode, b -> {
                        claimMode = !claimMode;
                        b.setToggled(claimMode);
                        if (!claimMode) {
                            cancelSelection();
                        }
                    });
            button.setTooltip(I18n.get("penguteams.claims.journeymap.claim_mode.tooltip").split("\n"));
        } catch (Throwable ex) {
            logOnce("Could not add the claim mode button to JourneyMap", ex);
        }
        // "Just me" toggle: whether new claims become personal claims (party members only)
        try {
            requestPanelInfo();
            if (!"none".equals(ClaimPanelState.mode())) {
                IThemeButton personal = event.getThemeButtonDisplay().addThemeToggleButton(
                        I18n.get("penguteams.claims.journeymap.personal.on"),
                        I18n.get("penguteams.claims.journeymap.personal.off"),
                        PERSONAL_ICON, ClaimPanelState.personal(), b -> {
                            boolean now = !ClaimPanelState.personal();
                            b.setToggled(now);
                            NetworkHelper.sendToServer(new ClaimPanelRequestPayload(currentDim(), 0, 0, "mode", now ? "personal" : "team", false));
                        });
                personal.setTooltip(I18n.get("penguteams.claims.journeymap.personal.tooltip").split("\n"));
            }
        } catch (Throwable ex) {
            logOnce("Could not add the personal claims button to JourneyMap", ex);
        }
    }

    // ---------------------------------------------------------------- claim mode mouse handling
    //
    // JourneyMap only reports some mouse input to add-ons (right-button drags in particular are not reported on every
    // version), so the gesture itself is driven by polling the mouse buttons once per frame while JourneyMap's
    // fullscreen map is open. JourneyMap's click and drag events are used to learn which block is under the cursor
    // and to stop the map from panning or opening its menu while claim mode is on.

    void onFullscreenOpened(FullscreenDisplayEvent.AddonButtonDisplayEvent event) {
        fullscreen = event.getFullscreen();
    }

    void onClick(FullscreenMapEvent.ClickEvent event) {
        hover(event.getLevel(), event.getLocation());
        if (claimMode && event.getStage() == FullscreenMapEvent.Stage.PRE && isClaimButton(event.getButton())) {
            event.cancel(); // no panning and no context menu in claim mode
            if (activeButton == -1 && isMouseDown(event.getButton())) {
                start(event.getButton());
            }
        }
    }

    void onDrag(FullscreenMapEvent.MouseDraggedEvent event) {
        hover(event.getLevel(), event.getLocation());
        if (claimMode && event.getStage() == FullscreenMapEvent.Stage.PRE && isClaimButton(event.getButton())) {
            event.cancel();
        }
    }

    void onMove(FullscreenMapEvent.MouseMoveEvent event) {
        hover(event.getLevel(), event.getLocation());
    }

    /** Every frame of JourneyMap's fullscreen map: start, extend and finish the drag. */
    void onScreenRender(ScreenEvent.Render.Post event) {
        boolean onMap = claimMode && isJourneyMapFullscreen(event.getScreen());
        boolean rightDown = onMap && isMouseDown(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        if (activeButton == -1 && onMap && hoverPos != null) {
            // JourneyMap reports left presses but not always right ones: start a right drag on the frame the button
            // goes down. (Left is not polled, so clicking toolbar buttons never claims anything.)
            if (rightDown && !rightWasDown) {
                start(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            }
        }
        rightWasDown = rightDown;

        if (activeButton != -1) {
            if (!onMap) {
                cancelSelection(); // map closed or claim mode turned off mid-drag
            } else if (isMouseDown(activeButton)) {
                extendTo(hoverDim, hoverPos);
            } else {
                finish();
            }
        }
        if (previewDirty) {
            previewDirty = false;
            redrawPreview();
        }
    }

    /** Safety net when no frame is rendered (e.g. the window lost focus while dragging). */
    void onClientTick(ClientTickEvent.Post event) {
        if (activeButton != -1 && !isMouseDown(activeButton)) {
            finish();
        }
        if (previewDirty) {
            previewDirty = false;
            redrawPreview();
        }
    }

    void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        cancelSelection();
        claimMode = false;
        fullscreen = null;
        hoverDim = null;
        hoverPos = null;
    }

    private void hover(@Nullable ResourceKey<Level> dim, @Nullable BlockPos pos) {
        if (pos != null) {
            hoverDim = dim;
            hoverPos = pos;
            if (activeButton != -1 && isMouseDown(activeButton)) {
                extendTo(dim, pos);
            }
        }
    }

    private void start(int button) {
        if (hoverPos == null || !checkDimension(hoverDim)) {
            return;
        }
        activeButton = button;
        activeOp = ChunkChangeOp.create(button == GLFW.GLFW_MOUSE_BUTTON_LEFT, Screen.hasShiftDown());
        activeDim = hoverDim;
        selection.clear();
        lastChunk = null;
        extendTo(hoverDim, hoverPos);
    }

    /** Adds the chunk under the cursor, and every chunk on the straight line from the previous one (fast drags). */
    private void extendTo(@Nullable ResourceKey<Level> dim, @Nullable BlockPos pos) {
        if (pos == null || !Objects.equals(dim, activeDim)) {
            return;
        }
        XZ chunk = XZ.chunkFromBlock(pos.getX(), pos.getZ());
        if (chunk.equals(lastChunk)) {
            return;
        }
        if (lastChunk == null) {
            add(chunk);
        } else {
            int x0 = lastChunk.x(), z0 = lastChunk.z();
            int dx = chunk.x() - x0, dz = chunk.z() - z0;
            int steps = Math.min(Math.max(Math.abs(dx), Math.abs(dz)), 256);
            for (int i = 1; i <= steps; i++) {
                add(XZ.of(x0 + Math.round(dx * (float) i / steps), z0 + Math.round(dz * (float) i / steps)));
            }
        }
        lastChunk = chunk;
    }

    private void add(XZ chunk) {
        if (selection.size() < MAX_SELECTION && selection.add(chunk)) {
            previewDirty = true;
        }
    }

    private void finish() {
        if (!selection.isEmpty() && activeOp != null) {
            send(activeOp, new HashSet<>(selection));
            playClick();
        }
        cancelSelection();
    }

    private void cancelSelection() {
        activeButton = -1;
        activeOp = null;
        activeDim = null;
        lastChunk = null;
        if (!selection.isEmpty()) {
            selection.clear();
            previewDirty = true;
        }
    }

    private boolean isJourneyMapFullscreen(@Nullable Screen screen) {
        if (screen == null) {
            return false;
        }
        IFullscreen fs = fullscreen;
        if (fs != null && fs.getScreen() == screen) {
            return true;
        }
        String name = screen.getClass().getName();
        return name.startsWith("journeymap.") && name.contains("Fullscreen");
    }

    private static boolean isClaimButton(int button) {
        return button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    private void redrawPreview() {
        preview.forEach(api::remove);
        preview.clear();
        if (selection.isEmpty() || activeDim == null) {
            return;
        }
        int color = switch (activeOp) {
            case CLAIM -> 0x55FF55;
            case UNCLAIM -> 0xFF5555;
            case LOAD -> 0xFFAA00;
            case UNLOAD -> 0xAAAAAA;
        };
        ShapeProperties shape = new ShapeProperties()
                .setFillColor(color).setFillOpacity(0.35F)
                .setStrokeColor(0xFFFFFF).setStrokeOpacity(0.9F).setStrokeWidth(1.5F);
        Set<ChunkPos> chunks = new HashSet<>(selection.size());
        selection.forEach(xz -> chunks.add(new ChunkPos(xz.x(), xz.z())));
        try {
            for (MapPolygonWithHoles polygon : PolygonHelper.createChunksPolygon(chunks, 64)) {
                PolygonOverlay overlay = new PolygonOverlay(modId, activeDim, shape, polygon);
                overlay.setDisplayOrder(PREVIEW_ORDER).setActiveUIs(Context.UI.Fullscreen);
                api.show(overlay);
                preview.add(overlay);
            }
        } catch (Throwable ex) {
            logOnce("JourneyMap refused the claim selection preview", ex);
        }
    }

    // ---------------------------------------------------------------- right-click menu

    void onPopupMenu(PopupMenuEvent.FullscreenPopupMenuEvent event) {
        if (claimMode) {
            event.cancel(); // right button releases chunks in claim mode
            return;
        }
        try {
            ModPopupMenu menu = event.getPopupMenu().createSubItemList(I18n.get("penguteams.claims.journeymap.menu"));
            ResourceKey<Level> dim = event.getFullscreen().getUiState().dimension;
            menu.addMenuItem(I18n.get("penguteams.claims.journeymap.settings"), pos -> ClaimPanelScreen.request(
                    (dim != null ? dim : Minecraft.getInstance().level.dimension()).location().toString(), pos.getX() >> 4, pos.getZ() >> 4));
            menu.addMenuItem(I18n.get("penguteams.claims.mgui.title"), pos -> dev.penguteams.claims.client.gui.MarketScreen.request());
            menu.addMenuItem(I18n.get("penguteams.claims.journeymap.claim"), pos -> single(ChunkChangeOp.CLAIM, dim, pos));
            menu.addMenuItem(I18n.get("penguteams.claims.journeymap.unclaim"), pos -> single(ChunkChangeOp.UNCLAIM, dim, pos));
            menu.addMenuItem(I18n.get("penguteams.claims.journeymap.load"), pos -> single(ChunkChangeOp.LOAD, dim, pos));
            menu.addMenuItem(I18n.get("penguteams.claims.journeymap.unload"), pos -> single(ChunkChangeOp.UNLOAD, dim, pos));
            menu.addMenuItem(I18n.get("penguteams.claims.gui.claimed_chunks"), pos -> Minecraft.getInstance().execute(ChunkScreen::openChunkScreen));
        } catch (Throwable ex) {
            logOnce("Could not add claim actions to JourneyMap's map menu", ex);
        }
    }

    private void single(ChunkChangeOp op, @Nullable ResourceKey<Level> dim, BlockPos pos) {
        if (checkDimension(dim)) {
            send(op, Set.of(XZ.chunkFromBlock(pos.getX(), pos.getZ())));
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Asks the server for the claim mode (and the panel of the player's chunk) without opening anything. */
    private static void requestPanelInfo() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            NetworkHelper.sendToServer(new ClaimPanelRequestPayload(currentDim(), mc.player.chunkPosition().x, mc.player.chunkPosition().z, "info", "", false));
        }
    }

    private static String currentDim() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? "minecraft:overworld" : mc.level.dimension().location().toString();
    }

    private static void send(ChunkChangeOp op, Set<XZ> chunks) {
        NetworkHelper.sendToServer(new RequestChunkChangePayload(op, chunks, false, Optional.empty()));
    }

    /** The server applies changes in the player's dimension; refuse (with a message) when the map shows another. */
    private static boolean checkDimension(@Nullable ResourceKey<Level> dim) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        if (dim != null && !dim.equals(mc.level.dimension())) {
            mc.player.displayClientMessage(Component.translatable("penguteams.claims.journeymap.wrong_dimension").withStyle(ChatFormatting.RED), true);
            return false;
        }
        return true;
    }

    private static boolean isMouseDown(int button) {
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), button) == GLFW.GLFW_PRESS;
    }

    private void logOnce(String message, Throwable ex) {
        if (!loggedFailure) {
            loggedFailure = true;
            PenguTeams.LOGGER.warn(message, ex);
        }
    }
}
