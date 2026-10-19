package dev.penguteams.claims.client.map;

import dev.penguteams.claims.data.ChunkSyncInfo;
import dev.penguteams.core.math.XZ;
import dev.penguteams.teams.api.Team;
import dev.penguteams.claims.client.ClientTeams;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.io.DataOutput;
import java.io.IOException;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Per-chunk bookkeeping inside a region: last scan time, data version and (server supplied) claim state. */
public final class MapChunk {
    /** Current chunk data version; chunks below it are rescanned when next seen. */
    public static final int VERSION = 4;

    private final MapRegion region;
    private final XZ pos;
    private long modified;
    private int version;
    @Nullable
    private Team team;
    @Nullable
    private UUID teamId;
    private ChunkSyncInfo.DateInfo dateInfo = ChunkSyncInfo.DateInfo.NONE;

    public MapChunk(MapRegion region, XZ pos) {
        this.region = region;
        this.pos = pos;
    }

    public MapRegion getRegion() {
        return region;
    }

    /** Position within the region (0..31). */
    public XZ getPos() {
        return pos;
    }

    public XZ getActualPos() {
        return XZ.of((region.pos.x() << 5) + pos.x(), (region.pos.z() << 5) + pos.z());
    }

    public long getModified() {
        return modified;
    }

    public void setModified(long modified) {
        this.modified = modified;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public void forceUpdate() {
        modified = System.currentTimeMillis();
        region.update(true);
    }

    public void writeData(DataOutput out) throws IOException {
        out.writeByte(version);
        out.writeByte(pos.x());
        out.writeByte(pos.z());
        out.writeLong(modified);
    }

    public Optional<Team> getTeam() {
        if (team != null && !team.isValid() && teamId != null) {
            team = ClientTeams.team(teamId).orElse(null);
        }
        return Optional.ofNullable(team);
    }

    public boolean connects(MapChunk other) {
        return Objects.equals(getTeam().orElse(null), other.getTeam().orElse(null));
    }

    public boolean isTeamMember(Player player) {
        return getTeam().map(t -> t.getRankForPlayer(player.getUUID()).isMemberOrBetter()).orElse(false);
    }

    public Optional<Date> getClaimedDate() {
        return Optional.ofNullable(dateInfo.claimed());
    }

    public Optional<Date> getForceLoadedDate() {
        return Optional.ofNullable(dateInfo.forceLoaded());
    }

    public Optional<Date> getForceLoadExpiryDate() {
        return Optional.ofNullable(dateInfo.expiry());
    }

    public void updateFromServer(long now, ChunkSyncInfo info, UUID owner) {
        team = info.claimed() ? ClientTeams.team(owner).orElse(null) : null;
        teamId = team == null ? null : owner;
        dateInfo = info.getDateInfo(team != null, now);
        region.update(false);
        Team t = team;
        ChunkSyncInfo.DateInfo d = dateInfo;
        MapManager.getInstance().ifPresent(m -> m.addPendingUpdateEvent(t, getActualPos().dim(region.dimension.dimension), d));
    }

    /** Local preview of an expiry edit made in the claim screen (offset 0 = no expiry). */
    public void updateForceLoadExpiryDate(long now, long offset) {
        dateInfo = new ChunkSyncInfo.DateInfo(dateInfo.claimed(), dateInfo.forceLoaded(), offset == 0L ? null : new Date(now + offset));
    }
}
