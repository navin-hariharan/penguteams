package dev.penguteams.claims.client.map;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.ClientTaskQueue;
import dev.penguteams.claims.net.RegionSyncKey;
import dev.penguteams.core.icon.Color4I;
import dev.penguteams.core.math.XZ;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * One 512x512 block (32x32 chunk) area of a dimension's map: lazily loaded raw data, the rendered RGBA image
 * and its GL texture.
 */
public final class MapRegion implements MapTask {
    public static final Color4I GRID_COLOR = Color4I.rgba(70, 70, 70, 50);

    public final MapDimension dimension;
    public final XZ pos;
    @Nullable
    private volatile MapRegionData data;
    private volatile long lastDataAccess;
    private volatile boolean loadingData;
    private volatile boolean shouldSave;
    @Nullable
    private NativeImage image;
    private volatile boolean imageNeedsRender = true;
    private volatile boolean textureNeedsUpload = true;
    private volatile boolean renderingImage;
    private volatile boolean imageReady;
    private int textureId = -1;
    /** Set when the image was released while the map thread was still drawing into it; closed when that finishes. */
    private boolean closeImageAfterRender;
    private final Object dataLoadLock = new Object();
    private final Map<XZ, MapChunk> chunks = new HashMap<>();

    public MapRegion(MapDimension dimension, XZ pos) {
        this.dimension = dimension;
        this.pos = pos;
    }

    private Object lock() {
        return dimension.getManager().lock;
    }

    public void created() {
        dimension.markDirty();
    }

    public boolean isDataLoaded() {
        return data != null;
    }

    public long getLastDataAccess() {
        return lastDataAccess;
    }

    public boolean isMapImageLoaded() {
        return imageReady;
    }

    /**
     * Loads the data on the calling thread if needed. The file is read under this region's own lock, not the
     * manager-wide one, so the render thread (minimap, claim owner lookups) never waits on another region's disk read.
     */
    public MapRegionData getDataBlocking() {
        MapRegionData d = data;
        if (d == null) {
            synchronized (dataLoadLock) {
                d = data;
                if (d == null) {
                    d = new MapRegionData(this);
                    try {
                        d.read();
                    } catch (Exception ex) {
                        ClaimsModule.LOGGER.error("Could not read map region {} of {}", this, dimension, ex);
                    }
                    data = d;
                    loadingData = false;
                }
            }
        }
        lastDataAccess = System.currentTimeMillis();
        return d;
    }

    /** Returns the data if loaded, otherwise starts loading it in the background and returns null. */
    @Nullable
    public MapRegionData getData() {
        MapRegionData d = data;
        if (d == null) {
            if (!loadingData) {
                loadingData = true;
                ClaimsClientImpl.runOnMapThread(this::getDataBlocking);
            }
            return null;
        }
        lastDataAccess = System.currentTimeMillis();
        return d;
    }

    public NativeImage getRenderedMapImage() {
        NativeImage img;
        synchronized (lock()) {
            closeImageAfterRender = false;
            if (image == null) {
                image = new NativeImage(NativeImage.Format.RGBA, 512, 512, true);
                image.fillRect(0, 0, 512, 512, 0);
                imageNeedsRender = true;
            }
            img = image;
            if (imageNeedsRender && !renderingImage) {
                imageNeedsRender = false;
                renderingImage = true;
                imageReady = false;
                ClaimsClientImpl.runOnMapThread(new RenderMapImageTask(this));
            }
        }
        return img;
    }

    /** GL texture of the rendered image (render thread only); uploads lazily after re-renders. */
    public int getRenderedMapImageTextureId() {
        if (textureId == -1) {
            textureId = ClaimsClientImpl.generateTextureId(512, 512);
        }
        getRenderedMapImage();
        if (textureNeedsUpload && !renderingImage) {
            textureNeedsUpload = false;
            int id = textureId;
            Minecraft.getInstance().tell(() -> {
                if (textureId != id) {
                    return;
                }
                synchronized (lock()) {
                    if (image != null) {
                        RenderSystem.bindTexture(id);
                        image.upload(0, 0, 0, false);
                        imageReady = true;
                    }
                }
                ClaimsClientImpl.INSTANCE.scheduleMinimapUpdate();
            });
        }
        return textureId;
    }

    /** Called by the render task on the map thread when the image has been filled. */
    void setImagePixel(int x, int z, int abgr) {
        NativeImage img = image;
        if (img != null) {
            img.setPixelRGBA(x, z, abgr);
        }
    }

    void afterImageRenderTask() {
        synchronized (lock()) {
            renderingImage = false;
            textureNeedsUpload = true;
            if (closeImageAfterRender) {
                closeImageAfterRender = false;
                if (image != null) {
                    image.close();
                    image = null;
                }
                imageNeedsRender = true;
            }
        }
        ClaimsClientImpl.INSTANCE.scheduleMinimapUpdate();
    }

    /** Marks the image for re-render, and the data for saving if {@code save}. */
    public void update(boolean save) {
        if (save) {
            shouldSave = true;
            dimension.markDirty();
        }
        imageNeedsRender = true;
        textureNeedsUpload = true;
        ClaimsClientImpl.INSTANCE.scheduleMinimapUpdate();
    }

    public void markDirty() {
        shouldSave = true;
    }

    public void saveIfChanged() {
        if (shouldSave) {
            shouldSave = false;
            ClientTaskQueue.queue(this);
        }
    }

    @Override
    public void runMapTask() {
        MapRegionData d = data;
        if (d != null) {
            d.write();
        }
    }

    public void release(boolean releaseChunks) {
        MapRegionData d = data;
        if (shouldSave && d != null) {
            shouldSave = false;
            d.write();
        }
        synchronized (lock()) {
            if (releaseChunks) {
                chunks.clear();
            }
            data = null;
            loadingData = false;
            lastDataAccess = 0L;
        }
        releaseMapImage();
    }

    public void releaseIfStale(long now, long maxAge) {
        if (data == null || now - lastDataAccess <= maxAge) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player != null && pos.equals(XZ.regionFromChunk(player.chunkPosition()))) {
            return;
        }
        for (ChunkPos cp : ClaimsClientImpl.INSTANCE.getPendingRerender()) {
            if (XZ.regionFromChunk(cp).equals(pos)) {
                return;
            }
        }
        ClaimsModule.LOGGER.debug("Releasing idle map region {} of {}", this, dimension);
        release(false);
    }

    public void releaseMapImage() {
        synchronized (lock()) {
            if (image != null) {
                if (renderingImage) {
                    closeImageAfterRender = true;
                } else {
                    image.close();
                    image = null;
                }
            }
            imageNeedsRender = true;
            textureNeedsUpload = true;
        }
        int id = textureId;
        if (id != -1) {
            textureId = -1;
            RenderSystem.recordRenderCall(() -> GlStateManager._deleteTexture(id));
        }
        imageReady = false;
    }

    public MapRegion offset(int dx, int dz) {
        return dimension.getRegion(pos.offset(dx, dz));
    }

    public RegionSyncKey getSyncKey() {
        return new RegionSyncKey(dimension.dimension, pos.x(), pos.z(), ThreadLocalRandom.current().nextInt());
    }

    public double distToPlayer() {
        Player p = Minecraft.getInstance().player;
        if (p == null) {
            return 0D;
        }
        double dx = pos.x() * 512D + 256D - p.getX();
        double dz = pos.z() * 512D + 256D - p.getZ();
        return dx * dx + dz * dz;
    }

    // ---------------------------------------------------------------- chunks

    @Nullable
    public MapChunk getMapChunk(XZ local) {
        synchronized (lock()) {
            return chunks.get(local);
        }
    }

    /** Chunk entry for a chunk position, absolute or region-local; created (and marked for save) if missing. */
    public MapChunk getChunkForAbsoluteChunkPos(XZ p) {
        XZ local = XZ.of(p.x() & 31, p.z() & 31);
        synchronized (lock()) {
            MapChunk c = chunks.get(local);
            if (c == null) {
                c = new MapChunk(this, local);
                chunks.put(local, c);
                update(true);
            }
            return c;
        }
    }

    /** Chunk entry used while reading the region file (does not mark anything dirty). */
    MapChunk loadChunkEntry(XZ local) {
        synchronized (lock()) {
            return chunks.computeIfAbsent(local, l -> new MapChunk(this, l));
        }
    }

    public Collection<MapChunk> getModifiedChunks() {
        synchronized (lock()) {
            return List.copyOf(chunks.values().stream().filter(c -> c.getModified() > 0L).toList());
        }
    }

    @Override
    public String toString() {
        return pos.toRegionString();
    }
}
