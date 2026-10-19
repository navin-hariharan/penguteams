package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import net.neoforged.bus.api.Event;

/** Client: a synced team's properties were updated from the server. */
public class ClientTeamPropertiesChangedEvent extends Event {
    private final Team team;
    private final TeamPropertyCollection old;

    public ClientTeamPropertiesChangedEvent(Team team, TeamPropertyCollection old) {
        this.team = team;
        this.old = old;
    }

    public Team getTeam() {
        return team;
    }

    public TeamPropertyCollection getOldProperties() {
        return old;
    }
}
