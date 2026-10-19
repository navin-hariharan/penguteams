package dev.penguteams.claims.client.map.color;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.client.map.MapManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.StructureVoidBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the map colour of each block. Explicit entries come from {@code assets/<ns>/penguteams_block_colors.json}
 * in any resource pack (keys are block paths in that namespace, or {@code #tag} for block tags; values are colour
 * types, see {@link BlockColors}). Everything else is derived from the block itself: a few block classes are
 * ignored or biome-tinted, the rest use the average colour of the block's top texture (see {@link DerivedBlockColors}).
 */
public final class ColorMapLoader extends SimplePreparableReloadListener<Map<String, String>> {
    public static final String FILE_NAME = "penguteams_block_colors.json";

    private static volatile Map<ResourceLocation, BlockColor> explicit = Map.of();
    private static volatile List<Map.Entry<TagKey<Block>, BlockColor>> tags = List.of();
    private static final Map<ResourceLocation, BlockColor> RESOLVED = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Boolean> IGNORED = new ConcurrentHashMap<>();

    @Override
    protected Map<String, String> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String ns : manager.getNamespaces()) {
            List<Resource> stack;
            try {
                stack = manager.getResourceStack(ResourceLocation.fromNamespaceAndPath(ns, FILE_NAME));
            } catch (Exception ex) {
                continue;
            }
            for (Resource res : stack) {
                try (Reader reader = new InputStreamReader(res.open(), StandardCharsets.UTF_8)) {
                    JsonElement json = JsonParser.parseReader(reader);
                    if (!json.isJsonObject()) {
                        continue;
                    }
                    JsonObject obj = json.getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                        if (!e.getValue().isJsonPrimitive()) {
                            continue;
                        }
                        String key = e.getKey();
                        boolean tag = key.startsWith("#");
                        String body = tag ? key.substring(1) : key;
                        String full = body.contains(":") ? body : ns + ":" + body;
                        out.put(tag ? "#" + full : full, e.getValue().getAsString());
                    }
                } catch (Exception ex) {
                    ClaimsModule.LOGGER.warn("Could not read {} from {}: {}", FILE_NAME, res.sourcePackId(), ex.toString());
                }
            }
        }
        return out;
    }

    @Override
    protected void apply(Map<String, String> data, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, BlockColor> ids = new ConcurrentHashMap<>();
        List<Map.Entry<TagKey<Block>, BlockColor>> tagList = new ArrayList<>();
        data.forEach((key, value) -> {
            BlockColor col = BlockColors.getFromType(value);
            if (col == null) {
                ClaimsModule.LOGGER.warn("Unknown block colour '{}' for {}", value, key);
                return;
            }
            boolean tag = key.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? key.substring(1) : key);
            if (id == null) {
                return;
            }
            if (tag) {
                tagList.add(Map.entry(TagKey.create(Registries.BLOCK, id), col));
            } else {
                ids.put(id, col);
            }
        });
        explicit = ids;
        tags = List.copyOf(tagList);
        clearCaches();
    }

    /** Forgets derived colours (resource reload, or tags changed after joining a server). */
    public static void clearCaches() {
        RESOLVED.clear();
        IGNORED.clear();
        MapManager.getInstance().ifPresent(MapManager::clearColorCache);
    }

    private static BlockColor configured(ResourceLocation id, Block block) {
        BlockColor c = explicit.get(id);
        if (c != null) {
            return c;
        }
        for (Map.Entry<TagKey<Block>, BlockColor> e : tags) {
            if (block.builtInRegistryHolder().is(e.getKey())) {
                return e.getValue();
            }
        }
        if (isIgnoredClass(block)) {
            return BlockColors.IGNORED;
        }
        if (block instanceof GrassBlock) {
            return BlockColors.GRASS;
        }
        return null;
    }

    private static boolean isIgnoredClass(Block block) {
        return block instanceof AirBlock
                || block instanceof BushBlock
                || block instanceof BaseFireBlock
                || block instanceof ButtonBlock
                || block instanceof TorchBlock && !(block instanceof RedstoneTorchBlock)
                || block instanceof IronBarsBlock // also glass panes
                || block instanceof DiodeBlock // repeater, comparator
                || block instanceof EndRodBlock
                || block instanceof ChainBlock
                || block instanceof LadderBlock
                || block instanceof LeverBlock
                || block instanceof TripWireBlock
                || block instanceof TripWireHookBlock
                || block instanceof StructureVoidBlock
                || block instanceof LightBlock
                || block instanceof BarrierBlock;
    }

    /** Whether the height scan should look through this block. Cheap: never touches textures. */
    public static boolean isIgnored(ResourceLocation id) {
        return IGNORED.computeIfAbsent(id, k -> {
            Block block = BuiltInRegistries.BLOCK.getOptional(k).orElse(null);
            if (block == null) {
                return true;
            }
            BlockColor c = configured(k, block);
            return c != null && c.isIgnored();
        });
    }

    public static BlockColor getBlockColor(ResourceLocation id) {
        BlockColor cached = RESOLVED.get(id);
        if (cached != null) {
            return cached;
        }
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        BlockColor c;
        if (block == null) {
            c = BlockColors.IGNORED;
        } else {
            c = configured(id, block);
            if (c == null) {
                c = DerivedBlockColors.derive(block);
            }
        }
        RESOLVED.put(id, c);
        return c;
    }
}
