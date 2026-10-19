package dev.penguteams.core.client.icon;

import dev.penguteams.PenguTeams;

/**
 * Built-in icon set. Most are standalone 16x16 textures at
 * {@code penguteams:textures/core/icons/<name>.png} (drawn by {@code tools/textures/core.py});
 * a few reuse vanilla item sprites.
 */
public final class Icons {
    public static final Icon UP = get("up");
    public static final Icon DOWN = get("down");
    public static final Icon ACCEPT = get("accept");
    public static final Icon ADD = get("add");
    public static final Icon REMOVE = get("remove");
    public static final Icon INFO = get("info");
    public static final Icon ACCEPT_GRAY = get("accept_gray");
    public static final Icon REMOVE_GRAY = get("remove_gray");
    public static final Icon SETTINGS = get("settings");
    public static final Icon CANCEL = get("cancel");
    public static final Icon BACK = get("back");
    public static final Icon PLAYER = get("player");
    public static final Icon FRIENDS = get("friends");
    public static final Icon FRIENDS_GROUP = get("friends_group");
    public static final Icon COMPASS = Icon.getIcon("minecraft:item/compass_19");
    public static final Icon MAP = get("map");
    public static final Icon SHIELD = Icon.getIcon("minecraft:item/diamond_sword");
    public static final Icon FEATHER = Icon.getIcon("minecraft:item/feather");
    public static final Icon COLOR_BLANK = get("color_blank");
    public static final Icon COLOR_RGB = get("color_rgb");
    public static final Icon NOTES = get("notes");
    public static final Icon CHAT = get("chat");
    public static final Icon BIN = get("bin");
    public static final Icon BEACON = get("beacon");
    public static final Icon DIAMOND = Icon.getIcon("minecraft:item/diamond");
    public static final Icon GLOBE = get("globe");
    public static final Icon HEART = get("heart");
    public static final Icon BARRIER = Icon.getIcon("minecraft:item/barrier");
    public static final Icon LOCK = get("lock");
    public static final Icon LOCK_OPEN = get("lock_open");
    public static final Icon DROPDOWN_OUT = get("dropdown_out");
    public static final Icon VISIBILITY_SHOW = get("visibility_show");
    public static final Icon VISIBILITY_HIDE = get("visibility_hide");
    public static final Icon COLLAPSE = get("collapse");
    public static final Icon EXPAND = get("expand");

    private Icons() {
    }

    /** {@code penguteams:textures/core/icons/<name>.png}. */
    public static Icon get(String name) {
        return new ImageIcon(PenguTeams.id("textures/core/icons/" + name + ".png"));
    }
}
