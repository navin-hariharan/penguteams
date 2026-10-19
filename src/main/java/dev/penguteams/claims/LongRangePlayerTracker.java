package dev.penguteams.claims;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import dev.penguteams.claims.api.ChunkProperties;
import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendPlayerPositionPayload;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sends positions of players beyond vanilla tracking range (same dimension) to those allowed to see them, at the
 * configured interval, and only when the tracked player moved more than 4 blocks since the last update.
 */
public final class LongRangePlayerTracker {
    public static final LongRangePlayerTracker INSTANCE = new LongRangePlayerTracker();

    /** tracking player -> tracked player -> last sent position */
    private final Table<UUID, UUID, BlockPos> sent = HashBasedTable.create();
    private long lastTick = 0L;

    private LongRangePlayerTracker() {
    }

    public void reset() {
        sent.clear();
        lastTick = 0L;
    }

    public void tick(MinecraftServer server) {
        int interval = ClaimsWorldConfig.LONG_RANGE_TRACKER_INTERVAL.get();
        if (interval == 0 || ClaimedChunkManagerImpl.getInstance() == null || server.getTickCount() - lastTick <= interval) {
            return;
        }
        lastTick = server.getTickCount();
        int view = server.getPlayerList().getViewDistance();
        int maxDistSq = view * view * 256;
        for (ServerPlayer tracking : server.getPlayerList().getPlayers()) {
            for (ServerPlayer tracked : tracking.serverLevel().players()) {
                if (shouldTrack(tracking, tracked, maxDistSq)) {
                    BlockPos last = sent.get(tracking.getUUID(), tracked.getUUID());
                    if (last == null || tracked.blockPosition().distSqr(last) > 16) {
                        NetworkHelper.sendTo(tracking, SendPlayerPositionPayload.startTracking(tracked));
                        sent.put(tracking.getUUID(), tracked.getUUID(), tracked.blockPosition());
                    }
                } else if (sent.contains(tracking.getUUID(), tracked.getUUID())) {
                    NetworkHelper.sendTo(tracking, SendPlayerPositionPayload.stopTracking(tracked));
                    sent.remove(tracking.getUUID(), tracked.getUUID());
                }
            }
        }
    }

    /** Called when a player logs out or changes dimension: everyone tracking them is told to stop. */
    public void stopTracking(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        List<UUID> trackers = new ArrayList<>(sent.column(player.getUUID()).keySet());
        for (UUID trackerId : trackers) {
            ServerPlayer tracker = server.getPlayerList().getPlayer(trackerId);
            if (tracker != null) {
                NetworkHelper.sendTo(tracker, SendPlayerPositionPayload.stopTracking(player));
            }
            sent.remove(trackerId, player.getUUID());
        }
        sent.row(player.getUUID()).clear();
    }

    private boolean shouldTrack(ServerPlayer viewer, ServerPlayer target, int maxDistSq) {
        if (viewer == target || viewer.distanceToSqr(target) < maxDistSq) {
            return false;
        }
        if (ClaimsWorldConfig.LOCATION_MODE_OVERRIDE.get()) {
            return true;
        }
        ChunkTeamDataImpl data = ClaimedChunkManagerImpl.getInstance().getOrCreateData(target);
        return data != null && data.canPlayerUse(viewer, ChunkProperties.LOCATION_MODE);
    }
}
