package dev.penguteams.teams.client.gui;

import com.mojang.authlib.GameProfile;
import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.ContextMenuItem;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.net.NetworkHelper;
import dev.penguteams.teams.api.TeamRank;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import dev.penguteams.teams.client.TeamsClient;
import dev.penguteams.teams.data.ClientTeam;
import dev.penguteams.teams.data.ClientTeamManagerImpl;
import dev.penguteams.teams.net.PlayerGuiOperationPayload;
import dev.penguteams.teams.net.PlayerGuiOperationPayload.Operation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** One entry in the My Team member list; clicking opens a context menu of rank-dependent actions. */
public class MemberButton extends NordButton {
    private static final int RANK_ICON_SPACE = 18;

    private final KnownClientPlayer player;

    MemberButton(Panel panel, KnownClientPlayer player) {
        super(panel, Component.literal(player.name()), FaceIcon.getFace(player.profile()));
        this.player = player;
        setWidth(width + RANK_ICON_SPACE);
    }

    @Override
    public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.drawIcon(graphics, theme, x, y, w, h);
        if (player.online()) {
            OnlineDot.draw(graphics, x, y, w);
        }
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        ClientTeam team = mgr == null ? null : mgr.selfTeam();
        if (team != null && team.isPartyTeam()) {
            TeamsClient.getRankIcon(team.getRankForPlayer(player.id()))
                    .ifPresent(icon -> icon.draw(graphics, getX() + width - 14, getY() + 2, 12, 12));
        }
    }

    @Override
    public void onClicked(MouseButton button) {
        ClientTeamManagerImpl mgr = ClientTeamManagerImpl.getInstance();
        if (mgr == null) {
            return;
        }
        KnownClientPlayer self = mgr.self();
        ClientTeam team = mgr.selfTeam();
        if (self == null || team == null || !team.isPartyTeam()) {
            return;
        }

        TeamRank myRank = team.getRankForPlayer(self.id());
        TeamRank theirRank = team.getRankForPlayer(player.id());
        String name = player.name();
        List<ContextMenuItem> actions = new ArrayList<>();

        if (player.id().equals(self.id())) {
            if (!myRank.isOwner()) {
                actions.add(action("penguteams.teams.gui.leave", Icons.CANCEL, Operation.LEAVE));
            } else if (team.getMembers().size() == 1) {
                actions.add(action("penguteams.teams.gui.disband", Icons.CANCEL, Operation.LEAVE));
            }
        } else if (myRank.isOwner()) {
            if (theirRank == TeamRank.MEMBER) {
                actions.add(action("penguteams.teams.gui.promote", Icons.SHIELD, Operation.PROMOTE, name));
            } else if (theirRank == TeamRank.OFFICER) {
                actions.add(action("penguteams.teams.gui.demote", Icons.ACCEPT_GRAY, Operation.DEMOTE, name));
            }
            if (theirRank.isMemberOrBetter()) {
                actions.add(action("penguteams.teams.gui.transfer_ownership", Icons.DIAMOND, Operation.TRANSFER_OWNER, name));
            }
        }

        if (myRank.getPower() > theirRank.getPower()) {
            if (theirRank.isMemberOrBetter()) {
                actions.add(action("penguteams.teams.gui.kick", Icons.CANCEL, Operation.KICK, name));
            } else if (myRank.isOfficerOrBetter() && theirRank.isAllyOrBetter()) {
                actions.add(action("penguteams.teams.gui.remove_ally", Icons.CANCEL, Operation.REMOVE_ALLY, name));
            }
        }

        if (!actions.isEmpty()) {
            List<ContextMenuItem> menu = new ArrayList<>();
            menu.add(new ContextMenuItem(theirRank.getDisplayName(), FaceIcon.getFace(new GameProfile(player.id(), player.name())), null).setCloseMenu(false));
            menu.add(ContextMenuItem.SEPARATOR);
            menu.addAll(actions);
            getGui().openContextMenu(menu);
        }
    }

    private ContextMenuItem action(String key, Icon icon, Operation op, Object... args) {
        return new ContextMenuItem(Component.translatable(key, args), icon,
                b -> NetworkHelper.sendToServer(PlayerGuiOperationPayload.forUUID(op, player.id())))
                .setYesNoText(Component.translatable(key + ".confirm", args));
    }
}
