package dev.penguteams.teams.client.gui;

import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.net.PlayerGuiOperationPayload;
import net.minecraft.network.chat.Component;

/** Pick online players who aren't in a party and invite them to ours. */
public class InviteScreen extends BaseInvitationScreen {
    public InviteScreen() {
        super(Component.translatable("penguteams.teams.gui.invite"));
    }

    @Override
    protected boolean shouldIncludePlayer(KnownClientPlayer player) {
        return player.isOnlineAndNotInParty() && !player.equals(TeamsAPI.api().getClientManager().self());
    }

    @Override
    protected ActionButton makeActionButton() {
        return new ActionButton(Component.translatable("penguteams.teams.gui.send_invite"), Icons.ADD, () -> {
            NetworkHelper.sendToServer(PlayerGuiOperationPayload.forGameProfiles(PlayerGuiOperationPayload.Operation.INVITE, invites));
            closeGui();
        }) {
            @Override
            public boolean isEnabled() {
                return !invites.isEmpty();
            }
        };
    }
}
