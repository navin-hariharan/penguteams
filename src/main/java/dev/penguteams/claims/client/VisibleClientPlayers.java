package dev.penguteams.claims.client;

import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Players the server says this client may see on the map (location privacy is enforced server-side). */
public final class VisibleClientPlayers {
    private static final Set<UUID> VISIBLE = ConcurrentHashMap.newKeySet();

    private VisibleClientPlayers() {
    }

    public static void update(List<UUID> players) {
        VISIBLE.clear();
        VISIBLE.addAll(players);
    }

    public static boolean isPlayerVisible(Player player) {
        return VISIBLE.contains(player.getUUID());
    }

    public static void clear() {
        VISIBLE.clear();
    }
}
