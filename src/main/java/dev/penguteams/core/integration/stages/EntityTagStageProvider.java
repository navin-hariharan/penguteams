package dev.penguteams.core.integration.stages;

import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.core.net.SyncGameStagesPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Default provider: stages are vanilla entity tags ({@code /tag}), mirrored to the client. */
public class EntityTagStageProvider implements StageProvider {
    @Override
    public boolean has(Player player, String stage) {
        return player.getTags().contains(stage);
    }

    @Override
    public void add(ServerPlayer player, String stage) {
        if (player.addTag(stage)) {
            NetworkHelper.sendTo(player, SyncGameStagesPayload.add(stage));
        }
    }

    @Override
    public void remove(ServerPlayer player, String stage) {
        if (player.removeTag(stage)) {
            NetworkHelper.sendTo(player, SyncGameStagesPayload.remove(stage));
        }
    }

    @Override
    public void sync(ServerPlayer player) {
        NetworkHelper.sendTo(player, SyncGameStagesPayload.fullSync(player));
    }

    @Override
    public String getName() {
        return "Entity Tags";
    }
}
