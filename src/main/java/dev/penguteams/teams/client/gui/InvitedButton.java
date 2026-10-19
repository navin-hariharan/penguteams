package dev.penguteams.teams.client.gui;

import dev.penguteams.core.client.icon.FaceIcon;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** A toggleable player entry: shows a tick box, the player's face and name. Offline players are greyed out and can't be ticked. */
public class InvitedButton extends NordButton {
    private final InvitationSetup setup;
    private final KnownClientPlayer player;

    InvitedButton(Panel panel, InvitationSetup setup, KnownClientPlayer player) {
        super(panel, label(setup.isInvited(player.profile()), player), FaceIcon.getFace(player.profile()));
        this.setup = setup;
        this.player = player;
    }

    public KnownClientPlayer getPlayer() {
        return player;
    }

    private static Component label(boolean ticked, KnownClientPlayer player) {
        MutableComponent box = ticked ? Component.literal("☑").withStyle(ChatFormatting.GREEN) : Component.literal("☐");
        MutableComponent res = box.append(" " + player.name());
        return player.online() ? res : res.withColor(NordColors.POLAR_NIGHT_0.rgb());
    }

    @Override
    public void drawIcon(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.drawIcon(graphics, theme, x, y, w, h);
        if (player.online()) {
            OnlineDot.draw(graphics, x, y, w);
        }
    }

    @Override
    public void onClicked(MouseButton button) {
        if (player.online()) {
            boolean now = !setup.isInvited(player.profile());
            setup.setInvited(player.profile(), now);
            setTitle(label(now, player));
        }
    }
}
