package dev.penguteams.claims.client.map;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.ClaimsClientImpl;
import dev.penguteams.claims.client.ClientTaskQueue;
import dev.penguteams.claims.client.map.color.BlockColor;
import dev.penguteams.claims.client.map.color.BlockColors;
import dev.penguteams.claims.client.map.color.ColorMapLoader;
import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.core.math.ChunkDimPos;
import dev.penguteams.teams.api.Team;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Client map cache of one server: {@code local/penguteams/data/<serverId>/} with {@code dimensions.txt},
 * {@code block_map.txt} (24-bit block palette), {@code biome_map.txt} (11-bit biome palette) and one folder per
 * dimension.
 */
public final class MapManager implements MapTask {
    /** Rough memory cost of one loaded region (height + data shorts, three int colour layers). */
    public static final long MEMORY_PER_REGION = 4L * 1024L * 1024L;
    private static final ResourceLocation AIR = BuiltInRegistries.BLOCK.getKey(Blocks.AIR);

    @Nullable
    private static volatile MapManager instance;

    public final Object lock = new Object();
    private volatile boolean invalid;
    private final UUID serverId;
    private final Path directory;
    private final Map<ResourceKey<Level>, MapDimension> dimensions = new LinkedHashMap<>();
    private volatile boolean needsSave;
    @Nullable
    private MapDimension pendingRegionPurge;

    private final Int2ObjectMap<ResourceLocation> blockByIndex = new Int2ObjectOpenHashMap<>();
    private final Object2IntMap<ResourceLocation> indexByBlock = new Object2IntOpenHashMap<>();
    private final Int2ObjectMap<ResourceKey<Biome>> biomeByIndex = new Int2ObjectOpenHashMap<>();
    private final Map<ResourceKey<Biome>, Integer> indexByBiome = new HashMap<>();
    private final Map<Biome, Integer> biomeObjectCache = new IdentityHashMap<>();
    private final Int2ObjectMap<BlockColor> colorCache = new Int2ObjectOpenHashMap<>();
    private final PendingUpdateEvents pendingUpdateEvents = new PendingUpdateEvents();

    private MapManager(UUID serverId, Path directory) {
        this.serverId = serverId;
        this.directory = directory;
        indexByBlock.defaultReturnValue(0);
        loadIndexFiles();
    }

    public static Optional<MapManager> getInstance() {
        return Optional.ofNullable(instance);
    }

    public static Path baseDirectory() {
        return FMLPaths.GAMEDIR.get().resolve("local/penguteams/data");
    }

    public static void startUp(UUID serverId) {
        shutdown();
        Path dir = baseDirectory().resolve(serverId.toString());
        try {
            Files.createDirectories(dir);
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Could not create map folder {}", dir, ex);
        }
        instance = new MapManager(serverId, dir);
        ClaimsModule.LOGGER.info("Using map data from {}", dir);
    }

    public static void shutdown() {
        MapManager m = instance;
        if (m != null) {
            m.saveAllRegions();
            ClientTaskQueue.flushTasks();
            m.release();
            MapDimension.clearCurrentDimension();
            instance = null;
        }
    }

    private void loadIndexFiles() {
        try {
            Path dimFile = directory.resolve("dimensions.txt");
            if (Files.exists(dimFile)) {
                for (String line : Files.readAllLines(dimFile)) {
                    ResourceLocation id = ResourceLocation.tryParse(line.trim());
                    if (id != null && !line.isBlank()) {
                        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
                        dimensions.put(key, new MapDimension(this, key, directory));
                    }
                }
            } else {
                needsSave = true;
            }
            Path blockFile = directory.resolve("block_map.txt");
            if (Files.exists(blockFile)) {
                for (String line : Files.readAllLines(blockFile)) {
                    String[] parts = line.trim().split(" ", 2);
                    if (parts.length == 2) {
                        ResourceLocation id = ResourceLocation.tryParse(parts[1]);
                        if (id != null) {
                            int idx = Integer.decode(parts[0]);
                            blockByIndex.put(idx, id);
                            indexByBlock.put(id, idx);
                        }
                    }
                }
            } else {
                needsSave = true;
            }
            Path biomeFile = directory.resolve("biome_map.txt");
            if (Files.exists(biomeFile)) {
                for (String line : Files.readAllLines(biomeFile)) {
                    String[] parts = line.trim().split(" ", 2);
                    if (parts.length == 2) {
                        ResourceLocation id = ResourceLocation.tryParse(parts[1]);
                        if (id != null) {
                            int idx = Integer.decode(parts[0]);
                            ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, id);
                            biomeByIndex.put(idx, key);
                            indexByBiome.put(key, idx);
                        }
                    }
                }
            } else {
                needsSave = true;
            }
        } catch (Exception ex) {
            ClaimsModule.LOGGER.error("Could not read map index files in {}", directory, ex);
        }
    }

    public boolean isInvalid() {
        return invalid;
    }

    public Map<ResourceKey<Level>, MapDimension> getDimensions() {
        synchronized (lock) {
            return new LinkedHashMap<>(dimensions);
        }
    }

    public MapDimension getDimension(ResourceKey<Level> key) {
        synchronized (lock) {
            return dimensions.computeIfAbsent(key, k -> {
                needsSave = true;
                return new MapDimension(this, k, directory);
            });
        }
    }

    public void saveAllRegions() {
        for (MapDimension dim : getDimensions().values()) {
            dim.getLoadedRegions().forEach(MapRegion::saveIfChanged);
            dim.saveIfChanged();
        }
        if (needsSave) {
            needsSave = false;
            ClientTaskQueue.queue(this);
        }
    }

    public void release() {
        for (MapDimension dim : getDimensions().values()) {
            dim.release();
        }
        synchronized (colorCache) {
            colorCache.clear();
        }
        invalid = true;
    }

    /** Re-renders every loaded region (e.g. after a config or claim display change). */
    public void updateAllRegions(boolean save) {
        for (MapDimension dim : getDimensions().values()) {
            for (MapRegion region : dim.getLoadedRegions()) {
                region.update(save);
            }
        }
        ClaimsClientImpl.INSTANCE.scheduleMinimapUpdate();
    }

    /** Writes the index files (on the map thread). */
    @Override
    public void runMapTask() {
        List<String> dims;
        List<String> blocks;
        List<String> biomes;
        synchronized (lock) {
            dims = dimensions.keySet().stream().map(k -> k.location().toString()).toList();
            blocks = blockByIndex.int2ObjectEntrySet().stream()
                    .sorted((x, y) -> x.getValue().toString().compareTo(y.getValue().toString()))
                    .map(e -> String.format("#%06X %s", e.getIntKey(), e.getValue())).toList();
            biomes = biomeByIndex.int2ObjectEntrySet().stream()
                    .sorted((x, y) -> x.getValue().location().toString().compareTo(y.getValue().location().toString()))
                    .map(e -> String.format("#%03X %s", e.getIntKey(), e.getValue().location())).toList();
        }
        ClaimsClientImpl.runOnMapThread(() -> {
            try {
                Files.createDirectories(directory);
                Files.write(directory.resolve("dimensions.txt"), dims);
                Files.write(directory.resolve("block_map.txt"), blocks);
                Files.write(directory.resolve("biome_map.txt"), biomes);
            } catch (Exception ex) {
                ClaimsModule.LOGGER.error("Could not write map index files", ex);
            }
        });
    }

    // ---------------------------------------------------------------- palettes

    /** Stable 24-bit index of a block id (0 is never used). */
    public int getBlockColorIndex(ResourceLocation id) {
        synchronized (lock) {
            int idx = indexByBlock.getInt(id);
            if (idx != 0) {
                return idx;
            }
            idx = mix(id.hashCode()) & 0xFFFFFF;
            int step = (mix(id.getPath().hashCode() * 31 + 7) | 1) & 0xFFFFFF;
            while (idx == 0 || blockByIndex.containsKey(idx)) {
                idx = (idx + step) & 0xFFFFFF;
            }
            blockByIndex.put(idx, id);
            indexByBlock.put(id, idx);
            needsSave = true;
            return idx;
        }
    }

    /** Stable 11-bit index of a biome (0 = unknown). */
    public int getBiomeColorIndex(Registry<Biome> registry, Biome biome) {
        synchronized (lock) {
            Integer cached = biomeObjectCache.get(biome);
            if (cached != null) {
                return cached;
            }
            ResourceKey<Biome> key = registry.getResourceKey(biome).orElse(null);
            int idx;
            if (key == null) {
                idx = 0;
            } else if (indexByBiome.containsKey(key)) {
                idx = indexByBiome.get(key);
            } else {
                idx = mix(key.location().hashCode()) & 0x7FF;
                while (idx == 0 || biomeByIndex.containsKey(idx)) {
                    idx = (idx + 0x2B5) & 0x7FF;
                }
                biomeByIndex.put(idx, key);
                indexByBiome.put(key, idx);
                needsSave = true;
            }
            biomeObjectCache.put(biome, idx);
            return idx;
        }
    }

    /** Index of a biome by key (used when importing shared map data). */
    public int getBiomeColorIndex(ResourceKey<Biome> key) {
        synchronized (lock) {
            Integer idx = indexByBiome.get(key);
            if (idx != null) {
                return idx;
            }
            int i = mix(key.location().hashCode()) & 0x7FF;
            while (i == 0 || biomeByIndex.containsKey(i)) {
                i = (i + 0x2B5) & 0x7FF;
            }
            biomeByIndex.put(i, key);
            indexByBiome.put(key, i);
            needsSave = true;
            return i;
        }
    }

    private static int mix(int h) {
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return h;
    }

    public ResourceLocation getBlockId(int index) {
        synchronized (lock) {
            ResourceLocation id = blockByIndex.get(index & 0xFFFFFF);
            return id == null ? AIR : id;
        }
    }

    public Block getBlock(int index) {
        ResourceLocation id = getBlockId(index);
        return BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR);
    }

    public BlockColor getBlockColor(int index) {
        int i = index & 0xFFFFFF;
        synchronized (colorCache) {
            BlockColor c = colorCache.get(i);
            if (c == null) {
                try {
                    c = ColorMapLoader.getBlockColor(getBlockId(i));
                } catch (Exception ex) {
                    ClaimsModule.LOGGER.error("Could not resolve map colour of block index {}", i, ex);
                    c = BlockColors.ERROR;
                }
                colorCache.put(i, c);
            }
            return c;
        }
    }

    /** Forget resolved block colours (resource reload). */
    public void clearColorCache() {
        synchronized (colorCache) {
            colorCache.clear();
        }
    }

    public ResourceKey<Biome> getBiomeKey(int index) {
        synchronized (lock) {
            ResourceKey<Biome> key = biomeByIndex.get(index & 0x7FF);
            return key == null ? Biomes.PLAINS : key;
        }
    }

    // ---------------------------------------------------------------- memory management

    public void releaseStaleRegionData(long maxAgeMillis) {
        long now = System.currentTimeMillis();
        getDimensions().values().forEach(d -> d.releaseStaleRegionData(now, maxAgeMillis));
    }

    public long estimateMemoryUsage() {
        long total = 0L;
        for (MapDimension d : getDimensions().values()) {
            total += d.getLoadedRegions().stream().filter(MapRegion::isDataLoaded).count() * MEMORY_PER_REGION;
        }
        return total;
    }

    public void scheduleRegionPurge(MapDimension dimension) {
        pendingRegionPurge = dimension;
    }

    /** After the large map closes: keep only the most recently used regions' data in memory. */
    public void checkForRegionPurge() {
        MapDimension dim = pendingRegionPurge;
        if (dim == null) {
            return;
        }
        pendingRegionPurge = null;
        int keep = Math.max(4, ClaimsClientConfig.AUTORELEASE_ON_MAP_CLOSE.get());
        List<MapRegion> loaded = new ArrayList<>(dim.getLoadedRegions().stream().filter(MapRegion::isDataLoaded).toList());
        if (loaded.size() > keep) {
            loaded.sort(Comparator.comparingLong(MapRegion::getLastDataAccess));
            loaded.subList(0, loaded.size() - keep).forEach(r -> r.release(false));
        }
    }

    // ---------------------------------------------------------------- claim update events

    public void addPendingUpdateEvent(@Nullable Team team, ChunkDimPos pos, ChunkSyncInfo.DateInfo dates) {
        synchronized (pendingUpdateEvents) {
            pendingUpdateEvents.add(team, pos, dates);
        }
    }

    public void firePendingUpdateEvents() {
        synchronized (pendingUpdateEvents) {
            pendingUpdateEvents.fire();
        }
    }
}
