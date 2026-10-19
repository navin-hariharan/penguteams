package dev.penguteams.teams.client.gui;

import com.mojang.authlib.GameProfile;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.data.ClientTeam;
import dev.penguteams.teams.data.ClientTeamManagerImpl;
import dev.penguteams.teams.net.PlayerGuiOperationPayload;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;

/** Tick/untick online non-members to add or remove them as allies. */
public class AllyScreen extends BaseInvitationScreen {
    private final Set<GameProfile> currentAllies = new HashSet<>();

    public AllyScreen() {
        super(Component.translatable("penguteams.teams.gui.manage_allies"));
        ClientTeam team = ClientTeamManagerImpl.getInstance().selfTeam();
        for (KnownClientPlayer p : available) {
            if (team.isAllyOrBetter(p.id())) {
                currentAllies.add(p.profile());
                invites.add(p.profile());
            }
        }
    }

    @Override
    protected boolean shouldIncludePlayer(KnownClientPlayer player) {
        return player.online() && !ClientTeamManagerImpl.getInstance().selfTeam().isMember(player.id());
    }

    private Set<GameProfile> toAdd() {
        Set<GameProfile> s = new HashSet<>(invites);
        s.removeAll(currentAllies);
        return s;
    }

    private Set<GameProfile> toRemove() {
        Set<GameProfile> s = new HashSet<>(currentAllies);
        s.removeAll(invites);
        return s;
    }

    @Override
    protected ActionButton makeActionButton() {
        return new ActionButton(Component.translatable("gui.accept"), Icons.ADD, () -> {
            Set<GameProfile> add = toAdd();
            Set<GameProfile> remove = toRemove();
            if (!add.isEmpty()) {
                NetworkHelper.sendToServer(PlayerGuiOperationPayload.forGameProfiles(PlayerGuiOperationPayload.Operation.ADD_ALLY, add));
            }
            if (!remove.isEmpty()) {
                NetworkHelper.sendToServer(PlayerGuiOperationPayload.forGameProfiles(PlayerGuiOperationPayload.Operation.REMOVE_ALLY, remove));
            }
            closeGui();
        }) {
            @Override
            public boolean isEnabled() {
                return !toAdd().isEmpty() || !toRemove().isEmpty();
            }
        };
    }
}
