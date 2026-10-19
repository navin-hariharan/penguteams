package dev.penguteams.bluemap;

import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.IntValue;
import dev.penguteams.core.snbt.config.SNBTConfig;

/**
 * {@code penguteams-bluemap.snbt} (server config: pack defaults in {@code config/}, per-world copy in
 * {@code <world>/serverconfig/}).
 */
public final class BlueMapConfig {
    public static final String KEY = "penguteams-bluemap";
    public static final String GROUP_PREFIX = "penguteams.bluemap.config";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY)
            .comment("Shows claimed chunks on BlueMap (only used when BlueMap is installed).");

    public static final BooleanValue SHOW_CLAIMS = CONFIG.addBoolean("showClaims", true)
            .comment("Draw claimed chunks as markers on every BlueMap map.");

    public static final IntValue CLAIM_UPDATE_INTERVAL_MS = CONFIG.addInt("claimUpdateIntervalMs", 60_000, 5_000, Integer.MAX_VALUE)
            .comment("Milliseconds between full refreshes of all claim markers.",
                    "Claims, team changes and logins update the map right away; the full refresh catches anything else.");

    public static final IntValue STARTUP_DELAY_MS = CONFIG.addInt("startupDelayMs", 3_000, 1_000, 60_000)
            .comment("Milliseconds to wait after the server has started before placing the first markers.");

    public static final BooleanValue ENABLE_LOGS = CONFIG.addBoolean("enableLogs", false)
            .comment("Log informational messages about marker updates. Warnings and errors are always logged.");

    private BlueMapConfig() {
    }
}
