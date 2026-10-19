package dev.penguteams.teams.client.gui;

import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.util.TooltipList;
import dev.penguteams.teams.data.PlayerPermissions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shown in the member list of a player team; opens the party creation screen if allowed. */
public class CreatePartyButton extends NordButton {
    private final PlayerPermissions permissions;

    CreatePartyButton(Panel panel, PlayerPermissions permissions) {
        super(panel, title(permissions.createParty()), Icons.ADD);
        this.permissions = permissions;
    }

    private static Component title(boolean allowed) {
        MutableComponent c = Component.translatable("penguteams.teams.create_party");
        return allowed ? c : c.withStyle(ChatFormatting.DARK_GRAY);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (permissions.createParty()) {
            list.translate("penguteams.teams.create_party.info");
        } else {
            list.add(permissions.partyPreventionReason());
        }
        list.maxWidth = 130;
    }

    @Override
    public void onClicked(MouseButton button) {
        if (permissions.createParty()) {
            new CreatePartyScreen().openGui();
        }
    }
}
