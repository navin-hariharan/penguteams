package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** A party, server or player team was created (only posted when a creating player is online). */
public class TeamCreatedEvent extends TeamEvent {
    @Nullable
    private final ServerPlayer creator;
    private final UUID creatorId;

    public TeamCreatedEvent(Team team, @Nullable ServerPlayer creator, UUID creatorId) {
        super(team);
        this.creator = creator;
        this.creatorId = creatorId;
    }

    @Nullable
    public ServerPlayer getCreator() {
        return creator;
    }

    public UUID getCreatorId() {
        return creatorId;
    }
}
