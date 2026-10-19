package dev.penguteams.claims.data;

import dev.penguteams.core.config.NameMap;

/** Whether player-vs-player damage is possible inside claims. */
public enum PvPMode {
    ALWAYS, NEVER, PER_TEAM;

    public static final NameMap<PvPMode> NAME_MAP = NameMap.of(ALWAYS, values()).baseNameKey("penguteams.claims.pvp_mode").create();
}
