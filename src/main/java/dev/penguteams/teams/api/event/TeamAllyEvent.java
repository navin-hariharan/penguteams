package dev.penguteams.teams.api.event;

import com.mojang.authlib.GameProfile;
import dev.penguteams.teams.api.Team;

import java.util.Collection;
import java.util.List;

/**
 * Allies were added to or removed from a party. Listen to {@link Add} / {@link Remove} for one direction,
 * or to this class for both.
 */
public class TeamAllyEvent extends TeamEvent {
    private final List<GameProfile> players;
    private final boolean adding;

    public TeamAllyEvent(Team team, List<GameProfile> players, boolean adding) {
        super(team);
        this.players = List.copyOf(players);
        this.adding = adding;
    }

    public Collection<GameProfile> getPlayers() {
        return players;
    }

    public boolean isAdding() {
        return adding;
    }

    public static class Add extends TeamAllyEvent {
        public Add(Team team, List<GameProfile> players) {
            super(team, players, true);
        }
    }

    public static class Remove extends TeamAllyEvent {
        public Remove(Team team, List<GameProfile> players) {
            super(team, players, false);
        }
    }
}
