package dev.penguteams.claims;

import dev.penguteams.claims.data.ChunkTeamDataImpl;
import dev.penguteams.claims.data.ClaimedChunkManagerImpl;
import dev.penguteams.claims.net.SendGeneralDataPayload;
import dev.penguteams.claims.util.ClaimsUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Counts active (non-AFK) playtime once a minute and grows each player's claim allowance with it
 * ({@code playtime_claims} in the claims config). Playtime is kept on the player's personal team data, so it
 * follows the player into and out of parties. Server thread only.
 */
public final class PlaytimeTracker {
    public static final PlaytimeTracker INSTANCE = new PlaytimeTracker();
    private static final int INTERVAL_TICKS = 20 * 60;

    private record Seen(double x, double y, double z, float yRot, float xRot, long lastActive) {
    }

    private final Map<UUID, Seen> seen = new HashMap<>();

    private PlaytimeTracker() {
    }

    public void tick(MinecraftServer server) {
        if (server.getTickCount() % INTERVAL_TICKS != 0 || !ClaimsWorldConfig.PLAYTIME_ENABLED.get()) {
            return;
        }
        ClaimedChunkManagerImpl mgr = ClaimedChunkManagerImpl.getInstance();
        if (mgr == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long afkMs = ClaimsWorldConfig.PLAYTIME_AFK_MINUTES.get() * 60_000L;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (ClaimsUtils.isFake(player)) {
                continue;
            }
            ChunkTeamDataImpl personal = mgr.getPersonalData(player.getUUID());
            if (personal == null) {
                continue;
            }
            creditExisting(player, personal);
            Seen prev = seen.get(player.getUUID());
            boolean active = prev == null
                    || player.distanceToSqr(prev.x, prev.y, prev.z) > 0.25D
                    || Math.abs(player.getYRot() - prev.yRot) > 1F
                    || Math.abs(player.getXRot() - prev.xRot) > 1F;
            long lastActive = active ? now : prev.lastActive;
            seen.put(player.getUUID(), new Seen(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot(), lastActive));
            if (now - lastActive > afkMs) {
                continue;
            }
            int before = ClaimsWorldConfig.getMaxClaimedChunks(personal, player);
            personal.setActivePlayMinutes(personal.getActivePlayMinutes() + 1);
            int after = ClaimsWorldConfig.getMaxClaimedChunks(personal, player);
            if (after != before) {
                allowanceChanged(mgr, player, personal);
                if (after > before && ClaimsWorldConfig.PLAYTIME_NOTIFY.get()) {
                    player.sendSystemMessage(Component.translatable("penguteams.claims.allowance.earned", after - before, after).withStyle(ChatFormatting.GREEN));
                }
            }
        }
    }

    /** On login: count earlier playtime once (if configured), so the allowance is right from the start. */
    public void onLogin(ServerPlayer player, ChunkTeamDataImpl personal) {
        if (ClaimsWorldConfig.PLAYTIME_ENABLED.get()) {
            creditExisting(player, personal);
        }
        seen.remove(player.getUUID());
    }

    private static void creditExisting(ServerPlayer player, ChunkTeamDataImpl personal) {
        if (personal.isPlaytimeCredited()) {
            return;
        }
        if (ClaimsWorldConfig.PLAYTIME_CREDIT_EXISTING.get()) {
            int ticks = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
            long minutes = Math.max(0, ticks) / INTERVAL_TICKS;
            personal.setActivePlayMinutes(personal.getActivePlayMinutes() + minutes);
            ClaimsModule.LOGGER.info("Credited {} minutes of earlier playtime to {}", minutes, player.getGameProfile().getName());
        }
        personal.setPlaytimeCredited(true);
    }

    /** Recomputes the limits of the player's personal team and party and tells the client. */
    public static void allowanceChanged(ClaimedChunkManagerImpl mgr, ServerPlayer player, ChunkTeamDataImpl personal) {
        personal.updateLimits();
        ChunkTeamDataImpl effective = mgr.getOrCreateData(player);
        if (effective != null && effective != personal) {
            effective.updateLimits();
        }
        if (effective != null) {
            SendGeneralDataPayload.send(effective, player);
        }
    }

    public void forget(UUID playerId) {
        seen.remove(playerId);
    }
}
