package dev.penguteams.claims.client.minimap;

import dev.penguteams.claims.client.gui.EntityIconSettingsScreen;
import dev.penguteams.core.client.config.ConfigCallback;
import dev.penguteams.core.client.config.ConfigGroup;
import dev.penguteams.core.client.config.ConfigValue;
import dev.penguteams.core.client.ui.Widget;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.snbt.SNBTCompoundTag;
import dev.penguteams.core.snbt.config.BaseValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Map of entity type id to "show on map", stored as a compound of booleans. */
public class EntityTypeBoolMapValue extends BaseValue<Map<ResourceKey<EntityType<?>>, Boolean>> {
    public EntityTypeBoolMapValue(@Nullable SNBTConfig parent, String key, Map<ResourceKey<EntityType<?>>, Boolean> def) {
        super(parent, key, def);
        super.set(new HashMap<>(def));
    }

    @Override
    public void set(Map<ResourceKey<EntityType<?>>, Boolean> v) {
        super.set(new HashMap<>(v));
    }

    @Override
    public void write(SNBTCompoundTag tag) {
        if (!comment.isEmpty()) {
            tag.comment(key, commentWith());
        }
        SNBTCompoundTag map = new SNBTCompoundTag();
        get().entrySet().stream()
                .sorted((x, y) -> x.getKey().location().compareNamespaced(y.getKey().location()))
                .forEach(e -> map.putBoolean(e.getKey().location().toString(), e.getValue()));
        tag.put(key, map);
    }

    @Override
    public void read(SNBTCompoundTag tag) {
        SNBTCompoundTag c = tag.getCompound(key);
        Map<ResourceKey<EntityType<?>>, Boolean> map = new HashMap<>();
        for (String k : c.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(k);
            if (id != null) {
                map.put(ResourceKey.create(Registries.ENTITY_TYPE, id), c.getBoolean(k));
            }
        }
        set(map);
    }

    /** Uses the type id string; convenient for callers that only have an {@link EntityType}. */
    public boolean isEnabled(EntityType<?> type, boolean def) {
        ResourceKey<EntityType<?>> k = BuiltInRegistries.ENTITY_TYPE.getResourceKey(type).orElse(null);
        return k == null ? def : get().getOrDefault(k, def);
    }

    @Override
    public void createClientConfig(ConfigGroup group) {
        group.add(key, new OpenScreenValue(), get(), v -> {
        }, defaultValue);
    }

    private static class OpenScreenValue extends ConfigValue<Map<ResourceKey<EntityType<?>>, Boolean>> {
        @Override
        public void onClicked(Widget clicked, MouseButton button, ConfigCallback callback) {
            new EntityIconSettingsScreen().openGui();
        }

        @Override
        public Component getStringForGUI(@Nullable Map<ResourceKey<EntityType<?>>, Boolean> v) {
            if (v == null) {
                return super.getStringForGUI(null);
            }
            int on = 0;
            int off = 0;
            for (Map.Entry<ResourceKey<EntityType<?>>, Boolean> e : v.entrySet()) {
                if (BuiltInRegistries.ENTITY_TYPE.containsKey(e.getKey().location())) {
                    if (e.getValue()) {
                        on++;
                    } else {
                        off++;
                    }
                }
            }
            return Component.translatable("penguteams.claims.gui.enabled_disabled_count", on, off);
        }
    }
}
