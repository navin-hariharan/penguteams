package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamMessage;

/** A team chat message was recorded and sent to the online members. */
public class TeamMessageEvent extends TeamEvent {
    private final TeamMessage message;

    public TeamMessageEvent(Team team, TeamMessage message) {
        super(team);
        this.message = message;
    }

    public TeamMessage getMessage() {
        return message;
    }
}
