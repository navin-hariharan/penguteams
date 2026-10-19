package dev.penguteams.claims.api.client.event;

import dev.penguteams.claims.api.client.icon.MapIcon;
import dev.penguteams.claims.api.client.icon.MapType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;

import java.util.List;

/**
 * Client: posted on {@code NeoForge.EVENT_BUS} while map icons are collected. Listen to {@link Minimap}
 * (fired often - keep handlers cheap), {@link LargeMap}, or this base class for both.
 */
public abstract class MapIconEvent extends Event {
    private final ResourceKey<Level> dimension;
    private final List<MapIcon> icons;
    private final MapType mapType;

    protected MapIconEvent(ResourceKey<Level> dimension, List<MapIcon> icons, MapType mapType) {
        this.dimension = dimension;
        this.icons = icons;
        this.mapType = mapType;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    public void add(MapIcon icon) {
        icons.add(icon);
    }

    public MapType getMapType() {
        return mapType;
    }

    public static class Minimap extends MapIconEvent {
        public Minimap(ResourceKey<Level> dimension, List<MapIcon> icons) {
            super(dimension, icons, MapType.MINIMAP);
        }
    }

    public static class LargeMap extends MapIconEvent {
        public LargeMap(ResourceKey<Level> dimension, List<MapIcon> icons) {
            super(dimension, icons, MapType.LARGE_MAP);
        }
    }
}
