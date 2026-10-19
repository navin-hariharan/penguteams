package dev.penguteams.teams.api;

import dev.penguteams.teams.api.event.TeamPropertiesChangedEvent;
import dev.penguteams.teams.api.property.TeamProperties;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Team stages: string flags stored in the hidden {@link TeamProperties#TEAM_STAGES} property and synced
 * to the team's members. Modifying methods only work on server teams (they return 0/false for client copies).
 */
public final class TeamStagesHelper {
    private TeamStagesHelper() {
    }

    public static boolean addTeamStage(Team team, String stage) {
        return addTeamStages(team, List.of(stage)) == 1;
    }

    public static int addTeamStages(Team team, Collection<String> stages) {
        return modify(team, stages, true);
    }

    public static boolean removeTeamStage(Team team, String stage) {
        return removeTeamStages(team, List.of(stage)) == 1;
    }

    public static int removeTeamStages(Team team, Collection<String> stages) {
        return modify(team, stages, false);
    }

    public static boolean hasTeamStage(Team team, String stage) {
        return team.getProperty(TeamProperties.TEAM_STAGES).contains(stage);
    }

    /** Works on both sides: server uses the server manager, client the synced client manager. */
    public static boolean hasTeamStage(Player player, String stage) {
        Optional<Team> team;
        if (player instanceof ServerPlayer sp) {
            team = TeamsAPI.api().isManagerLoaded() ? TeamsAPI.api().getManager().getTeamForPlayer(sp) : Optional.empty();
        } else {
            team = TeamsAPI.api().isClientManagerLoaded() ? TeamsAPI.api().getClientManager().getTeamForPlayer(player) : Optional.empty();
        }
        return team.map(t -> hasTeamStage(t, stage)).orElse(false);
    }

    public static Collection<String> getStages(Team team) {
        return Collections.unmodifiableSet(team.getProperty(TeamProperties.TEAM_STAGES));
    }

    private static int modify(Team team, Collection<String> stages, boolean add) {
        if (team.isClientTeam()) {
            return 0;
        }
        Set<String> updated = new HashSet<>(team.getProperty(TeamProperties.TEAM_STAGES));
        int changed = 0;
        for (String stage : stages) {
            if (add ? updated.add(stage) : updated.remove(stage)) {
                changed++;
            }
        }
        if (changed > 0) {
            TeamPropertyCollection before = team.getProperties().copy();
            team.setProperty(TeamProperties.TEAM_STAGES, updated);
            NeoForge.EVENT_BUS.post(new TeamPropertiesChangedEvent(team, before));
            team.syncOnePropertyToTeam(TeamProperties.TEAM_STAGES, updated);
        }
        return changed;
    }
}
