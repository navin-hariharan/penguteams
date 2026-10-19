package dev.penguteams.claims.client.map;

/** Selects one of the biome-tint colour layers of a region. */
public enum ColorsFromRegion {
    FOLIAGE,
    GRASS,
    WATER;

    public int[] getColors(MapRegionData data) {
        return switch (this) {
            case FOLIAGE -> data.foliage;
            case GRASS -> data.grass;
            case WATER -> data.water;
        };
    }
}
