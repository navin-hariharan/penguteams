package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * A player's effective team changed (also on first login, with no previous team).
 * {@link #getTeam()} is the new team.
 */
public class PlayerChangedTeamEvent extends TeamEvent {
    @Nullable
    private final Team previousTeam;
    private final UUID playerId;
    @Nullable
    private final ServerPlayer player;

    public PlayerChangedTeamEvent(Team newTeam, @Nullable Team previousTeam, UUID playerId, @Nullable ServerPlayer player) {
        super(newTeam);
        this.previousTeam = previousTeam;
        this.playerId = playerId;
        this.player = player;
    }

    public Optional<Team> getPreviousTeam() {
        return Optional.ofNullable(previousTeam);
    }

    public UUID getPlayerId() {
        return playerId;
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return player;
    }
}
