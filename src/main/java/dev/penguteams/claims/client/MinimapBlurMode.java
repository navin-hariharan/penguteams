package dev.penguteams.claims.client;

import dev.penguteams.core.config.NameMap;

/** Texture filtering of the minimap: smooth when zoomed out ({@link #AUTO}), always, or never. */
public enum MinimapBlurMode {
    AUTO,
    ON,
    OFF;

    public static final NameMap<MinimapBlurMode> NAME_MAP = NameMap.of(AUTO, values()).baseNameKey("penguteams.claims.minimap.blur_mode").create();

    public boolean shouldBlur(float zoom) {
        return this == ON || (this == AUTO && zoom < 1.5F);
    }
}
