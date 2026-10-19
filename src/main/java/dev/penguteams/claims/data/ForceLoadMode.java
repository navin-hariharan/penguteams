package dev.penguteams.claims.data;

import dev.penguteams.core.config.NameMap;

/** Whether force-loaded chunks stay loaded while the owning team is offline. */
public enum ForceLoadMode {
    DEFAULT, ALWAYS, NEVER;

    public static final NameMap<ForceLoadMode> NAME_MAP = NameMap.of(DEFAULT, values()).baseNameKey("penguteams.claims.force_load_mode").create();
}
