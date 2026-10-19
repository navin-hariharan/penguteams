package dev.penguteams.claims.client;

import dev.penguteams.teams.api.Team;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.ClientTeamManager;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/** Null-safe access to the client team mirror (it only exists after the first team sync). */
public final class ClientTeams {
    private ClientTeams() {
    }

    public static Optional<ClientTeamManager> manager() {
        try {
            return TeamsAPI.api().isClientManagerLoaded() ? Optional.ofNullable(TeamsAPI.api().getClientManager()) : Optional.empty();
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    public static Optional<Team> team(@Nullable UUID id) {
        return id == null ? Optional.empty() : manager().flatMap(m -> m.getTeamByID(id));
    }

    @Nullable
    public static Team selfTeam() {
        return manager().map(ClientTeamManager::selfTeam).orElse(null);
    }

    @Nullable
    public static UUID selfTeamId() {
        Team t = selfTeam();
        return t == null ? null : t.getTeamId();
    }
}
