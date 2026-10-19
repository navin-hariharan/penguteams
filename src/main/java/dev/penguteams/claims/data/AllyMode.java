package dev.penguteams.claims.data;

import dev.penguteams.core.config.NameMap;

/** How alliances are decided for claim permissions; forced modes ignore team ally lists. */
public enum AllyMode {
    DEFAULT, FORCED_ALL, FORCED_NONE;

    public static final NameMap<AllyMode> NAME_MAP = NameMap.of(DEFAULT, values()).baseNameKey("penguteams.claims.ally_mode").create();
}
