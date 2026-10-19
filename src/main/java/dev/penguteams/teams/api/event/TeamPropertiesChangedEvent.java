package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.property.TeamPropertyCollection;

/** Server: properties changed (GUI, command, stages, web...). Compare against {@link #getPreviousProperties()}. */
public class TeamPropertiesChangedEvent extends TeamEvent {
    private final TeamPropertyCollection previous;

    public TeamPropertiesChangedEvent(Team team, TeamPropertyCollection previous) {
        super(team);
        this.previous = previous;
    }

    public TeamPropertyCollection getPreviousProperties() {
        return previous;
    }
}
