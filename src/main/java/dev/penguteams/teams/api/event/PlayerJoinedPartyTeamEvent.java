package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;

/** An online player moved from their player team into a party ({@link #getTeam()}). */
public class PlayerJoinedPartyTeamEvent extends TeamEvent {
    private final Team previousTeam;
    private final ServerPlayer player;

    public PlayerJoinedPartyTeamEvent(Team team, Team previousTeam, ServerPlayer player) {
        super(team);
        this.previousTeam = previousTeam;
        this.player = player;
    }

    public Team getPreviousTeam() {
        return previousTeam;
    }

    public ServerPlayer getPlayer() {
        return player;
    }
}
