package dev.penguteams.web;

import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.IntValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.snbt.config.StringValue;

/**
 * {@code penguteams-web.snbt}: pack defaults in {@code config/}, per-world copy in {@code <world>/serverconfig/}
 * (see the core module's ConfigManager). Server side only, never synced to clients.
 */
public final class WebConfig {
    public static final String KEY = "penguteams-web";
    public static final String GROUP_PREFIX = "penguteams.web.config";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY)
            .comment("Pengu's Teams web control panel",
                    "Players get a one-time login link with /penguteams web.");

    public static final BooleanValue ENABLED = CONFIG.addBoolean("enabled", true)
            .comment("Run the embedded web server while the server is running.");

    public static final StringValue BIND_ADDRESS = CONFIG.addString("bind_address", "0.0.0.0")
            .comment("Address the web server listens on. Use 127.0.0.1 to only allow connections from this machine",
                    "(for example behind a reverse proxy).");

    public static final IntValue PORT = CONFIG.addInt("port", 8095, 1, 65535)
            .comment("TCP port of the web panel.");

    public static final StringValue PUBLIC_URL = CONFIG.addString("public_url", "")
            .comment("Address players open in their browser, e.g. https://panel.example.com.",
                    "Leave empty to use http://<server-ip>:<port>.");

    public static final IntValue TOKEN_TTL_MINUTES = CONFIG.addInt("token_ttl_minutes", 10, 1, 1440)
            .comment("How long a login link from /penguteams web stays valid. Each link works once.");

    public static final IntValue SESSION_HOURS = CONFIG.addInt("session_hours", 24, 1, 24 * 90)
            .comment("How long a browser stays logged in.");

    public static final StringValue BLUEMAP_URL = CONFIG.addString("bluemap_url", "")
            .comment("Address of the BlueMap web map shown in the panel.",
                    "Leave empty to use http://<panel host>:<BlueMap port> when BlueMap is installed.");

    public static final BooleanValue ALLOW_NON_OP_CLAIM_EDITING = CONFIG.addBoolean("allow_non_op_claim_editing", true)
            .comment("Let non-admin players claim, unclaim and force-load chunks from the web map.",
                    "When false the map is view-only for them.");

    public static final IntValue ADMIN_PERMISSION_LEVEL = CONFIG.addInt("admin_permission_level", 2, 0, 4)
            .comment("Operator level that grants admin rights in the panel.",
                    "Players with the permission node penguteams.web.admin are admins as well.");

    public static final BooleanValue RENDER_MAP_TILES = CONFIG.addBoolean("render_map_tiles", true)
            .comment("Render terrain images for the claim map from loaded chunks (stored in <world>/penguteams/webmap).");

    private WebConfig() {
    }

    /** {@code public_url} without a trailing slash, or empty. */
    public static String publicUrl() {
        String s = PUBLIC_URL.get().trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
