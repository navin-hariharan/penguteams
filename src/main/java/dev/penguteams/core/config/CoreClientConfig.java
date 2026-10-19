package dev.penguteams.core.config;

import dev.penguteams.core.snbt.config.BooleanValue;
import dev.penguteams.core.snbt.config.EnumValue;
import dev.penguteams.core.snbt.config.IntArrayValue;
import dev.penguteams.core.snbt.config.SNBTConfig;
import dev.penguteams.core.snbt.config.StringSidebarMapValue;

import java.util.Map;

/**
 * {@code config/penguteams-client.snbt} (with optional {@code local/penguteams-client.snbt} override).
 * Declared in common code so the server can reference {@link #KEY}; only loaded on the client.
 */
public final class CoreClientConfig {
    public static final String KEY = "penguteams-client";

    public static final SNBTConfig CONFIG = SNBTConfig.create(KEY).comment("Client-side settings of Pengu's Teams (sidebar, colour picker)");

    public static final SNBTConfig COLOR_SELECTOR = CONFIG.addGroup("colorselector");
    public static final IntArrayValue RECENT = COLOR_SELECTOR.addIntArray("recents", new int[0]).comment("Recently picked colours (ARGB)").excluded();

    public static final SNBTConfig SIDEBAR = CONFIG.addGroup("sidebar");
    public static final BooleanValue SIDEBAR_ENABLED = SIDEBAR.addBoolean("enabled", true).comment("Show the sidebar button panel in inventory screens");
    public static final EnumValue<SidebarPosition> SIDEBAR_POSITION = SIDEBAR.addEnum("position", SidebarPosition.NAME_MAP).comment("Screen corner the sidebar is attached to");
    public static final StringSidebarMapValue SIDEBAR_BUTTONS = SIDEBAR.add(new StringSidebarMapValue(SIDEBAR, "buttons", Map.of())).comment("Sidebar button layout (edited in-game)").excluded();

    private CoreClientConfig() {
    }

    public enum SidebarPosition {
        TOP_LEFT(false, false),
        TOP_RIGHT(false, true),
        BOTTOM_LEFT(true, false),
        BOTTOM_RIGHT(true, true);

        public static final NameMap<SidebarPosition> NAME_MAP = NameMap.of(TOP_LEFT, values()).baseNameKey("penguteams.core.panel.position").create();

        private final boolean bottom;
        private final boolean right;

        SidebarPosition(boolean bottom, boolean right) {
            this.bottom = bottom;
            this.right = right;
        }

        public boolean isBottom() {
            return bottom;
        }

        public boolean isRight() {
            return right;
        }
    }
}
