package dev.penguteams.core.integration.stages;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Source of player "stages" (progression flags).
 */
public interface StageProvider {
    boolean has(Player player, String stage);

    void add(ServerPlayer player, String stage);

    void remove(ServerPlayer player, String stage);

    /** Push the player's full stage list to their client, if the provider needs it. */
    default void sync(ServerPlayer player) {
    }

    String getName();
}
