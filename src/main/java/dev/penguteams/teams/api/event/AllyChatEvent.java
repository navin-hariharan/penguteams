package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;

import java.util.Set;
import java.util.UUID;

/** An ally chat message was sent from {@code getTeam()} to itself and its allied parties ({@link #getPartyIds()}). */
public class AllyChatEvent extends TeamEvent {
    private final Set<UUID> partyIds;

    public AllyChatEvent(Team team, Set<UUID> partyIds) {
        super(team);
        this.partyIds = Set.copyOf(partyIds);
    }

    /** Every party that received the message, the sender's included. */
    public Set<UUID> getPartyIds() {
        return partyIds;
    }
}
