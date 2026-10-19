package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** A player left (or was kicked from) the party {@link #getTeam()} and is back in {@link #getPlayerTeam()}. */
public class PlayerLeftPartyTeamEvent extends TeamEvent {
    private final Team playerTeam;
    private final UUID playerId;
    @Nullable
    private final ServerPlayer player;
    private final boolean teamDeleted;

    public PlayerLeftPartyTeamEvent(Team team, Team playerTeam, UUID playerId, @Nullable ServerPlayer player, boolean teamDeleted) {
        super(team);
        this.playerTeam = playerTeam;
        this.playerId = playerId;
        this.player = player;
        this.teamDeleted = teamDeleted;
    }

    public Team getPlayerTeam() {
        return playerTeam;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return player;
    }

    /** True if the party was disbanded because the last member left. */
    public boolean getTeamDeleted() {
        return teamDeleted;
    }
}
