package dev.penguteams.claims.data;

import dev.penguteams.claims.ClaimsModule;
import dev.penguteams.claims.ClaimsWorldConfig;
import dev.penguteams.claims.api.ChunkTeamData;
import dev.penguteams.claims.api.ClaimedChunk;
import dev.penguteams.claims.net.SendManyChunksPayload;
import dev.penguteams.core.net.NetworkHelper;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every 10 minutes: releases claims / force-loads of teams idle longer than the configured number of days, and
 * ends force-loading of chunks whose expiry time has passed. Server teams are exempt.
 */
public final class ClaimExpirationManager {

    private static final long RUN_INTERVAL_MS = 10L * 60L * 1000L;
    private static final long DAY_MS = 86_400_000L;

    private long lastRun = 0L;

    public static final ClaimExpirationManager INSTANCE = new ClaimExpirationManager();

    private ClaimExpirationManager() {
    }

    public void reset() {
        lastRun = 0L;
    }

    public void tick(MinecraftServer server) {
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr == null || (server.getTickCount() & 63) != 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastRun <= RUN_INTERVAL_MS) {
            return;
        }
        lastRun = now;
        Map<UUID, Collection<ClaimedChunk>> byTeam = mgr.getClaimedChunksByTeam(cc -> !cc.getTeamData().getTeam().isServerTeam());
        checkIdleTeams(server, now, byTeam);
        checkExpiredForceLoads(server, now, byTeam);
    }

    private void checkIdleTeams(MinecraftServer server, long now, Map<UUID, Collection<ClaimedChunk>> byTeam) {
        long maxClaimIdle = (long) (ClaimsWorldConfig.MAX_IDLE_DAYS_BEFORE_UNCLAIM.get() * DAY_MS);
        long maxForceIdle = (long) (ClaimsWorldConfig.MAX_IDLE_DAYS_BEFORE_UNFORCE.get() * DAY_MS);
        if (maxClaimIdle == 0L && maxForceIdle == 0L) {
            return;
        }
        List<ClaimedChunk> toUnclaim = new ArrayList<>();
        List<ClaimedChunk> toUnload = new ArrayList<>();
        byTeam.forEach((teamId, chunks) -> {
            int claims = 0;
            int loads = 0;
            if (chunks.isEmpty()) {
                return;
            }
            // every chunk of the group belongs to the same team: look the team's state up once
            ChunkTeamData teamData = chunks.iterator().next().getTeamData();
            boolean idle = teamData.getTeam().getOnlineMembers().isEmpty();
            long idleFor = now - teamData.getLastLoginTime();
            for (ClaimedChunk cc : chunks) {
                if (idle && maxClaimIdle > 0L && idleFor > maxClaimIdle && !isRentedOut(cc, now)) {
                    toUnclaim.add(cc);
                    claims++;
                }
                if (idle && maxForceIdle > 0L && cc.isForceLoaded() && idleFor > maxForceIdle) {
                    toUnload.add(cc);
                    loads++;
                }
            }
            if (claims > 0) {
                ClaimsModule.LOGGER.info("Team {} has been inactive too long; releasing {} claimed chunks", teamId, claims);
            }
            if (loads > 0) {
                ClaimsModule.LOGGER.info("Team {} has been inactive too long; stopping force-loading of {} chunks", teamId, loads);
            }
        });
        if (toUnclaim.isEmpty() && toUnload.isEmpty()) {
            return;
        }
        CommandSourceStack source = server.createCommandSourceStack();
        Map<ResourceKey<Level>, List<ChunkSyncInfo>> sync = new HashMap<>();
        for (ClaimedChunk cc : toUnload) {
            cc.unload(source); // sends its own update to clients
        }
        for (ClaimedChunk cc : toUnclaim) {
            cc.unclaim(source, false);
            add(sync, now, cc, false);
        }
        send(server, sync, Util.NIL_UUID);
    }

    /** A claim someone is renting stays until the paid time ends, even when its owners are away: the renter paid for it. */
    private static boolean isRentedOut(ClaimedChunk cc, long now) {
        if (cc instanceof ClaimedChunkImpl impl && impl.getRegion() != null) {
            ClaimListing l = impl.getRegion().getListing();
            return l != null && l.isRented(now);
        }
        return false;
    }

    private void checkExpiredForceLoads(MinecraftServer server, long now, Map<UUID, Collection<ClaimedChunk>> byTeam) {
        byTeam.forEach((teamId, chunks) -> {
            List<ClaimedChunk> expired = new ArrayList<>();
            for (ClaimedChunk cc : chunks) {
                if (cc.isForceLoaded() && cc.hasForceLoadExpired(now)) {
                    expired.add(cc);
                }
            }
            if (expired.isEmpty()) {
                return;
            }
            CommandSourceStack source = server.createCommandSourceStack();
            for (ClaimedChunk cc : expired) {
                ClaimsModule.LOGGER.info("Force-loading of {} expired (expiry time {})", cc, cc.getForceLoadExpiryTime());
                cc.unload(source); // sends its own update to clients
            }
        });
    }

    private static void add(Map<ResourceKey<Level>, List<ChunkSyncInfo>> sync, long now, ClaimedChunk cc, boolean stillClaimed) {
        sync.computeIfAbsent(cc.getPos().dimension(), k -> new ArrayList<>())
                .add(ChunkSyncInfo.create(now, cc.getPos().x(), cc.getPos().z(), stillClaimed ? cc : null));
    }

    private static void send(MinecraftServer server, Map<ResourceKey<Level>, List<ChunkSyncInfo>> sync, UUID teamId) {
        sync.forEach((dim, list) -> {
            if (!list.isEmpty()) {
                NetworkHelper.sendToAll(server, new SendManyChunksPayload(dim, teamId, list));
            }
        });
    }
}
