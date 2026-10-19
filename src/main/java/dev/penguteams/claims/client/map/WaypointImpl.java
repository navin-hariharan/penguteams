package dev.penguteams.claims.client.map;

import dev.penguteams.claims.api.client.icon.WaypointIcon;
import dev.penguteams.claims.api.client.waypoint.Waypoint;
import dev.penguteams.claims.client.ClaimsClientConfig;
import dev.penguteams.claims.client.mapicon.WaypointMapIcon;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/** A waypoint of one dimension. Identity is (dimension, position). */
public final class WaypointImpl implements Waypoint {
    private final MapDimension mapDimension;
    private final BlockPos pos;
    private final WaypointType type;
    private boolean hidden;
    private String name = "";
    private int color = 0xFFFFFF;
    private boolean isTransient;
    private WaypointMapIcon mapIcon;
    /** Distance cut-offs; 0 for in-world means "use the configured maximum". */
    public double minimapDistance = 50000D;
    public double inWorldDistance;

    public WaypointImpl(WaypointType type, MapDimension mapDimension, BlockPos pos) {
        this.type = type;
        this.mapDimension = mapDimension;
        this.pos = pos.immutable();
        this.mapIcon = new WaypointMapIcon(this);
    }

    public WaypointType getType() {
        return type;
    }

    @Override
    public boolean isDeathpoint() {
        return type == WaypointType.DEATH;
    }

    @Override
    public ResourceKey<Level> getDimension() {
        return mapDimension.dimension;
    }

    @Override
    public BlockPos getPos() {
        return pos;
    }

    @Override
    public boolean isHidden() {
        return hidden;
    }

    @Override
    public WaypointImpl setHidden(boolean hidden) {
        this.hidden = hidden;
        mapDimension.markDirty();
        return this;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public WaypointImpl setName(String name) {
        this.name = name;
        mapDimension.markDirty();
        return this;
    }

    @Override
    public int getColor() {
        return color;
    }

    @Override
    public WaypointImpl setColor(int color) {
        this.color = color & 0xFFFFFF;
        mapDimension.markDirty();
        refreshIcon();
        return this;
    }

    @Override
    public boolean isTransient() {
        return isTransient;
    }

    @Override
    public WaypointImpl setTransient(boolean isTransient) {
        this.isTransient = isTransient;
        return this;
    }

    @Override
    public double getDistanceSq(Entity entity) {
        return entity.distanceToSqr(Vec3.atCenterOf(pos));
    }

    @Override
    public WaypointIcon getMapIcon() {
        return mapIcon;
    }

    public void refreshIcon() {
        mapIcon = new WaypointMapIcon(this);
    }

    public double getDrawDistance(boolean minimap) {
        if (minimap) {
            return minimapDistance;
        }
        return inWorldDistance == 0D ? ClaimsClientConfig.WAYPOINT_MAX_DISTANCE.get() : inWorldDistance;
    }

    public void removeFromManager() {
        mapDimension.getWaypointManager().remove(this);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof WaypointImpl w && pos.equals(w.pos) && mapDimension.dimension.equals(w.mapDimension.dimension);
    }

    @Override
    public int hashCode() {
        return Objects.hash(mapDimension.dimension, pos);
    }
}
