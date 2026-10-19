package dev.penguteams.claims.client.map;

import dev.penguteams.core.client.icon.Icon;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Kind of waypoint; the id is what {@code waypoints.json} stores in {@code type}. */
public final class WaypointType {
    private static final Map<String, WaypointType> TYPES = new ConcurrentHashMap<>();

    public static final WaypointType DEFAULT = new WaypointType("default", true, true);
    public static final WaypointType DEATH = new WaypointType("death", false, false);

    private final String id;
    private final boolean canChangeColor;
    private final boolean hasOutsideIcon;
    private Icon icon;
    private Icon outsideIcon;

    private WaypointType(String id, boolean canChangeColor, boolean hasOutsideIcon) {
        this.id = id;
        this.canChangeColor = canChangeColor;
        this.hasOutsideIcon = hasOutsideIcon;
        TYPES.put(id, this);
    }

    public static WaypointType forId(String id) {
        return TYPES.getOrDefault(id, DEFAULT);
    }

    public String getId() {
        return id;
    }

    public boolean canChangeColor() {
        return canChangeColor;
    }

    /** Icon drawn on the map (white, tinted with the waypoint colour). */
    public Icon getIcon() {
        if (icon == null) {
            icon = Icon.getIcon("penguteams:textures/claims/waypoint_" + id + ".png");
        }
        return icon;
    }

    /** Icon drawn at the minimap edge / screen border when the waypoint is outside the visible area. */
    public Icon getOutsideIcon() {
        if (outsideIcon == null) {
            outsideIcon = hasOutsideIcon ? Icon.getIcon("penguteams:textures/claims/waypoint_" + id + "_outside.png") : getIcon();
        }
        return outsideIcon;
    }
}
