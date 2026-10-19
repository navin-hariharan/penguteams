package dev.penguteams.claims;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** Action-bar messages with a per-player cooldown, so held-down actions don't spam. */
public final class PlayerNotifier {
    private static final Object2LongMap<UUID> LAST_SENT = new Object2LongOpenHashMap<>();

    private PlayerNotifier() {
    }

    public static void notifyWithCooldown(Player player, Component msg, long cooldownMs) {
        long now = System.currentTimeMillis();
        synchronized (LAST_SENT) {
            if (now - LAST_SENT.getOrDefault(player.getUUID(), 0L) <= cooldownMs) {
                return;
            }
            LAST_SENT.put(player.getUUID(), now);
        }
        player.displayClientMessage(msg, true);
    }

    public static void forget(UUID playerId) {
        synchronized (LAST_SENT) {
            LAST_SENT.removeLong(playerId);
        }
    }
}
