package dev.penguteams.claims.client.mapicon;

import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.core.client.icon.EntityIconLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/** Which entities get icons on the map (per-type toggles in the client config's {@code entity_icon}). */
public final class EntityIconUtils {
    private EntityIconUtils() {
    }

    public static boolean canTypeRender(EntityType<?> type) {
        return type != EntityType.PLAYER && EntityIconLoader.getSettings(type).isPresent();
    }

    public static boolean shouldEntityRender(Entity entity, Player viewer) {
        if (!canTypeRender(entity.getType()) || entity.isInvisibleTo(viewer)) {
            return false;
        }
        return BuiltInRegistries.ENTITY_TYPE.getResourceKey(entity.getType()).map(k -> isIconEnabled(k, entity.getType())).orElse(false);
    }

    public static boolean isIconEnabled(ResourceKey<EntityType<?>> key, EntityType<?> type) {
        Map<ResourceKey<EntityType<?>>, Boolean> map = ClaimsClientConfig.ENTITY_ICON.get();
        Boolean v = map.get(key);
        if (v == null) {
            // a type we have not seen before (new mod): remember its default
            boolean def = EntityIconLoader.getSettings(type).orElse(EntityIconLoader.EntityIconSettings.legacy()).defaultEnabled();
            map.put(key, def);
            ClaimsClientConfig.save();
            return def;
        }
        return v;
    }
}
