package dev.penguteams.teams.client;

import dev.penguteams.core.client.util.ClientUtils;
import dev.penguteams.teams.api.TeamMessage;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.api.property.TeamPropertyCollection;
import dev.penguteams.teams.client.gui.MyTeamScreen;
import dev.penguteams.teams.data.ClientTeam;
import dev.penguteams.teams.data.ClientTeamManagerImpl;
import dev.penguteams.teams.data.PlayerPermissions;
import dev.penguteams.teams.net.SyncTeamsPayload;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/** Client-side bodies of the S2C payload handlers (only ever called on the client). */
public final class TeamsClientHandlers {
    private TeamsClientHandlers() {
    }

    public static void syncTeams(SyncTeamsPayload p) {
        ClientTeamManagerImpl.syncFromServer(p.managerId(), p.teams(), p.players(), p.selfTeamId(), p.fullSync(), TeamsClient.localPlayerId());
        MyTeamScreen.refreshIfOpen();
    }

    public static void syncMessageHistory(List<TeamMessage> messages) {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        if (mgr != null && mgr.selfTeam() != null) {
            mgr.selfTeam().setMessageHistory(messages);
            MyTeamScreen.refreshIfOpen();
        }
    }

    public static void openMyTeamGui(TeamPropertyCollection properties, PlayerPermissions permissions) {
        if (ClientTeamManagerImpl.getInstance() != null && ClientTeamManagerImpl.getInstance().selfTeam() != null) {
            new MyTeamScreen(properties, permissions).openGui();
        }
    }

    public static void updateSettings(UUID teamId, TeamPropertyCollection properties) {
        ClientTeamManagerImpl.ifPresent(mgr -> mgr.getTeam(teamId).ifPresent(team -> team.updateProperties(properties)));
        MyTeamScreen.refreshIfOpen();
    }

    public static void receiveMessage(UUID sender, Component text) {
        ClientTeamManagerImpl.ifPresent(mgr -> {
            ClientTeam self = mgr.selfTeam();
            if (self != null) {
                self.addMessage(TeamsAPI.api().createMessage(sender, text));
                MyTeamScreen screen = ClientUtils.getCurrentGuiAs(MyTeamScreen.class);
                if (screen != null) {
                    screen.refreshChat();
                }
            }
        });
    }

    public static void updatePresence(KnownClientPlayer player) {
        ClientTeamManagerImpl.ifPresent(mgr -> mgr.updatePresence(player, TeamsClient.localPlayerId()));
        MyTeamScreen.refreshIfOpen();
    }

    public static void setChatRedirected(boolean redirected) {
        TeamsClient.setChatRedirected(redirected);
    }
}
