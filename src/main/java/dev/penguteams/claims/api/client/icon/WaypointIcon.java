package dev.penguteams.claims.api.client.icon;

import dev.penguteams.core.icon.Color4I;

/** Map icon of a waypoint. */
public interface WaypointIcon extends MapIcon {
    /** Current draw alpha 0..255 (normally driven by the player's distance). */
    int getAlpha();

    void setAlpha(int alpha);

    /** The waypoint's colour. */
    Color4I getColor();
}
