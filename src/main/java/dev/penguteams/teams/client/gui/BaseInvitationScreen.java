package dev.penguteams.teams.client.gui;

import com.mojang.authlib.GameProfile;
import dev.penguteams.core.client.icon.Icon;
import dev.penguteams.core.client.icon.Icons;
import dev.penguteams.core.client.ui.BaseScreen;
import dev.penguteams.core.client.ui.Button;
import dev.penguteams.core.client.ui.GuiHelper;
import dev.penguteams.core.client.ui.NordButton;
import dev.penguteams.core.client.ui.Panel;
import dev.penguteams.core.client.ui.SimpleButton;
import dev.penguteams.core.client.ui.TextField;
import dev.penguteams.core.client.ui.Theme;
import dev.penguteams.core.client.ui.WidgetLayout;
import dev.penguteams.core.client.ui.input.MouseButton;
import dev.penguteams.core.client.ui.misc.NordColors;
import dev.penguteams.teams.api.TeamsAPI;
import dev.penguteams.teams.api.client.KnownClientPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shared layout for the invite and ally screens: a titled list of tickable players and one action button. */
public abstract class BaseInvitationScreen extends BaseScreen implements InvitationSetup {
    protected final List<KnownClientPlayer> available;
    protected final Set<GameProfile> invites = new HashSet<>();
    private final Component heading;
    private Panel playerPanel;
    private Button actionButton;
    private Button closeButton;

    protected BaseInvitationScreen(Component heading) {
        this.heading = heading;
        this.available = TeamsAPI.api().getClientManager().knownClientPlayers().stream()
                .filter(this::shouldIncludePlayer)
                .sorted()
                .toList();
    }

    /** Which known players are listed. */
    protected abstract boolean shouldIncludePlayer(KnownClientPlayer player);

    protected abstract ActionButton makeActionButton();

    @Override
    public boolean onInit() {
        setWidth(200);
        setHeight(getScreen().getGuiScaledHeight() * 3 / 4);
        return true;
    }

    @Override
    public void addWidgets() {
        add(closeButton = new SimpleButton(this, Component.translatable("gui.cancel"), Icons.CANCEL.withTint(NordColors.SNOW_STORM_2), (b, mb) -> closeGui()) {
            @Override
            public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
                drawIcon(graphics, theme, x, y, w, h);
            }
        });
        add(playerPanel = new PlayerList());
        add(actionButton = makeActionButton());
    }

    @Override
    public void alignWidgets() {
        closeButton.setPosAndSize(width - 20, 2, 16, 16);
        playerPanel.setPosAndSize(2, 20, width - 4, height - 40);
        actionButton.setPosAndSize(width / 2 - 40, height - 18, 80, 16);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        GuiHelper.drawHollowRect(graphics, x, y, w, h, NordColors.POLAR_NIGHT_0, true);
        NordColors.POLAR_NIGHT_0.draw(graphics, x + 1, y + 1, w - 2, h - 2);
        NordColors.POLAR_NIGHT_1.draw(graphics, x + playerPanel.posX, y + playerPanel.posY, playerPanel.width, playerPanel.height);
    }

    @Override
    public void drawForeground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        theme.drawString(graphics, heading, x + w / 2, y + 6, NordColors.SNOW_STORM_1, Theme.CENTERED);
    }

    @Override
    public boolean isInvited(GameProfile profile) {
        return invites.contains(profile);
    }

    @Override
    public void setInvited(GameProfile profile, boolean invited) {
        if (invited) {
            invites.add(profile);
        } else {
            invites.remove(profile);
        }
    }

    private class PlayerList extends Panel {
        PlayerList() {
            super(BaseInvitationScreen.this);
        }

        @Override
        public void addWidgets() {
            if (available.isEmpty()) {
                add(new TextField(this).addFlags(Theme.CENTERED)
                        .setText(Component.translatable("penguteams.teams.gui.no_players").withStyle(ChatFormatting.ITALIC)));
            } else {
                for (KnownClientPlayer p : available) {
                    add(new InvitedButton(this, BaseInvitationScreen.this, p));
                }
            }
        }

        @Override
        public void alignWidgets() {
            align(new WidgetLayout.Vertical(2, 1, 2));
            widgets.forEach(w -> w.setX(4));
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            NordColors.POLAR_NIGHT_2.draw(graphics, x, y, w, h);
        }
    }

    /** The bottom action button; greyed out while {@link #isEnabled()} is false. */
    protected abstract class ActionButton extends NordButton {
        private final Component enabledTitle;
        private final Component disabledTitle;
        private final Runnable action;

        protected ActionButton(Component text, Icon icon, Runnable action) {
            super(BaseInvitationScreen.this, text, icon);
            this.enabledTitle = text;
            this.disabledTitle = text.copy().withColor(NordColors.POLAR_NIGHT_0.rgb());
            this.action = action;
        }

        @Override
        public Component getTitle() {
            return isEnabled() ? enabledTitle : disabledTitle;
        }

        @Override
        public boolean renderTitleInCenter() {
            return true;
        }

        @Override
        public void onClicked(MouseButton button) {
            if (isEnabled()) {
                action.run();
            }
        }
    }
}
