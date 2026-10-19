package dev.penguteams.teams.api.client;

import dev.penguteams.teams.api.Team;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Client-side mirror of the server's teams, rebuilt on every full sync (login) and patched by delta syncs.
 * Other teams only carry their {@code syncToAll()} properties; the local player's own team carries all.
 */
public interface ClientTeamManager {
    /** The server team manager's id. */
    UUID getManagerId();

    /** False once replaced by a newer full sync. */
    boolean isValid();

    Collection<KnownClientPlayer> knownClientPlayers();

    Collection<Team> getTeams();

    Optional<Team> getTeamByID(UUID teamId);

    Optional<Team> getTeamForPlayer(Player player);

    /** The local player's effective team (may be null only if the server data is broken). */
    Team selfTeam();

    /** The local player's entry (null if the server did not send it). */
    KnownClientPlayer self();

    Optional<KnownClientPlayer> getKnownPlayer(UUID id);

    /** Player name ("System" for nil/null ids, "Unknown" for unknown ones), styled. */
    Component formatName(@Nullable UUID id);
}
