package dev.penguteams.claims.data;

import dev.penguteams.core.config.NameMap;

/** How a party's claim / force-load limits are derived from its members. */
public enum PartyLimitMode {
    LARGEST, OWNER, SUM, AVERAGE;

    public static final NameMap<PartyLimitMode> NAME_MAP = NameMap.of(LARGEST, values()).baseNameKey("penguteams.claims.party_limit_mode").create();
}
