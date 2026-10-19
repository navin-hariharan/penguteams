package dev.penguteams.claims.client.mapicon;

import dev.penguteams.claims.api.client.icon.MapIcon;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/** Draw order: lower priority first, then farther icons first, so near / important icons end up on top. */
public record MapIconComparator(Vec3 center, float partialTick) implements Comparator<MapIcon> {
    @Override
    public int compare(MapIcon a, MapIcon b) {
        int c = Integer.compare(a.getPriority(), b.getPriority());
        if (c != 0) {
            return c;
        }
        return Double.compare(b.getPos(partialTick).distanceToSqr(center), a.getPos(partialTick).distanceToSqr(center));
    }
}
