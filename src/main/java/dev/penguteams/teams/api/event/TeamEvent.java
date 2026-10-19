package dev.penguteams.teams.api.event;

import dev.penguteams.teams.api.Team;
import net.neoforged.bus.api.Event;

/**
 * Base of all per-team events (posted on {@code NeoForge.EVENT_BUS}, server side). Abstract: listen to a
 * concrete subclass such as {@link Loaded}, {@link Saved}, {@link Deleted}, {@link TeamCreatedEvent}...
 */
public abstract class TeamEvent extends Event {
    private final Team team;

    protected TeamEvent(Team team) {
        this.team = team;
    }

    public Team getTeam() {
        return team;
    }

    /** A team was read from disk. Its extra data is available. */
    public static class Loaded extends TeamEvent {
        public Loaded(Team team) {
            super(team);
        }
    }

    /** A team is being serialised; write into {@link Team#getExtraData()} now. */
    public static class Saved extends TeamEvent {
        public Saved(Team team) {
            super(team);
        }
    }

    /** A party was disbanded or a server team deleted. */
    public static class Deleted extends TeamEvent {
        public Deleted(Team team) {
            super(team);
        }
    }

    /**
     * The team's data (ranks, members, invites, allies...) changed and was
     * re-sent to clients.
     */
    public static class Updated extends TeamEvent {
        public Updated(Team team) {
            super(team);
        }
    }
}
