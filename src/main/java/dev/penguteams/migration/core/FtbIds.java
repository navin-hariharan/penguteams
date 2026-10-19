package dev.penguteams.migration.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Id, key and name mappings from the FTB mods (FTB Library, FTB Teams, FTB Chunks) to Pengu's Teams.
 * Plain Java (no Minecraft classes).
 */
public final class FtbIds {
    /** Namespaces of the replaced mods. Ids of every other mod (e.g. other FTB add-ons) are left alone. */
    private static final Pattern NAMESPACED = Pattern.compile("^(ftbteams|ftbchunks|ftblibrary):([a-z0-9_./-]+)$");

    /** Team extra-data flag set by {@code /ftbchunks admin bypass_protection}. */
    public static final String OLD_BYPASS_KEY = "BypassFTBChunksProtection";
    public static final String NEW_BYPASS_KEY = "BypassClaimProtection";

    /** Permission nodes read by FTB Chunks, mapped to the ones Pengu's Teams reads. */
    public static final Map<String, String> PERMISSION_NODES;

    public static final String OLD_MAPPING_STAGE = "ftbchunks_mapping";
    public static final String NEW_MAPPING_STAGE = "penguteams_mapping";

    public static final String OLD_TICKET_CONTROLLER = "ftbchunks:default";
    public static final String NEW_TICKET_CONTROLLER = "penguteams:default";

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("ftbchunks.max_claimed", "penguteams.claims.max_claimed");
        m.put("ftbchunks.max_force_loaded", "penguteams.claims.max_force_loaded");
        m.put("ftbchunks.chunk_load_offline", "penguteams.claims.chunk_load_offline");
        m.put("ftbchunks.no_wilderness", "penguteams.claims.no_wilderness");
        PERMISSION_NODES = Collections.unmodifiableMap(m);
    }

    private FtbIds() {
    }

    /** {@code ftbteams:x}, {@code ftbchunks:x}, {@code ftblibrary:x} -> {@code penguteams:x}; anything else unchanged. */
    public static String namespacedId(String s) {
        Matcher m = NAMESPACED.matcher(s);
        return m.matches() ? "penguteams:" + m.group(2) : s;
    }

    /** Keys in team / claim files: team property ids and the protection-bypass flag. */
    public static String dataKey(String key) {
        if (OLD_BYPASS_KEY.equals(key)) {
            return NEW_BYPASS_KEY;
        }
        return namespacedId(key);
    }

    /**
     * Sidebar button ids are {@code <namespace>:<path of the json under sidebar_buttons/>}. Pengu's Teams keeps
     * every button in its own namespace, with the team and claim buttons in sub folders:
     * {@code ftbteams:my_team -> penguteams:teams/my_team}, {@code ftbchunks:chunks -> penguteams:claims/chunks},
     * {@code ftblibrary:toggle/day -> penguteams:toggle/day}, {@code ftblibrary:config -> penguteams:config}.
     */
    public static String sidebarButtonId(String id) {
        Matcher m = NAMESPACED.matcher(id);
        if (!m.matches()) {
            return id;
        }
        String path = m.group(2);
        return switch (m.group(1)) {
            case "ftbteams" -> "penguteams:teams/" + path;
            case "ftbchunks" -> "penguteams:claims/" + path;
            default -> "penguteams:" + path;
        };
    }
}
