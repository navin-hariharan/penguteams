package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;

/** Posted on login once the player's team exists and has been synced; {@link #getTeam()} is the effective team. */
public class PlayerLoggedInAfterTeamEvent extends TeamEvent {
    private final ServerPlayer player;

    public PlayerLoggedInAfterTeamEvent(Team team, ServerPlayer player) {
        super(team);
        this.player = player;
    }

    public ServerPlayer getPlayer() {
        return player;
    }
}
