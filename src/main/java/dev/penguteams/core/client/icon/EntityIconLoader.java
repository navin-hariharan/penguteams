package dev.penguteams.core.client.icon;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.penguteams.PenguTeams;
import dev.penguteams.core.util.ModUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.SpawnEggItem;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Entity face icons (used by map/minimap entity markers and the entity-face picker).
 * <p>
 * For each entity type the loader looks, in resource packs, for
 * {@code <ns>:textures/faces/<entity namespace>/<entity path>.json} (an {@link EntityIconSettings}
 * definition) or {@code ...png} (a plain face image), where {@code <ns>} is {@code penguteams}. Types without a definition, other than
 * {@link MobCategory#MISC}, get default settings and a face <b>generated at runtime</b> from their
 * spawn-egg colours ({@link GeneratedFaceIcon}); types without a spawn egg fall back to a neutral
 * silhouette ({@link #NORMAL}, or {@link #HOSTILE} for enemies). No per-entity artwork is bundled.
 */
public class EntityIconLoader extends SimplePreparableReloadListener<Map<EntityType<?>, EntityIconLoader.EntityIconSettings>> {
    public static final Icon NORMAL = Icon.getIcon(PenguTeams.MOD_ID + ":textures/core/faces/normal.png");
    public static final Icon HOSTILE = Icon.getIcon(PenguTeams.MOD_ID + ":textures/core/faces/hostile.png");
    private static final String[] NAMESPACES = {PenguTeams.MOD_ID};

    private static final Map<EntityType<?>, EntityIconSettings> SETTINGS = new HashMap<>();
    private static final Set<EntityType<?>> DYNAMIC = new HashSet<>();
    private static final Set<EntityType<?>> GENERATED_DEFAULTS = new HashSet<>();
    private static final Map<EntityType<?>, Map<ResourceLocation, Icon>> ICONS = new HashMap<>();
    private static final Map<EntityType<?>, Icon> GENERATED = new HashMap<>();

    private record Prepared(Map<EntityType<?>, EntityIconSettings> settings, Set<EntityType<?>> dynamic, Set<EntityType<?>> defaults) {
    }

    private Prepared prepared;

    @Override
    protected Map<EntityType<?>, EntityIconSettings> prepare(ResourceManager rm, ProfilerFiller profiler) {
        Map<EntityType<?>, EntityIconSettings> map = new HashMap<>();
        Set<EntityType<?>> dynamic = new HashSet<>();
        Set<EntityType<?>> defaults = new HashSet<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            EntityIconSettings settings = null;
            for (String ns : NAMESPACES) {
                String base = "textures/faces/" + id.getNamespace() + "/" + id.getPath();
                Optional<Resource> json = rm.getResource(ResourceLocation.fromNamespaceAndPath(ns, base + ".json"));
                if (json.isPresent()) {
                    settings = readSettings(id, json.get());
                    if (settings != null) {
                        dynamic.add(type);
                        break;
                    }
                }
                ResourceLocation png = ResourceLocation.fromNamespaceAndPath(ns, base + ".png");
                if (rm.getResource(png).isPresent()) {
                    settings = EntityIconSettings.forImage(png);
                    break;
                }
            }
            if (settings == null && type.getCategory() != MobCategory.MISC) {
                settings = EntityIconSettings.legacy();
                defaults.add(type);
            }
            if (settings != null) {
                map.put(type, settings);
            }
        }
        prepared = new Prepared(map, dynamic, defaults);
        return map;
    }

    @Nullable
    private static EntityIconSettings readSettings(ResourceLocation id, Resource res) {
        try (Reader reader = res.openAsReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            return EntityIconSettings.CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(err ->
                    PenguTeams.LOGGER.error("Invalid entity face definition for {}: {}", id, err)).orElse(null);
        } catch (Exception ex) {
            PenguTeams.LOGGER.error("Could not read entity face definition for {}", id, ex);
            return null;
        }
    }

    @Override
    protected void apply(Map<EntityType<?>, EntityIconSettings> map, ResourceManager rm, ProfilerFiller profiler) {
        SETTINGS.clear();
        SETTINGS.putAll(map);
        DYNAMIC.clear();
        GENERATED_DEFAULTS.clear();
        if (prepared != null) {
            DYNAMIC.addAll(prepared.dynamic());
            GENERATED_DEFAULTS.addAll(prepared.defaults());
            prepared = null;
        }
        ICONS.clear();
        GENERATED.values().forEach(i -> {
            if (i instanceof GeneratedFaceIcon g) {
                g.release();
            }
        });
        GENERATED.clear();
        if (ModUtils.isDevMode()) {
            PenguTeams.LOGGER.debug("Entity faces: {} types ({} from JSON, {} generated)", map.size(), DYNAMIC.size(), GENERATED_DEFAULTS.size());
        }
    }

    /** Present for every non-MISC entity type, and for MISC types that ship a face. */
    public static Optional<EntityIconSettings> getSettings(EntityType<?> type) {
        return Optional.ofNullable(SETTINGS.get(type));
    }

    public static Icon getIcon(Entity entity) {
        EntityType<?> type = entity.getType();
        EntityIconSettings settings = SETTINGS.get(type);
        if (settings != null) {
            ResourceLocation tex = null;
            if (settings.useMobTexture()) {
                try {
                    tex = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).getTextureLocation(entity);
                } catch (RuntimeException ignored) {
                    // renderer without a single texture
                }
            } else {
                tex = settings.texture().orElse(null);
            }
            if (tex != null) {
                ResourceLocation t = tex;
                return ICONS.computeIfAbsent(type, k -> new HashMap<>()).computeIfAbsent(t,
                        k -> new EntityImageIcon(k, settings.mainSlice().orElse(null), settings.children(), settings.defaultImageSize().orElse(null)));
            }
        }
        return fallback(type, entity instanceof Enemy);
    }

    public static Icon getIcon(EntityType<?> type) {
        var level = Minecraft.getInstance().level;
        Entity entity = level == null ? null : type.create(level);
        if (entity != null) {
            try {
                return getIcon(entity);
            } finally {
                entity.discard();
            }
        }
        return fallback(type, type.getCategory() == MobCategory.MONSTER);
    }

    /** Generated two-tone face from the spawn egg, else a silhouette. */
    public static Icon fallback(EntityType<?> type, boolean hostile) {
        return GENERATED.computeIfAbsent(type, t -> {
            SpawnEggItem egg = SpawnEggItem.byId(t);
            if (egg == null) {
                return hostile ? HOSTILE : NORMAL;
            }
            return new GeneratedFaceIcon(BuiltInRegistries.ENTITY_TYPE.getKey(t), egg.getColor(0), egg.getColor(1), hostile);
        });
    }

    /**
     * Face definition. JSON fields: {@code use_mob_texture}, {@code texture}, {@code slice},
     * {@code children}, {@code size}, {@code default_image_size}, {@code scale}, {@code default_enabled}.
     */
    public record EntityIconSettings(
            boolean useMobTexture,
            Optional<ResourceLocation> texture,
            Optional<EntityImageIcon.Slice> mainSlice,
            List<EntityImageIcon.ChildIconData> children,
            WidthHeight widthHeight,
            Optional<WidthHeight> defaultImageSize,
            double scale,
            boolean defaultEnabled) {
        private static final EntityIconSettings DEFAULT = new EntityIconSettings(false, Optional.empty(), Optional.empty(),
                List.of(), WidthHeight.DEFAULT, Optional.empty(), 1D, true);

        public static final Codec<EntityIconSettings> CODEC = RecordCodecBuilder.<EntityIconSettings>create(i -> i.group(
                Codec.BOOL.optionalFieldOf("use_mob_texture", false).forGetter(EntityIconSettings::useMobTexture),
                ResourceLocation.CODEC.optionalFieldOf("texture").forGetter(EntityIconSettings::texture),
                EntityImageIcon.Slice.CODEC.optionalFieldOf("slice").forGetter(EntityIconSettings::mainSlice),
                EntityImageIcon.ChildIconData.CODEC.listOf().optionalFieldOf("children", List.of()).forGetter(EntityIconSettings::children),
                WidthHeight.CODEC.optionalFieldOf("size", WidthHeight.DEFAULT).forGetter(EntityIconSettings::widthHeight),
                WidthHeight.CODEC.optionalFieldOf("default_image_size").forGetter(EntityIconSettings::defaultImageSize),
                Codec.DOUBLE.optionalFieldOf("scale", 1D).forGetter(EntityIconSettings::scale),
                Codec.BOOL.optionalFieldOf("default_enabled", true).forGetter(EntityIconSettings::defaultEnabled)
        ).apply(i, EntityIconSettings::new)).validate(s -> !s.useMobTexture() && s.texture().isEmpty()
                ? DataResult.error(() -> "'texture' is required unless use_mob_texture is true")
                : DataResult.success(s));

        public static EntityIconSettings forImage(ResourceLocation image) {
            return new EntityIconSettings(false, Optional.of(image), Optional.empty(), List.of(), WidthHeight.DEFAULT, Optional.empty(), 1D, true);
        }

        /** Settings for types with no face asset (generated face / silhouette). */
        public static EntityIconSettings legacy() {
            return DEFAULT;
        }
    }

    public record WidthHeight(int width, int height) {
        public static final WidthHeight DEFAULT = new WidthHeight(16, 16);
        public static final Codec<WidthHeight> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("width").forGetter(WidthHeight::width),
                Codec.INT.fieldOf("height").forGetter(WidthHeight::height)
        ).apply(i, WidthHeight::new));
    }
}
