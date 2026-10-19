package dev.penguteams.claims.client;

import dev.penguteams.core.config.NameMap;

/** How the local player is marked on a map: their face, a direction arrow, or both. */
public enum PointerIconMode {
    FACE(true, false),
    POINTER(false, true),
    BOTH(true, true);

    public static final NameMap<PointerIconMode> NAME_MAP = NameMap.of(BOTH, values()).baseNameKey("penguteams.claims.minimap.pointer_icon_mode").create();

    private final boolean face;
    private final boolean pointer;

    PointerIconMode(boolean face, boolean pointer) {
        this.face = face;
        this.pointer = pointer;
    }

    public boolean showFace() {
        return face;
    }

    public boolean showPointer() {
        return pointer;
    }
}
