package dev.penguteams.claims.api.client.icon;

/** Where a {@link MapIcon} is being drawn. */
public enum MapType {
    /** The full-screen map. */
    LARGE_MAP,
    /** The HUD minimap. */
    MINIMAP,
    /** In the 3D world view (waypoint beacons by default). */
    WORLD_ICON;

    public boolean isLargeMap() {
        return this == LARGE_MAP;
    }

    public boolean isMinimap() {
        return this == MINIMAP;
    }

    public boolean isWorldIcon() {
        return this == WORLD_ICON;
    }
}
