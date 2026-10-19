package dev.penguteams.claims.client.mapicon;

import dev.penguteams.claims.api.client.icon.MapIcon;

/** A map icon projected onto the screen for the in-world overlay. */
public record InWorldMapIcon(MapIcon icon, float x, float y, double distanceToPlayer, double distanceToMouse) {
}
