package dev.penguteams.claims;

import dev.penguteams.claims.data.ChunkTeamDataImpl;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** When idle claims are released ({@code claiming.max_idle_days_before_unclaim}), and the warnings players get about it. */
public final class ClaimExpiry {
    public static final long DAY_MS = 86_400_000L;

    private ClaimExpiry() {
    }

    public static long idleMs() {
        return (long) (ClaimsWorldConfig.MAX_IDLE_DAYS_BEFORE_UNCLAIM.get() * DAY_MS);
    }

    public static boolean enabled() {
        return idleMs() > 0L;
    }

    /**
     * Time (ms) at which this team's claims are released if nobody in it logs in; 0 when they never expire
     * (expiry off, server team, nothing claimed, or a member is online right now).
     */
    public static long releaseAt(ChunkTeamDataImpl data) {
        if (!enabled() || data.getTeam().isServerTeam() || data.getClaimedChunks().isEmpty() || !data.getTeam().getOnlineMembers().isEmpty()) {
            return 0L;
        }
        return data.getLastLoginTime() + idleMs();
    }

    /** Days (rounded up) from {@code now} until {@code at}; at least 0. */
    public static long daysLeft(long at, long now) {
        return Math.max(0L, (at - now + DAY_MS - 1) / DAY_MS);
    }

    /**
     * Called at login before the idle timer is reset: when the team's claims were less than half their idle time away
     * from being released, the player is told how close it was.
     */
    public static void warnOnLogin(ServerPlayer player, ChunkTeamDataImpl data, long now, boolean personal) {
        long idle = idleMs();
        if (idle <= 0L || data.getTeam().isServerTeam() || data.getClaimedChunks().isEmpty()) {
            return;
        }
        if (data.getTeam().getOnlineMembers().stream().anyMatch(p -> !p.getUUID().equals(player.getUUID()))) {
            return; // someone else was already online: the timer wasn't running
        }
        long prev = data.getLastLoginTime();
        if (prev <= 0L || now - prev < idle / 2) {
            return;
        }
        long left = daysLeft(prev + idle, now);
        player.sendSystemMessage(Component.translatable(personal ? "penguteams.claims.expiry.welcome_back_personal" : "penguteams.claims.expiry.welcome_back",
                Component.literal(String.valueOf(left)).withStyle(ChatFormatting.YELLOW),
                Component.literal(String.valueOf((long) Math.ceil(ClaimsWorldConfig.MAX_IDLE_DAYS_BEFORE_UNCLAIM.get()))).withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GOLD));
    }
}
