package dev.penguteams.claims.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.TextureUtil;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ClaimsAPI;
import dev.penguteams.claims.api.client.event.MapIconEvent;
import dev.penguteams.claims.api.client.minimap.MinimapInfoComponent;
import dev.penguteams.claims.api.client.waypoint.Waypoint;
import dev.penguteams.claims.client.gui.ChunkScreen;
import dev.penguteams.claims.client.gui.LargeMapScreen;
import dev.penguteams.claims.client.gui.PointerIcon;
import dev.penguteams.claims.client.gui.WaypointAddScreen;
import dev.penguteams.claims.client.gui.WaypointEditorScreen;
import dev.penguteams.claims.client.map.ChunkUpdateTask;
import dev.penguteams.claims.client.map.MapDimension;
import dev.penguteams.claims.client.map.MapManager;
import dev.penguteams.claims.client.map.MapRegionData;
import dev.penguteams.claims.client.map.MapTask;
import dev.penguteams.claims.client.map.WaypointImpl;
import dev.penguteams.claims.client.map.WaypointManagerImpl;
import dev.penguteams.claims.client.map.WaypointType;
import dev.penguteams.claims.client.map.color.ColorMapLoader;
import dev.penguteams.claims.client.mapicon.EntityIconUtils;
import dev.penguteams.claims.client.mapicon.EntityMapIcon;
import dev.penguteams.claims.client.mapicon.TrackedPlayerMapIcon;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.client.CustomClickEvent;
import dev.penguteams.core.client.config.StringConfig;
import dev.penguteams.core.client.icon.EntityIconLoader;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.input.InputHelper;
import dev.penguteams.core.client.sidebar.SidebarButtonCreatedEvent;
import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.event.ClientTeamPropertiesChangedEvent;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/** Client state of the claims module: map lifecycle, key bindings, tick work, map icon collection. */
public final class ClaimsClientImpl {
    /** Single worker thread for map IO, chunk scanning and image rendering. */
    public static final ExecutorService MAP_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Pengu's Teams map worker");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    public static final ResourceLocation OPEN_MAP_CLICK = ClaimsAPI.rl("open_map");
    public static final ResourceLocation OPEN_CLAIM_CLICK = ClaimsAPI.rl("open_claim_gui");
    public static final ResourceLocation MAP_SIDEBAR_BUTTON = PenguTeams.id("claims/chunks");

    private static final String KEY_CATEGORY = "key.categories.penguteams.claims";
    /** Region images are written to disk at least this often while playing (and when the pause menu opens). */
    private static final long REGION_SAVE_INTERVAL_MS = 60_000L;
    public final KeyMapping openMapKey = key("key.penguteams.claims.map", GLFW.GLFW_KEY_M);
    public final KeyMapping toggleMinimapKey = key("key.penguteams.claims.toggle_minimap", InputConstants.UNKNOWN.getValue());
    public final KeyMapping openClaimManagerKey = key("key.penguteams.claims.claim_manager", InputConstants.UNKNOWN.getValue());
    public final KeyMapping zoomInKey = key("key.penguteams.claims.minimap.zoomIn", GLFW.GLFW_KEY_EQUAL);
    public final KeyMapping zoomOutKey = key("key.penguteams.claims.minimap.zoomOut", GLFW.GLFW_KEY_MINUS);
    public final KeyMapping addWaypointKey = key("key.penguteams.claims.add_waypoint", InputConstants.UNKNOWN.getValue());
    public final KeyMapping waypointManagerKey = key("key.penguteams.claims.waypoint_manager", InputConstants.UNKNOWN.getValue());

    private final Map<UUID, TrackedPlayerMapIcon> longRangePlayers = new LinkedHashMap<>();
    private final Map<ChunkPos, IntOpenHashSet> rerenderCache = new HashMap<>();
    private final List<MinimapInfoComponent> sortedComponents = new ArrayList<>();
    @Nullable
    private SendGeneralDataPayload.GeneralChunkData generalData;
    private long tickCounter;
    private long nextRegionSave;
    private volatile boolean minimapUpdateScheduled;
    private volatile long lastMapIconUpdate;
    private int renderedDebugCount;
    private double prevZoom = 1D;
    private long lastZoomTime;

    // smoothed player position for the HUD
    double prevPlayerX, prevPlayerY, prevPlayerZ;
    double currentPlayerX, currentPlayerY, currentPlayerZ;

    public static final ClaimsClientImpl INSTANCE = new ClaimsClientImpl();

    private ClaimsClientImpl() {
    }

    private static KeyMapping key(String name, int code) {
        return InputHelper.createKeyMapping(name, KEY_CATEGORY, code, KeyModifier.NONE, KeyConflictContext.IN_GAME);
    }

    // ---------------------------------------------------------------- textures

    /** Allocates an RGBA texture of the given size (render thread). */
    public static int generateTextureId(int w, int h) {
        int id = TextureUtil.generateTextureId();
        TextureUtil.prepareImage(id, w, h);
        return id;
    }

    // ---------------------------------------------------------------- lifecycle

    void onLogin(UUID serverId) {
        ClaimsModule.LOGGER.debug("Loading client map data for server {}", serverId);
        rerenderCache.clear();
        longRangePlayers.clear();
        generalData = null;
        renderedDebugCount = 0;
        ColorMapLoader.clearCaches();
        MapManager.startUp(serverId);
        setupComponents();
        prevZoom = ClaimsClientConfig.MINIMAP_ZOOM.get();
        scheduleMinimapUpdate();
        refreshMinimapIcons();
    }

    void onLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        MapManager.shutdown();
        ClientTaskQueue.clear();
        rerenderCache.clear();
        longRangePlayers.clear();
        VisibleClientPlayers.clear();
        generalData = null;
        MinimapRenderer.INSTANCE.reset();
    }

    /** Queues work on the map worker; once the game is shutting down (worker stopped) it runs inline instead. */
    public static void runOnMapThread(Runnable task) {
        try {
            MAP_EXECUTOR.execute(task);
        } catch (RejectedExecutionException ex) {
            task.run();
        }
    }

    /** Called from {@code Util.shutdownExecutors} (game exit): finish pending writes. */
    public static void shutdownMapExecutor() {
        MAP_EXECUTOR.shutdown();
        try {
            if (!MAP_EXECUTOR.awaitTermination(10, TimeUnit.SECONDS)) {
                MAP_EXECUTOR.shutdownNow();
            }
        } catch (InterruptedException ex) {
            MAP_EXECUTOR.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // ---------------------------------------------------------------- simple state

    public void scheduleMinimapUpdate() {
        minimapUpdateScheduled = true;
    }

    boolean consumeMinimapUpdate() {
        boolean b = minimapUpdateScheduled;
        minimapUpdateScheduled = false;
        return b;
    }

    public void refreshMinimapIcons() {
        lastMapIconUpdate = 0L;
    }

    long getLastMapIconUpdate() {
        return lastMapIconUpdate;
    }

    void setLastMapIconUpdate(long t) {
        lastMapIconUpdate = t;
    }

    public Set<ChunkPos> getPendingRerender() {
        return Set.copyOf(rerenderCache.keySet());
    }

    public int getRenderedDebugCount() {
        return renderedDebugCount;
    }

    @Nullable
    public SendGeneralDataPayload.GeneralChunkData getGeneralData() {
        return generalData;
    }

    void setGeneralData(SendGeneralDataPayload.GeneralChunkData data) {
        generalData = data;
    }

    public List<MinimapInfoComponent> getSortedComponents() {
        return sortedComponents;
    }

    /** Rebuilds the ordered list of enabled minimap info components from the config. */
    public void setupComponents() {
        List<MinimapInfoComponent> all = ClaimsAPI.clientApi().getMinimapComponents();
        Map<ResourceLocation, MinimapInfoComponent> byId = new LinkedHashMap<>();
        all.forEach(c -> byId.put(c.id(), c));
        List<String> order = new ArrayList<>(ClaimsClientConfig.MINIMAP_INFO_ORDER.get());
        boolean changed = false;
        for (ResourceLocation id : byId.keySet()) {
            if (!order.contains(id.toString())) {
                order.add(id.toString());
                changed = true;
            }
        }
        if (changed) {
            ClaimsClientConfig.MINIMAP_INFO_ORDER.set(order);
            ClaimsClientConfig.save();
        }
        List<MinimapInfoComponent> sorted = new ArrayList<>();
        for (String s : order) {
            ResourceLocation id = ResourceLocation.tryParse(s);
            MinimapInfoComponent c = id == null ? null : byId.get(id);
            if (c != null && ClaimsAPI.clientApi().isMinimapComponentEnabled(c)) {
                sorted.add(c);
            }
        }
        sortedComponents.clear();
        sortedComponents.addAll(sorted);
    }

    // ---------------------------------------------------------------- zoom

    private void changeZoom(boolean in) {
        prevZoom = getZoom();
        double z = Mth.clamp(ClaimsClientConfig.MINIMAP_ZOOM.get() + (in ? 1D : -1D), 1D, 4D);
        lastZoomTime = System.currentTimeMillis();
        ClaimsClientConfig.MINIMAP_ZOOM.set(z);
    }

    /** Current minimap zoom, animated for a short time after a change. */
    public float getZoom() {
        double z = ClaimsClientConfig.MINIMAP_ZOOM.get();
        if (prevZoom != z) {
            long duration = (long) (400D / z);
            long t = Mth.clamp(System.currentTimeMillis() - lastZoomTime, 0L, duration);
            if (t >= duration) {
                prevZoom = z;
                return (float) z;
            }
            return (float) Mth.lerp(t / (double) duration, prevZoom, z);
        }
        return (float) z;
    }

    // ---------------------------------------------------------------- events

    void onCustomClick(CustomClickEvent event) {
        if (event.id().equals(OPEN_MAP_CLICK)) {
            if (LargeMapScreen.openMap()) {
                event.setHandled();
            }
        } else if (event.id().equals(OPEN_CLAIM_CLICK)) {
            ChunkScreen.openChunkScreen();
            event.setHandled();
        }
    }

    void onSidebarButtonCreated(SidebarButtonCreatedEvent event) {
        if (event.getButton().getId().equals(MAP_SIDEBAR_BUTTON)) {
            event.getButton().addVisibilityCondition(() -> {
                LocalPlayer p = Minecraft.getInstance().player;
                return p != null && ClaimsWorldConfig.playerHasMapStage(p);
            });
        }
    }

    void onScreenInit(ScreenEvent.Init.Pre event) {
        if (event.getScreen() instanceof PauseScreen) {
            nextRegionSave = System.currentTimeMillis() + REGION_SAVE_INTERVAL_MS;
            MapManager.getInstance().ifPresent(MapManager::saveAllRegions);
        }
    }

    void onTeamPropertiesChanged(ClientTeamPropertiesChangedEvent event) {
        MapManager.getInstance().ifPresent(m -> m.updateAllRegions(false));
    }

    void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            prevPlayerX = currentPlayerX;
            prevPlayerY = currentPlayerY;
            prevPlayerZ = currentPlayerZ;
            currentPlayerX = mc.player.getX();
            currentPlayerY = mc.player.getY();
            currentPlayerZ = mc.player.getZ();
        }
    }

    void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        handleKeys(mc);
        ClientLevel level = mc.level;
        MapManager manager = MapManager.getInstance().orElse(null);
        if (level == null || manager == null) {
            return;
        }
        MapDimension.getCurrent().ifPresent(dim -> {
            if (!dim.dimension.equals(level.dimension())) {
                MapDimension.clearCurrentDimension();
                longRangePlayers.clear();
                scheduleMinimapUpdate();
                refreshMinimapIcons();
            }
        });
        if (tickCounter % ClaimsClientConfig.RERENDER_QUEUE_TICKS.get() == 0L) {
            runRerenderTasks(level, manager);
        }
        if (tickCounter % ClaimsClientConfig.TASK_QUEUE_TICKS.get() == 0L) {
            ClientTaskQueue.runQueuedTasks();
        }
        int release = ClaimsClientConfig.REGION_RELEASE_TIME.get();
        if (release > 0 && tickCounter > 0 && tickCounter % (release * 20L) == 0L) {
            manager.releaseStaleRegionData(release * 1000L);
        }
        if (mc.screen == null) {
            manager.checkForRegionPurge();
        }
        long now = System.currentTimeMillis();
        if (nextRegionSave == 0L) {
            nextRegionSave = now + REGION_SAVE_INTERVAL_MS;
        } else if (now >= nextRegionSave) {
            nextRegionSave = now + REGION_SAVE_INTERVAL_MS;
            manager.saveAllRegions();
        }
        if (mc.player != null && tickCounter % 10L == 0L) {
            maybeClearDeathpoint(mc.player);
        }
        manager.firePendingUpdateEvents();
        tickCounter++;
    }

    private void handleKeys(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || InputConstants.isKeyDown(mc.getWindow().getWindow(), InputConstants.KEY_F3)) {
            drain();
            return;
        }
        // claiming does not need the mapping game stage
        while (openClaimManagerKey.consumeClick()) {
            ChunkScreen.openChunkScreen();
        }
        if (!ClaimsWorldConfig.playerHasMapStage(player)) {
            drain();
            return;
        }
        while (openMapKey.consumeClick()) {
            LargeMapScreen.openMap();
        }
        while (toggleMinimapKey.consumeClick()) {
            ClaimsClientConfig.MINIMAP_ENABLED.set(!ClaimsClientConfig.MINIMAP_ENABLED.get());
            ClaimsClientConfig.save();
        }
        while (zoomInKey.consumeClick()) {
            changeZoom(true);
        }
        while (zoomOutKey.consumeClick()) {
            changeZoom(false);
        }
        while (addWaypointKey.consumeClick()) {
            if (MapManager.getInstance().isPresent()) {
                StringConfig name = new StringConfig();
                // opened on the next frame so the key press does not end up in the text box
                mc.tell(() -> new WaypointAddScreen(name, player).openGui());
            }
        }
        while (waypointManagerKey.consumeClick()) {
            new WaypointEditorScreen().openGui();
        }
    }

    private void drain() {
        for (KeyMapping k : new KeyMapping[]{openMapKey, toggleMinimapKey, zoomInKey, zoomOutKey, addWaypointKey, waypointManagerKey}) {
            while (k.consumeClick()) {
                // discard
            }
        }
    }

    // ---------------------------------------------------------------- chunk scanning

    private void runRerenderTasks(Level level, MapManager manager) {
        if (rerenderCache.isEmpty()) {
            return;
        }
        rerenderCache.forEach((pos, columns) -> {
            ChunkAccess chunk = level.getChunk(pos.x, pos.z, ChunkStatus.FULL, false);
            if (chunk != null) {
                queueOrExecute(new ChunkUpdateTask(manager, level, chunk, columns.toIntArray()));
            }
        });
        rerenderCache.clear();
    }

    public void queueOrExecute(MapTask task) {
        runOnMapThread(task);
    }

    /** A block changed: rescan its column at the next rerender pass. */
    public void rerender(BlockPos pos) {
        if (MapManager.getInstance().isEmpty()) {
            return;
        }
        IntOpenHashSet set = rerenderCache.computeIfAbsent(new ChunkPos(pos), p -> new IntOpenHashSet());
        if (set.add((pos.getX() & 15) + ((pos.getZ() & 15) << 4)) && ClaimsClientConfig.DEBUG_INFO.get()) {
            renderedDebugCount++;
        }
    }

    /** A full chunk arrived from the server. */
    public void onChunkLoaded(int x, int z) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        // the map manager may not exist yet right after joining; the task then waits for it on the map thread
        MapManager manager = MapManager.getInstance().orElse(null);
        ChunkAccess chunk = level.getChunk(x, z, ChunkStatus.FULL, false);
        if (chunk != null) {
            queueOrExecute(new ChunkUpdateTask(manager, level, chunk));
        }
    }

    // ---------------------------------------------------------------- server driven

    void handlePlayerDeath(GlobalPos pos, int deathNumber) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!ClaimsClientConfig.DEATH_WAYPOINTS.get() || player == null || !ClaimsWorldConfig.playerHasMapStage(player)) {
            return;
        }
        MapManager.getInstance().ifPresent(m -> {
            MapDimension dim = m.getDimension(pos.dimension());
            WaypointManagerImpl wpm = dim.getWaypointManager();
            for (WaypointImpl w : wpm.getDeathpoints()) {
                w.setHidden(true);
                w.refreshIcon();
            }
            wpm.add(new WaypointImpl(WaypointType.DEATH, dim, pos.pos()).setName("Death #" + deathNumber).setColor(0xFF0000));
        });
    }

    private void maybeClearDeathpoint(LocalPlayer player) {
        int maxDist = ClaimsClientConfig.DEATH_WAYPOINT_AUTOREMOVE_DISTANCE.get();
        if (maxDist <= 0 || Minecraft.getInstance().screen != null) {
            return;
        }
        MapManager.getInstance().ifPresent(m -> {
            WaypointManagerImpl wpm = m.getDimension(player.level().dimension()).getWaypointManager();
            wpm.getNearestDeathpoint(player).ifPresent(wp -> {
                if (wp.getDistanceSq(player) < (double) maxDist * maxDist) {
                    wpm.remove(wp);
                    wpm.getNearestDeathpoint(player).ifPresent(next -> {
                        next.setHidden(false);
                        next.refreshIcon();
                    });
                    player.displayClientMessage(Component.translatable("penguteams.claims.deathpoint_removed", wp.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
                }
            });
        });
    }

    void updateTrackedPlayerPos(GameProfile profile, @Nullable BlockPos pos) {
        boolean changed;
        if (pos == null) {
            changed = longRangePlayers.remove(profile.getId()) != null;
        } else {
            TrackedPlayerMapIcon icon = longRangePlayers.get(profile.getId());
            if (icon == null) {
                longRangePlayers.put(profile.getId(), new TrackedPlayerMapIcon(profile, Vec3.atCenterOf(pos)));
                changed = true;
            } else {
                icon.setPos(Vec3.atCenterOf(pos));
                changed = false;
            }
        }
        if (changed) {
            refreshMinimapIcons();
            LargeMapScreen.refreshIconsIfOpen();
        }
    }

    @Nullable
    static Waypoint addWaypoint(String name, GlobalPos pos, int color) {
        return ClaimsAPI.clientApi().getWaypointManager(pos.dimension()).map(m -> {
            Waypoint w = m.addWaypointAt(pos.pos(), name);
            w.setColor(color);
            return w;
        }).orElse(null);
    }

    // ---------------------------------------------------------------- map icons

    void collectMapIcons(MapIconEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) {
            return;
        }
        boolean minimap = event.getMapType().isMinimap();
        Optional<MapDimension> dimOpt = MapManager.getInstance().map(m -> m.getDimension(event.getDimension()));
        if (ClaimsClientConfig.MINIMAP_WAYPOINTS.get()) {
            dimOpt.ifPresent(dim -> {
                for (WaypointImpl w : dim.getWaypointManager().getWaypointList()) {
                    if (!w.isHidden() || !minimap) {
                        event.add(w.getMapIcon());
                    }
                }
            });
        }
        boolean sameDim = level.dimension().equals(event.getDimension());
        if (!sameDim) {
            return;
        }
        if (ClaimsClientConfig.MINIMAP_ENTITIES.get()) {
            boolean surfaceOnly = ClaimsClientConfig.ONLY_SURFACE_ENTITIES.get() && !level.dimensionType().hasCeiling();
            for (Entity entity : level.entitiesForRendering()) {
                if (!EntityIconUtils.shouldEntityRender(entity, self)) {
                    continue;
                }
                Optional<EntityIconLoader.EntityIconSettings> settings = EntityIconLoader.getSettings(entity.getType());
                if (settings.isEmpty()) {
                    continue;
                }
                Icon icon = EntityIconLoader.getIcon(entity);
                if (icon.isEmpty()) {
                    continue;
                }
                if (surfaceOnly && dimOpt.isPresent()) {
                    int x = Mth.floor(entity.getX());
                    int z = Mth.floor(entity.getZ());
                    MapRegionData data = dimOpt.get().getRegion(XZ.regionFromBlock(x, z)).getData();
                    if (data == null || entity.getY() < data.height[MapRegionData.index(x, z)] - 10) {
                        continue;
                    }
                }
                event.add(new EntityMapIcon(entity, icon, settings.get().widthHeight()));
            }
        }
        if (ClaimsClientConfig.MINIMAP_PLAYER_HEADS.get()) {
            for (AbstractClientPlayer p : level.players()) {
                if (p == self || p.isInvisibleTo(self) || !VisibleClientPlayers.isPlayerVisible(p)) {
                    continue;
                }
                if (longRangePlayers.remove(p.getUUID()) != null) {
                    LargeMapScreen.refreshIconsIfOpen();
                }
                event.add(new EntityMapIcon(p, FaceIcon.getFace(p.getGameProfile())));
            }
            longRangePlayers.values().forEach(event::add);
        }
        if (!minimap) {
            PointerIconMode mode = ClaimsClientConfig.POINTER_ICON_MODE.get();
            if (mode.showFace()) {
                event.add(new EntityMapIcon(self, FaceIcon.getFace(self.getGameProfile())));
            }
            if (mode.showPointer()) {
                event.add(new PointerIcon());
            }
        }
    }

    /** Re-reads things that depend on the client config after it was edited. */
    static void onClientConfigEdited() {
        INSTANCE.setupComponents();
        INSTANCE.refreshMinimapIcons();
        MapManager.getInstance().ifPresent(m -> m.updateAllRegions(false));
    }
}
