package dev.penguteams.claims.client.map;

import dev.penguteams.core.config.NameMap;

/** Colouring style of the map. */
public enum MapMode {
    NONE,
    NIGHT,
    TOPOGRAPHY,
    BLOCKS,
    LIGHT_SOURCES;

    public static final NameMap<MapMode> NAME_MAP = NameMap.of(NONE, values()).baseNameKey("penguteams.claims.map_mode").create();
}
