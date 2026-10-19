package dev.penguteams.teams.data;

import com.mojang.brigadier.Command;
import dev.penguteams.teams.api.event.TeamEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;

import java.util.UUID;

/** An admin-created team without members of its own (used e.g. for server-owned claims). */
public class ServerTeam extends AbstractTeam {
    public ServerTeam(TeamManagerImpl manager, UUID id) {
        super(manager, id);
    }

    @Override
    public TeamType getType() {
        return TeamType.SERVER;
    }

    @Override
    public boolean isServerTeam() {
        return true;
    }

    public int delete(CommandSourceStack source) {
        markDirty();
        invalidateTeam();
        manager.deleteTeam(this);
        manager.syncToAll(this);
        String name = getShortName();
        source.sendSuccess(() -> Component.translatable("penguteams.teams.message.deleted_server_team", name), true);
        NeoForge.EVENT_BUS.post(new TeamEvent.Deleted(this));
        return Command.SINGLE_SUCCESS;
    }
}
