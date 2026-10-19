package dev.penguteams.claims.client;

import dev.penguteams.claims.client.gui.GuiClaimMode;
import dev.penguteams.claims.client.map.BiomeBlendMode;
import dev.penguteams.claims.client.map.MapMode;
import dev.penguteams.claims.client.minimap.EntityTypeBoolMapValue;
import dev.penguteams.claims.client.minimap.MinimapComponentConfig;
import dev.penguteams.claims.client.minimap.components.BiomeComponent;
import dev.penguteams.claims.client.minimap.components.DebugComponent;
import dev.penguteams.claims.client.minimap.components.FPSComponent;
import dev.penguteams.claims.client.minimap.components.GameTimeComponent;
import dev.penguteams.claims.client.minimap.components.PlayerPosInfoComponent;
import dev.penguteams.claims.client.minimap.components.RealTimeComponent;
import dev.penguteams.claims.client.minimap.components.ZoneInfoComponent;
import dev.penguteams.core.config.manager.ConfigManager;
import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.DoubleValue;
import dev.penguteams.core.snbt.config.EnumValue;
import dev.penguteams.core.snbt.config.IntValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.snbt.config.StringListValue;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * {@code config/penguteams-map-client.snbt} (or the {@code local/} override). Translation keys are {@code penguteams.claims.config.client.<group>.<key>}.
 */
public final class ClaimsClientConfig {
    public static final String KEY = "penguteams-map-client";
    public static final String GROUP_PREFIX = "penguteams.claims.config.client";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY).comment(
            "Client options of the Pengu's Teams map and minimap.",
            "A modpack can ship its defaults as <instance>/config/" + KEY + ".snbt (replaced when the pack updates).",
            "Copy it to <instance>/local/" + KEY + ".snbt to keep personal settings across pack updates.");

    // ---------------------------------------------------------------- appearance
    public static final SNBTConfig APPEARANCE = CONFIG.addGroup("appearance", 0);
    public static final DoubleValue NOISE = APPEARANCE.addDouble("noise", 0.05D, 0D, 0.5D)
            .comment("Random brightness variation per pixel, so flat areas look less uniform");
    public static final DoubleValue SHADOWS = APPEARANCE.addDouble("shadows", 0.1D, 0D, 0.3D)
            .comment("Strength of the height shading between neighbouring pixels");
    public static final BooleanValue CHUNK_GRID = APPEARANCE.addBoolean("chunk_grid", false)
            .comment("Outline chunk borders on the large map");
    public static final BooleanValue REDUCED_COLOR_PALETTE = APPEARANCE.addBoolean("reduced_color_palette", false)
            .comment("Snap map colours to a small fixed palette");
    public static final DoubleValue SATURATION = APPEARANCE.addDouble("saturation", 1D, 0D, 1D)
            .comment("Colour saturation of the map (0 = greyscale)");
    public static final BooleanValue CLAIMED_CHUNKS_ON_MAP = APPEARANCE.addBoolean("claimed_chunks_on_map", true)
            .comment("Tint chunks claimed by other teams");
    public static final BooleanValue OWN_CLAIMED_CHUNKS_ON_MAP = APPEARANCE.addBoolean("own_claimed_chunks_on_map", true)
            .comment("Tint chunks claimed by your own team");
    public static final BooleanValue ONLY_SURFACE_ENTITIES = APPEARANCE.addBoolean("only_surface_entities", true)
            .comment("Hide entities that are well below the mapped surface (caves)");
    public static final EnumValue<MapMode> MAP_MODE = APPEARANCE.addEnum("map_mode", MapMode.NAME_MAP)
            .comment("Map colouring style");
    public static final IntValue WATER_HEIGHT_FACTOR = APPEARANCE.addInt("water_height_factor", 8, 0, 128)
            .comment("Height steps used for shading under water; 0 draws all water flat");
    public static final EnumValue<BiomeBlendMode> BIOME_BLEND = APPEARANCE.addEnum("biome_blend", BiomeBlendMode.NAME_MAP)
            .comment("Radius over which grass, foliage and water tints are averaged");
    public static final IntValue WATER_VISIBILITY = APPEARANCE.addInt("water_visibility", 220, 0, 255).<IntValue>excluded()
            .comment("Advanced: opacity of the water tint");
    public static final IntValue GRASS_DARKNESS = APPEARANCE.addInt("grass_darkness", 50, 0, 255).<IntValue>excluded()
            .comment("Advanced: how much grass colours are darkened");
    public static final IntValue FOLIAGE_DARKNESS = APPEARANCE.addInt("foliage_darkness", 50, 0, 255).<IntValue>excluded()
            .comment("Advanced: how much leaf colours are darkened");
    public static final EnumValue<GuiClaimMode> CLAIM_MODE = APPEARANCE.addEnum("claim_mode", GuiClaimMode.NAME_MAP)
            .comment("Selection shape when dragging in the claim screen");

    // ---------------------------------------------------------------- waypoints
    public static final SNBTConfig WAYPOINTS = CONFIG.addGroup("waypoints", 1);
    public static final BooleanValue IN_WORLD_WAYPOINTS = WAYPOINTS.addBoolean("in_world_waypoints", true)
            .comment("Draw waypoint beacons and markers in the world");
    public static final BooleanValue DEATH_WAYPOINTS = WAYPOINTS.addBoolean("death_waypoints", true)
            .comment("Create a waypoint where you die");
    public static final IntValue DEATH_WAYPOINT_AUTOREMOVE_DISTANCE = WAYPOINTS.addInt("death_waypoint_autoremove_distance", 0, 0, Integer.MAX_VALUE)
            .comment("Remove the nearest death waypoint once you get this close to it (0 = never)");
    public static final DoubleValue WAYPOINT_BEACON_FADE_DISTANCE = WAYPOINTS.addDouble("waypoint_fade_distance", 12D, 1D, 200D)
            .comment("Beacons start fading out when you are closer than this");
    public static final DoubleValue WAYPOINT_DOT_FADE_DISTANCE = WAYPOINTS.addDouble("waypoint_dot_fade_distance", 1D, 1D, 200D)
            .comment("In-world markers start fading out when you are closer than this");
    public static final DoubleValue WAYPOINT_MAX_DISTANCE = WAYPOINTS.addDouble("waypoint_max_distance", 5000D, 1D, Integer.MAX_VALUE)
            .comment("Waypoints further away than this are not drawn in the world");
    public static final DoubleValue WAYPOINT_FOCUS_DISTANCE = WAYPOINTS.addDouble("waypoint_focus_distance", 1D, 1D, 10D)
            .comment("How close to a marker the crosshair must be to show its label");
    public static final DoubleValue WAYPOINT_FOCUS_SCALE = WAYPOINTS.addDouble("waypoint_focus_scale", 2D, 1D, 10D)
            .comment("Size multiplier of the marker under the crosshair");

    // ---------------------------------------------------------------- minimap
    public static final SNBTConfig MINIMAP = CONFIG.addGroup("minimap", 2);
    public static final BooleanValue MINIMAP_ENABLED = MINIMAP.addBoolean("enabled", !hasOtherMinimapMod())
            .comment("Show the minimap (off by default when another minimap mod is installed)");
    public static final EnumValue<MinimapPosition> MINIMAP_POSITION = MINIMAP.addEnum("position", MinimapPosition.NAME_MAP)
            .comment("Screen corner or edge of the minimap");
    public static final DoubleValue MINIMAP_SCALE = MINIMAP.addDouble("scale", 1D, 0.25D, 4D)
            .comment("Minimap size multiplier");
    public static final DoubleValue MINIMAP_FONT_SCALE = MINIMAP.addDouble("font_scale", 0.5D, 0.1D, 5.0D)
            .comment("Text size of the lines under the minimap (multiples of 0.5 are sharpest)");
    public static final DoubleValue MINIMAP_ZOOM = MINIMAP.addDouble("zoom", 1D, 1D, 4D)
            .comment("Minimap zoom");
    public static final BooleanValue MINIMAP_LOCKED_NORTH = MINIMAP.addBoolean("locked_north", true)
            .comment("Keep north up instead of rotating with the player");
    public static final BooleanValue SHOW_PLAYER_WHEN_UNLOCKED = MINIMAP.addBoolean("show_player_when_unlocked", true)
            .comment("Draw the player marker even when the minimap rotates");
    public static final BooleanValue MINIMAP_WAYPOINTS = MINIMAP.addBoolean("waypoints", true)
            .comment("Show waypoints on the maps");
    public static final BooleanValue MINIMAP_PLAYER_HEADS = MINIMAP.addBoolean("player_heads", true)
            .comment("Show other players on the maps");
    public static final BooleanValue MINIMAP_ENTITIES = MINIMAP.addBoolean("entities", true)
            .comment("Show mobs and animals on the maps");
    public static final BooleanValue MINIMAP_LARGE_ENTITIES = MINIMAP.addBoolean("large_entities", false)
            .comment("Draw entity icons on the minimap at full size");
    public static final EnumValue<MinimapBlurMode> MINIMAP_BLUR_MODE = MINIMAP.addEnum("blur_mode", MinimapBlurMode.NAME_MAP)
            .comment("Smooth the minimap texture");
    public static final BooleanValue MINIMAP_COMPASS = MINIMAP.addBoolean("compass", true)
            .comment("Show N/E/S/W letters around the minimap");
    public static final BooleanValue MINIMAP_RETICLE = MINIMAP.addBoolean("reticle", true)
            .comment("Draw faint crosshair lines over the minimap");
    public static final IntValue MINIMAP_VISIBILITY = MINIMAP.addInt("visibility", 255, 0, 255)
            .comment("Minimap opacity (0 hides it)");
    public static final IntValue MINIMAP_OFFSET_X = MINIMAP.addInt("position_offset_x", 0)
            .comment("Horizontal shift away from the anchored screen edge, in GUI pixels");
    public static final IntValue MINIMAP_OFFSET_Y = MINIMAP.addInt("position_offset_y", 0)
            .comment("Vertical shift away from the anchored screen edge, in GUI pixels");
    public static final EnumValue<MinimapPosition.OffsetCondition> MINIMAP_POSITION_OFFSET_CONDITION = MINIMAP.addEnum("position_offset_condition", MinimapPosition.OffsetCondition.NAME_MAP)
            .comment("Only apply the offset while the minimap is at this position ('none' = always apply it)");
    public static final BooleanValue SQUARE_MINIMAP = MINIMAP.addBoolean("square", false)
            .comment("Square minimap instead of a round one");
    public static final BooleanValue MINIMAP_PROPORTIONAL = MINIMAP.addBoolean("proportional", true)
            .comment("Size the minimap relative to the screen width (then multiplied by 'scale')");
    public static final StringListValue MINIMAP_INFO_ORDER = MINIMAP.addStringList("info_order", ids(PlayerPosInfoComponent.ID, BiomeComponent.ID,
                    ZoneInfoComponent.ID, FPSComponent.ID, GameTimeComponent.ID, RealTimeComponent.ID, DebugComponent.ID)).<StringListValue>excluded()
            .comment("Order of the info lines under the minimap");
    public static final StringListValue MINIMAP_INFO_HIDDEN = MINIMAP.addStringList("info_hidden", ids(FPSComponent.ID, GameTimeComponent.ID,
                    RealTimeComponent.ID, DebugComponent.ID)).<StringListValue>excluded()
            .comment("Info lines that are switched off");
    public static final MinimapComponentConfig MINIMAP_SETTINGS = MINIMAP.add(new MinimapComponentConfig(MINIMAP, "info_settings", Map.of()))
            .comment("Per-line options of the minimap info lines");
    public static final EntityTypeBoolMapValue ENTITY_ICON = MINIMAP.add(new EntityTypeBoolMapValue(MINIMAP, "entity_icon", Map.of()))
            .comment("Which entity types are shown on the maps");
    public static final EnumValue<PointerIconMode> POINTER_ICON_MODE = MINIMAP.addEnum("pointer_icon_mode", PointerIconMode.NAME_MAP)
            .comment("How you are marked on the large map");
    public static final EnumValue<PointerIconMode> POINTER_ICON_MODE_MINIMAP = MINIMAP.addEnum("pointer_icon_mode_minimap", PointerIconMode.NAME_MAP)
            .comment("How you are marked on the minimap");
    public static final BooleanValue TEXT_ABOVE_MINIMAP = MINIMAP.addBoolean("text_above_minimap", false)
            .comment("Draw the info lines above the minimap instead of below");

    // ---------------------------------------------------------------- advanced
    public static final SNBTConfig ADVANCED = CONFIG.addGroup("advanced", 3);
    public static final BooleanValue DEBUG_INFO = ADVANCED.addBoolean("debug_info", false)
            .comment("Show map debugging information");
    public static final IntValue TASK_QUEUE_TICKS = ADVANCED.addInt("task_queue_ticks", 4, 1, 300).<IntValue>excluded()
            .comment("Advanced: ticks between runs of the map task queue");
    public static final IntValue RERENDER_QUEUE_TICKS = ADVANCED.addInt("rerender_queue_ticks", 60, 1, 600).<IntValue>excluded()
            .comment("Advanced: ticks between re-scans of changed blocks");
    public static final IntValue TASK_QUEUE_MAX = ADVANCED.addInt("task_queue_max", 100, 1, 10000).<IntValue>excluded()
            .comment("Advanced: tasks taken from the queue per run");
    public static final IntValue MINIMAP_ICON_UPDATE_TIMER = ADVANCED.addInt("minimap_icon_update_timer", 500, 0, 10000).<IntValue>excluded()
            .comment("Advanced: milliseconds between minimap icon list rebuilds");

    public static final SNBTConfig MEMORY = ADVANCED.addGroup("memory", 4);
    public static final IntValue REGION_RELEASE_TIME = MEMORY.addInt("region_release_time", 300, 0, Integer.MAX_VALUE)
            .comment("Seconds after which unused map region data is unloaded from memory (0 = keep everything)");
    public static final IntValue AUTORELEASE_ON_MAP_CLOSE = MEMORY.addInt("autorelease_on_map_close", 32, 0, Integer.MAX_VALUE)
            .comment("After closing the large map, unload least recently used regions until this many remain (0 = off)");
    public static final BooleanValue MAX_ZOOM_CONSTRAINT = MEMORY.addBoolean("max_zoom_constraint", true)
            .comment("Limit how far the large map zooms out based on explored regions and free memory");

    private ClaimsClientConfig() {
    }

    private static List<String> ids(ResourceLocation... ids) {
        return Stream.of(ids).map(ResourceLocation::toString).toList();
    }

    public static boolean hasOtherMinimapMod() {
        ModList mods = ModList.get();
        if (mods == null) {
            return false;
        }
        return Stream.of("journeymap", "voxelmap", "antiqueatlas", "xaerominimap").anyMatch(mods::isLoaded);
    }

    public static void register() {
        ConfigManager.getInstance().registerClientConfig(CONFIG, GROUP_PREFIX, edited -> onEdited());
    }

    public static void save() {
        try {
            ConfigManager.getInstance().save(KEY);
        } catch (IllegalArgumentException ignored) {
            // not loaded yet
        }
    }

    private static void onEdited() {
        ClaimsClientImpl.onClientConfigEdited();
    }
}
